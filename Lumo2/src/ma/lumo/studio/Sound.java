package ma.lumo.studio;
import android.content.*;
import android.media.*;
import android.net.Uri;
import java.nio.*;
import java.io.*;
import java.util.*;
import org.json.*;

final class Sound {
 static final int RATE=Voice.SR;
 static byte[] read(InputStream input,int max)throws IOException{
  try(InputStream in=input){ByteArrayOutputStream os=new ByteArrayOutputStream();byte[] chunk=new byte[16384];
   for(int n;(n=in.read(chunk))!=-1;){if(n+os.size()>max)throw new IOException("ملف كبير");os.write(chunk,0,n);}return os.toByteArray();}
 }
 static short[] fromBytes(byte[] b){short[] x=new short[b.length/2];ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(x);return x;}
 static Voice analyze(Context ctx,short[] data)throws Exception{
  Voice voice=new Voice(data);
  new Acoustic(ctx.getAssets().open("voice.bin")).analyze(voice);
  return voice;
 }
 static Scene demo(Context c)throws Exception{
  Voice v=new Voice(fromBytes(read(c.getAssets().open("burak.pcm"),RATE*180)));
  Scene scene=new Scene(v,"Burak  ·  Türkçe");scene.language="tr";scene.demo(Stage.read(c.getAssets(),"burak.txt"));return scene;
 }
 // Read-only 2.0 import. Leave the old preferences and the last complete raw file intact.
 static Scene legacy(Context c,JSONObject o)throws Exception{
  String key=o.getString("key");
  Voice voice;
  if(key.equals("demo"))voice=demo(c).voice;
  else{
   Scene.check(key.matches("clip[0-9]+"),"معرّف التسجيل القديم غير صالح");
   File base=new File(c.getFilesDir(),key+".raw"),backup=new File(base+".bak");
   byte[] bytes=read(new FileInputStream(backup.exists()?backup:base),RATE*180);
   Scene.check(bytes.length%2==0,"التسجيل القديم ناقص");
   voice=analyze(c,fromBytes(bytes));
  }
  Scene s=new Scene(voice,o.getString("name"));
  s.restore(o);return s;
 }
 // Stream a single audio track to mono 44.1 kHz. No storage or internet permission needed.
 static Voice decode(Context ctx,Uri uri)throws Exception{
  Scene.check(uri!=null&&"content".equals(uri.getScheme()),"اختر ملفا من الجهاز");
  MediaExtractor ex=new MediaExtractor();
  try{
   ex.setDataSource(ctx,uri,null);
   Samples out=readAudio(ex,RATE*90,()->false);
   return analyze(ctx,Arrays.copyOf(out.buffer,out.used));
  }finally{ex.release();}
 }
 // Share the decoder with LM-006. Reopening an export must not run inference again.
 static Samples readAudio(MediaExtractor ex,int capacity,ExportCheck.Cancel cancel)throws Exception{
  MediaCodec codec=null;
  try{
   int ix=0;while(ix<ex.getTrackCount()&&!ex.getTrackFormat(ix).getString(MediaFormat.KEY_MIME).startsWith("audio/"))ix++;
   Scene.check(ix<ex.getTrackCount(),"لا يوجد مسار صوتي");
   ex.selectTrack(ix);MediaFormat in=ex.getTrackFormat(ix);
   if(in.containsKey(MediaFormat.KEY_DURATION))Scene.check(in.getLong(MediaFormat.KEY_DURATION)<=90100000,"أقصى مدة 90 ثانية");
   String mime=in.getString(MediaFormat.KEY_MIME);
   Samples out=new Samples(capacity);out.configure(in);
   if(mime.equals("audio/raw")){
    ByteBuffer b=ByteBuffer.allocateDirect(524288);
    while(true){
     if(cancel.stopped())throw new InterruptedIOException();
     b.clear();int n=ex.readSampleData(b,0);if(n<0)break;b.position(0);b.limit(n);out.consume(b);if(!ex.advance())break;
    }
   }else{
    codec=MediaCodec.createDecoderByType(mime);codec.configure(in,null,null,0);codec.start();
    MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();boolean eos=false;int idle=0;
    while(true){
     if(cancel.stopped())throw new InterruptedIOException();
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
   return out;
  }finally{if(codec!=null)codec.release();}
 }
 static class Samples {
  final short[] buffer;int used,rate,ch,format;float prev;double index;
  Samples(int capacity){buffer=new short[capacity];}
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
