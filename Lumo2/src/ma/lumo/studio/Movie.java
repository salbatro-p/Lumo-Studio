package ma.lumo.studio;
import android.content.*;
import android.media.*;
import android.opengl.*;
import android.view.Surface;
import java.io.*;
import java.nio.*;
import java.util.*;
import static android.opengl.EGL14.*;

/** Offline rendering. AAC and H.264 share one zero-based microsecond clock. */
final class Movie {
 interface Progress {void update(int percent);}
 volatile boolean cancel;
 private static final class Packet {
  long time;byte[] bytes;
  Packet(ByteBuffer b,MediaCodec.BufferInfo i){
   b.position(i.offset);b.limit(i.offset+i.size);bytes=new byte[i.size];b.get(bytes);time=i.presentationTimeUs;
  }
 }
 private final List<Packet> packets=new ArrayList<>();
 private int ap,video=-1,audio=-1; private boolean running;
 private MediaMuxer mux;
 private MediaCodec enc;
 private EGLDisplay d=EGL_NO_DISPLAY;private EGLSurface window=EGL_NO_SURFACE;private EGLContext context=EGL_NO_CONTEXT;
 // AAC encoders add different amounts of priming. Encode a short leader in the
 // same pass, decode its packets and locate the leader, then keep only the
 // speech packets. Silence separates the probe from the actual recording.
 private static final int UNIT=1024, LEAD=6*UNIT;
 private static short marker(int index){
  if(index<UNIT||index>=3*UNIT)return 0;
  double x=index-UNIT;
  return (short)(12000*Math.sin(x*(.064+x*.000157))*Math.sin(Math.PI*x/2048));
 }
 private int priming(MediaFormat fmt)throws Exception {
  MediaCodec decoder=MediaCodec.createDecoderByType("audio/mp4a-latm");
  try {
   MediaFormat in=MediaFormat.createAudioFormat("audio/mp4a-latm",Voice.SR,1);
   ByteBuffer csd=fmt.getByteBuffer("csd-0").duplicate();csd.rewind();in.setByteBuffer("csd-0",csd);
   decoder.configure(in,null,null,0);decoder.start();int sent=0,read=0,len=Math.min(14,packets.size());
   short[] samples=new short[UNIT*15];MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
   boolean end=false;
   for(int attempt=0;attempt<140&&read<UNIT*8&&!cancel;attempt++){
    if(!end){
     int id=decoder.dequeueInputBuffer(8000);
     if(id>=0){
      if(sent==len){decoder.queueInputBuffer(id,0,0,0,4);end=true;}
      else{
       Packet q=packets.get(sent++);ByteBuffer b=decoder.getInputBuffer(id);b.clear();b.put(q.bytes);
       decoder.queueInputBuffer(id,0,q.bytes.length,q.time,0);
      }
     }
    }
    int id=decoder.dequeueOutputBuffer(info,8000);
    if(id>=0){
     ByteBuffer b=decoder.getOutputBuffer(id);b.position(info.offset);b.limit(info.offset+info.size);
     int n=Math.min(info.size/2,samples.length-read);b.order(ByteOrder.nativeOrder()).asShortBuffer().get(samples,read,n);read+=n;
     decoder.releaseOutputBuffer(id,false);if((info.flags&4)!=0)break;
    }
   }
   if(cancel)return 0;
   double score=0;int lag=0;
   short[] pilot=new short[UNIT*2];for(int j=0;j<pilot.length;j++)pilot[j]=marker(j+UNIT);
   for(int off=0;off<=4*UNIT&&off+3*UNIT<=read;off+=2){
    double dot=0,a=0,b=0;
    for(int j=0;j<pilot.length;j+=4){
     double u=pilot[j],v=samples[off+UNIT+j];dot+=u*v;a+=u*u;b+=v*v;
    }
    double ratio=dot/Math.sqrt(1+a*b);if(ratio>score){score=ratio;lag=off;}
   }
   if(score<.68)throw new IOException("unknown encoder latency");
   android.util.Log.i("Lumo","AAC alignment "+lag+" samples, correlation "+score);
   return (lag+UNIT/2)/UNIT;
  }finally{decoder.release();}
 }
 private void audio(short[] pcm,int length)throws Exception{
  MediaCodec a=MediaCodec.createEncoderByType("audio/mp4a-latm");
  try{
   MediaFormat f=MediaFormat.createAudioFormat("audio/mp4a-latm",Voice.SR,1);
   f.setInteger(MediaFormat.KEY_AAC_PROFILE,MediaCodecInfo.CodecProfileLevel.AACObjectLC);
   f.setInteger(MediaFormat.KEY_BIT_RATE,128000);f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE,8192);
   a.configure(f,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);a.start();
   boolean ended=false;int at=0,idle=0,total=length+LEAD+5*UNIT;MediaFormat output=null;
   MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
   while(!cancel){
    if(!ended){
     int id=a.dequeueInputBuffer(8000);
     if(id>=0){ByteBuffer b=a.getInputBuffer(id);b.clear();int n=Math.min(total-at,Math.min(UNIT,b.remaining()/2));
      ShortBuffer dst=b.order(ByteOrder.nativeOrder()).asShortBuffer();
      if(at<LEAD){for(int j=0;j<n;j++)dst.put(marker(at+j));}
      else{int copy=Math.max(0,Math.min(n,length+LEAD-at));if(copy>0)dst.put(pcm,at-LEAD,copy);while(copy++<n)dst.put((short)0);}
      a.queueInputBuffer(id,0,n*2,at*1000000L/Voice.SR,n==0?4:0);
      at+=n;ended=n==0;
     }
    }
    int idx=a.dequeueOutputBuffer(info,8000);
    if(idx==-2){output=a.getOutputFormat();audio=mux.addTrack(output);}
    if(idx>=0){
     idle=0;if((info.flags&2)==0&&info.size>0)packets.add(new Packet(a.getOutputBuffer(idx),info));
     a.releaseOutputBuffer(idx,false);if((info.flags&4)!=0)break;
    }else if(++idle>1000)throw new IOException("AAC timeout");
   }
   if(!cancel){
    int frames=(length+UNIT-1)/UNIT;
    int skip;
    try{skip=LEAD/UNIT+priming(output);}catch(Exception e){
     android.util.Log.w("Lumo","AAC timing fallback",e);
     int delay=output!=null&&output.containsKey("encoder-delay")?output.getInteger("encoder-delay"):2048;
     skip=LEAD/UNIT+Math.min(4,Math.max(0,(delay+UNIT/2)/UNIT));
    }
    if(!cancel){
     if(packets.size()<skip+frames)throw new IOException("incomplete AAC");
     packets.subList(0,skip).clear();packets.subList(frames,packets.size()).clear();
     for(int j=0;j<frames;j++)packets.get(j).time=j*1000000L*UNIT/Voice.SR;
    }
   }
  }finally{a.release();}
 }
 void glSetup(Surface surface){
  d=eglGetDisplay(EGL_DEFAULT_DISPLAY);
  int[] version=new int[2];if(!eglInitialize(d,version,0,version,1))throw new IllegalStateException("EGL init");
  EGLConfig[] configs=new EGLConfig[1];int[] count=new int[1];
  int[] attrs={EGL_RENDERABLE_TYPE,EGL_OPENGL_ES2_BIT,EGL_SURFACE_TYPE,EGL_WINDOW_BIT,EGL_RED_SIZE,8,EGL_GREEN_SIZE,8,EGL_BLUE_SIZE,8,EGL_DEPTH_SIZE,16,0x3142,1,EGL_NONE};
  eglChooseConfig(d,attrs,0,configs,0,1,count,0);
  if(count[0]<1){attrs[12]=EGL_NONE;eglChooseConfig(d,attrs,0,configs,0,1,count,0);}
  if(count[0]<1)throw new IllegalStateException("EGL config");
  context=eglCreateContext(d,configs[0],EGL_NO_CONTEXT,new int[]{EGL_CONTEXT_CLIENT_VERSION,2,EGL_NONE},0);
  window=eglCreateWindowSurface(d,configs[0],surface,new int[]{EGL_NONE},0);
  if(!eglMakeCurrent(d,window,window,context))throw new IllegalStateException("EGL surface");
 }
 private void drain(boolean last)throws Exception{
  MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();int idle=0;
  while(!cancel){
   int idx=enc.dequeueOutputBuffer(info,last?10000:0);
   if(idx==-1){if(!last)return;if(++idle>1200)throw new IOException("AVC timeout");}
   else if(idx==-2){
    video=mux.addTrack(enc.getOutputFormat());mux.start();running=true;
   }else if(idx>=0){
    idle=0;
    if(info.size>0&&(info.flags&2)==0){
     ByteBuffer data=enc.getOutputBuffer(idx);data.position(info.offset);data.limit(info.offset+info.size);
     mux.writeSampleData(video,data,info);writeAudio(info.presentationTimeUs);
    }
    enc.releaseOutputBuffer(idx,false);if((info.flags&4)!=0)return;
   }
  }
 }
 private void writeAudio(long time){
  while(ap<packets.size()&&packets.get(ap).time<=time){
   Packet p=packets.get(ap++);MediaCodec.BufferInfo i=new MediaCodec.BufferInfo();i.set(0,p.bytes.length,p.time,1);
   mux.writeSampleData(audio,ByteBuffer.wrap(p.bytes),i);
  }
 }
 void render(Context ctx,Scene scene,File output,int w,int h,int fps,int ms,Progress progress)throws Exception{
  Surface surface=null;
  try{
   mux=new MediaMuxer(output.getAbsolutePath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
   audio(scene.voice.pcm,ms>=scene.voice.duration?scene.voice.pcm.length:(int)(ms*(long)Voice.SR/1000));
   if(cancel)return;
   Scene.check(audio>=0&&!packets.isEmpty(),"AAC");
   MediaFormat f=MediaFormat.createVideoFormat("video/avc",w,h);
   f.setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
   f.setInteger(MediaFormat.KEY_BIT_RATE,Math.max(2000000,w*h*6));f.setInteger(MediaFormat.KEY_FRAME_RATE,fps);f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,1);
   enc=MediaCodec.createEncoderByType("video/avc");enc.configure(f,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);
   surface=enc.createInputSurface();enc.start();
   glSetup(surface);Stage stage=new Stage();stage.init(ctx.getAssets());
   int count=(ms*fps+999)/1000;
   int prev=-1;
   for(int j=0;j<count&&!cancel;j++){
    drain(false);
    int t=(int)(1000L*j/fps);
    stage.render(scene,t,j/(float)fps,w,h);
    EGLExt.eglPresentationTimeANDROID(d,window,j*1000000000L/fps);
    if(!eglSwapBuffers(d,window))throw new IOException("EGL swap");
    int pct=100*j/count;if(pct!=prev){progress.update(pct);prev=pct;}
   }
   if(cancel)return;
   enc.signalEndOfInputStream();drain(true);
   if(cancel)return;
   writeAudio(Long.MAX_VALUE);mux.stop();running=false;
  }finally{
   if(d!=EGL_NO_DISPLAY){
    eglMakeCurrent(d,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
    if(window!=EGL_NO_SURFACE)eglDestroySurface(d,window);
    if(context!=EGL_NO_CONTEXT)eglDestroyContext(d,context);
    eglReleaseThread();eglTerminate(d);
   }
   if(surface!=null)surface.release();
   if(enc!=null)enc.release();
   if(mux!=null){if(running)try{mux.stop();}catch(Exception ignored){}mux.release();}
   packets.clear();
  }
 }
}
