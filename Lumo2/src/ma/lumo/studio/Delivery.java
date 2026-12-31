package ma.lumo.studio;

import android.content.ContentResolver;
import android.graphics.*;
import android.media.*;
import android.net.Uri;
import android.os.Build;
import java.io.*;
import java.nio.*;
import static java.lang.Math.*;
import static ma.lumo.studio.ExportCheck.require;

/** LM-006. Check the private render before publishing, then reopen the user's actual document. */
final class Delivery {
 static final String VALIDATE="فحص محتوى التصدير…",WRITE="حفظ الملف…",READ="مقارنة الملف المحفوظ…";
 interface Status {void show(String stage);}
 private Delivery(){}

 static String publish(ContentResolver resolver,Uri uri,File file,int kind,ExportCheck expected,Status status)throws Exception{
  expected.running();status.show(VALIDATE);
  String result=verify(file,kind,expected);
  expected.running();status.show(WRITE);
  try(InputStream src=new FileInputStream(file);OutputStream out=resolver.openOutputStream(uri,"wt")){
   require(out!=null,"Cannot open output");
   byte[] buffer=new byte[131072];
   for(int n;(n=src.read(buffer))!=-1;){
    expected.running();out.write(buffer,0,n);
   }
   out.flush();
  }
  expected.running();status.show(READ);
  expected.compare(file,resolver.openInputStream(uri));expected.running();
  return result;
 }
 static String verify(File file,int kind,ExportCheck expected)throws Exception{
  require(file.length()>0,"Empty render");
  String summary;
  if(kind==0){
   try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(file)))){
    expected.glb(in,file.length());
   }
   summary="حركة المجسّم ومسار الوجه   ·   "+(expected.frames+1)+" مفاتيح زمنية   ·   بلا صوت";
  }else if(kind==1){
   expected.archive(file,false,null);
   summary="حركة المجسّم ومسار الوجه   ·   WAV مطابق للتسجيل   ·   خطة الحركات";
  }else if(kind==2){
   try(Alpha alpha=new Alpha(expected.width,expected.height)){
    expected.archive(file,true,alpha);
   }
   summary=expected.frames+" إطار PNG متسلسل بخلفية شفافة   ·   WAV مطابق للتسجيل";
  }else{
   require(kind==3,"Unknown export");mp4(file,expected);
   summary=expected.frames+" إطار فيديو متحرك   ·   قراءة صوت AAC ومقارنة مستواه   ·   توقيت المسارين";
  }
  return summary+"\nالمدة   "+Art.time(expected.ms)+"   ·   تطابق الملف بعد إعادة فتحه";
 }
 private static final class Alpha implements ExportCheck.Frames,AutoCloseable {
  final int w,h;
  final int[] row;
  final BitmapFactory.Options options=new BitmapFactory.Options();
  Alpha(int w,int h){
   this.w=w;this.h=h;row=new int[w];options.inMutable=true;options.inScaled=false;
   options.inPreferredConfig=Bitmap.Config.ARGB_8888;
  }
  public void read(byte[] bytes,int n)throws IOException{
   Bitmap image=BitmapFactory.decodeByteArray(bytes,0,n,options);
   require(image!=null,"Cannot decode PNG");
   if(options.inBitmap!=null&&image!=options.inBitmap)options.inBitmap.recycle();
   options.inBitmap=image;
   require(image.getWidth()==w&&image.getHeight()==h&&image.hasAlpha(),"Missing PNG alpha");
   boolean clear=false,actor=false;
   // Sample the centre row first, then look everywhere if the pose moved off-centre.
   for(int j=0;j<h&&!(clear&&actor);j++){
    image.getPixels(row,0,w,0,(h/2+j)%h,w,1);
    for(int rgba:row){
     if((rgba>>>24)==0)clear=true;
     if((rgba>>>24)>127)actor=true;
     if(clear&&actor)break;
    }
   }
   require(clear&&actor,"Opaque or empty PNG");
  }
  public void close(){if(options.inBitmap!=null)options.inBitmap.recycle();}
 }
 private static void mp4(File file,ExportCheck e)throws Exception{
  MediaExtractor media=new MediaExtractor();
  int video=-1,audio=-1;
  try{
   media.setDataSource(file.getAbsolutePath());
   for(int i=0;i<media.getTrackCount();i++){
    MediaFormat f=media.getTrackFormat(i);String mime=f.getString(MediaFormat.KEY_MIME);
    if("video/avc".equals(mime)){
     video=i;require(f.getInteger(MediaFormat.KEY_WIDTH)==e.width&&f.getInteger(MediaFormat.KEY_HEIGHT)==e.height,"AVC dimensions");
    }else if("audio/mp4a-latm".equals(mime)){
     audio=i;require(f.getInteger(MediaFormat.KEY_SAMPLE_RATE)==Voice.SR&&f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)==1,"AAC format");
    }else throw new IOException("Unexpected media track");
    if(f.containsKey(MediaFormat.KEY_DURATION)){
     long tolerance=(long)ceil(1000000.0/e.fps)+25000;
     require(abs(f.getLong(MediaFormat.KEY_DURATION)-e.ms*1000L)<=tolerance,"MP4 duration");
    }
   }
   require(media.getTrackCount()==2&&video>=0&&audio>=0,"Audio and video required");
   media.selectTrack(video);media.selectTrack(audio);
   ByteBuffer packet=ByteBuffer.allocateDirect(max(1048576,e.width*e.height*2));
   int pictures=0,units=0;
   while(media.getSampleTrackIndex()>=0){
    e.running();packet.clear();
    require(media.readSampleData(packet,0)>0,"Empty media packet");
    boolean picture=media.getSampleTrackIndex()==video;
    long expected=picture?1000000L*pictures++/e.fps:1024000000L*units++/Voice.SR;
    require(abs(media.getSampleTime()-expected)<3000,"Discontinuous media clock");
    if(!media.advance())break;
   }
   require(pictures==e.frames,"Missing video frames");
   require(units==(ExportCheck.samples(e.scene.voice,e.ms)+1023)/1024,"Missing AAC packets");
  }finally{media.release();}
  MediaExtractor audioSource=new MediaExtractor();
  try{
   audioSource.setDataSource(file.getAbsolutePath());
   int length=ExportCheck.samples(e.scene.voice,e.ms);
   Sound.Samples samples=Sound.readAudio(audioSource,length+2048,e.cancel);
   e.audioLevel(samples.buffer,samples.used);
  }finally{audioSource.release();}
  // Verify decodability and visible change, independently of timestamps or metadata.
  MediaMetadataRetriever reader=new MediaMetadataRetriever();
  Bitmap first=null;boolean moved=false;
  try{
   reader.setDataSource(file.getAbsolutePath());
   for(int frame:new int[]{0,e.frames/2,e.frames-1}){
    e.running();long time=frame*1000000L/e.fps;
    Bitmap sample=Build.VERSION.SDK_INT>=27?
     reader.getScaledFrameAtTime(time,MediaMetadataRetriever.OPTION_CLOSEST,320,320):
     reader.getFrameAtTime(time,MediaMetadataRetriever.OPTION_CLOSEST);
    require(sample!=null,"Unreadable video frame");
    if(first==null)first=sample;
    else{moved|=!sample.sameAs(first);sample.recycle();}
   }
   require(moved,"No visible motion in video");
  }finally{if(first!=null)first.recycle();reader.release();}
 }
}
