package ma.lumo.studio;
import android.content.*;
import android.media.*;
import android.net.Uri;
import java.nio.*;
import java.io.*;
import java.util.*;
import android.util.AtomicFile;
import org.json.*;

final class Sound {
 static final int RATE=Voice.SR;
 static byte[] read(InputStream input,int max)throws IOException{
  try(InputStream in=input){ByteArrayOutputStream os=new ByteArrayOutputStream();byte[] chunk=new byte[16384];
   for(int n;(n=in.read(chunk))!=-1;){if(n+os.size()>max)throw new IOException("ملف كبير");os.write(chunk,0,n);}return os.toByteArray();}
 }
 static short[] fromBytes(byte[] b){short[] x=new short[b.length/2];ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(x);return x;}
 static File data(Context c){return new File(c.getFilesDir(),"recording.raw");}
 static Voice analyze(Context ctx,short[] data)throws Exception{
  Voice voice=new Voice(data);
  new Acoustic(ctx.getAssets().open("voice.bin")).analyze(voice);
  return voice;
 }
 static Scene demo(Context c)throws Exception{
  Voice v=new Voice(fromBytes(read(c.getAssets().open("burak.pcm"),RATE*180)));
  Scene scene=new Scene(v,"Burak  ·  Türkçe");scene.demo(Stage.read(c.getAssets(),"burak.txt"));return scene;
 }
 static void save(Context c,Scene s,String key,boolean newAudio)throws Exception{
  String json=s.pack(true).put("key",key).toString();
  if(newAudio&&!key.equals("demo")){
   File file=new File(c.getFilesDir(),key+".raw");AtomicFile atomic=new AtomicFile(file); FileOutputStream out=atomic.startWrite();
   try{
    ByteBuffer buf=ByteBuffer.allocate(16384).order(ByteOrder.LITTLE_ENDIAN);
    int i=0;
    while(i<s.voice.pcm.length){buf.clear();int len=Math.min(8192,s.voice.pcm.length-i);buf.asShortBuffer().put(s.voice.pcm,i,len);out.write(buf.array(),0,len*2);i+=len;}
    atomic.finishWrite(out);
   }catch(Exception e){atomic.failWrite(out);throw e;}
  }
  if(!c.getSharedPreferences("lumo",0).edit().putString("active",json).commit())throw new IOException("save");
  File[] files=c.getFilesDir().listFiles();if(files!=null)for(File f:files)if(f.getName().matches("clip[0-9]+[.]raw")&&!f.getName().equals(key+".raw"))f.delete();
 }
 static Scene load(Context c,JSONObject o)throws Exception{
  Scene s;
  if(o==null)return demo(c);
  String key=o.getString("key");
  if(key.equals("demo"))s=demo(c);
  else{
   Scene.check(key.matches("clip[0-9]+"),"clip");
   short[] pcm=fromBytes(read(new FileInputStream(new File(c.getFilesDir(),key+".raw")),RATE*180));
   s=new Scene(analyze(c,pcm),o.getString("name"));
  }
  s.restore(o);return s;
 }
 // Stream a single audio track to mono 44.1 kHz. No storage or internet permission needed.
 static Voice decode(Context ctx,Uri uri)throws Exception{
  Scene.check(uri!=null&&"content".equals(uri.getScheme()),"اختر ملفا من الجهاز");
  MediaExtractor ex=new MediaExtractor();MediaCodec codec=null;
  try{
   ex.setDataSource(ctx,uri,null);
   int ix=0;while(ix<ex.getTrackCount()&&!ex.getTrackFormat(ix).getString(MediaFormat.KEY_MIME).startsWith("audio/"))ix++;
   Scene.check(ix<ex.getTrackCount(),"لا يوجد مسار صوتي");
   ex.selectTrack(ix);MediaFormat in=ex.getTrackFormat(ix);
   if(in.containsKey(MediaFormat.KEY_DURATION))Scene.check(in.getLong(MediaFormat.KEY_DURATION)<=90100000,"أقصى مدة 90 ثانية");
   String mime=in.getString(MediaFormat.KEY_MIME);
   Samples out=new Samples();out.configure(in);
   if(mime.equals("audio/raw")){
    ByteBuffer b=ByteBuffer.allocateDirect(524288);
    while(true){b.clear();int n=ex.readSampleData(b,0);if(n<0)break;b.position(0);b.limit(n);out.consume(b);if(!ex.advance())break;}
   }else{
    codec=MediaCodec.createDecoderByType(mime);codec.configure(in,null,null,0);codec.start();
    MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();boolean eos=false;int idle=0;
    while(true){
     if(!eos){int id=codec.dequeueInputBuffer(10000);if(id>=0){
       ByteBuffer b=codec.getInputBuffer(id);b.clear();int n=ex.readSampleData(b,0);
       if(n<0){codec.queueInputBuffer(id,0,0,0,4);eos=true;}
       else{codec.queueInputBuffer(id,0,n,Math.max(0,ex.getSampleTime()),0);ex.advance();}
     }}
     int id=codec.dequeueOutputBuffer(info,10000);
     if(id==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED)out.configure(codec.getOutputFormat());
     if(id>=0){
      idle=0;ByteBuffer b=codec.getOutputBuffer(id);b.position(info.offset);b.limit(info.offset+info.size);
      if(info.size>0)out.consume(b);
      codec.releaseOutputBuffer(id,false);if((info.flags&4)!=0)break;
     }else if(++idle>400)throw new IOException("تعذر فك الصوت");
    }
   }
   return analyze(ctx,Arrays.copyOf(out.buffer,out.used));
  }finally{ex.release();if(codec!=null)codec.release();}
 }
 static class Samples {
  short[] buffer=new short[RATE*90];int used,rate,ch,format;float prev;double index;
  void configure(MediaFormat f){
   rate=f.getInteger(MediaFormat.KEY_SAMPLE_RATE);ch=f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
   format=f.containsKey(MediaFormat.KEY_PCM_ENCODING)?f.getInteger(MediaFormat.KEY_PCM_ENCODING):2;
   Scene.check(rate>0&&ch>0&&ch<=16&&(format==2||format==3||format==4),"صيغة غير مدعومة، جرّب WAV 16 bit");
  }
  void consume(ByteBuffer b){
   b.order(ByteOrder.LITTLE_ENDIAN);int stride=(format==4?4:format==3?1:2)*ch;
   double ratio=(double)rate/RATE;
   while(b.remaining()>=stride){
    float sample=0;for(int j=0;j<ch;j++)sample+=format==4?32767*b.getFloat():format==3?((b.get()&255)-128)*256:b.getShort();sample/=ch;
    if(used==0)prev=sample;
    while(index<1){
     Scene.check(used<buffer.length,"أقصى مدة 90 ثانية");
     buffer[used++]=(short)Math.max(-32768,Math.min(32767,prev+(sample-prev)*index));index+=ratio;
    }
    index-=1;prev=sample;
   }
  }
 }
 static AudioAttributes speech(){
  return new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
 }
 static AudioTrack make(Voice v){
  AudioTrack t=new AudioTrack.Builder().setAudioAttributes(speech()).setAudioFormat(new AudioFormat.Builder().setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()).setBufferSizeInBytes(v.pcm.length*2).setTransferMode(AudioTrack.MODE_STATIC).build();
  try{
   if(t.getState()==AudioTrack.STATE_UNINITIALIZED||t.write(v.pcm,0,v.pcm.length)!=v.pcm.length)throw new IllegalStateException("AudioTrack");
   return t;
  }catch(RuntimeException e){t.release();throw e;}
 }
}
