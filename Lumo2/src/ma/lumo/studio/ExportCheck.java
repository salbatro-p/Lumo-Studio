package ma.lumo.studio;

import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import org.json.*;
import static java.lang.Math.*;

/** LM-006. Validate the files emitted by our own encoders, never a generic import format. */
final class ExportCheck {
 final Scene scene;
 final int width,height,fps,ms,frames;
 interface Frames {void read(byte[] data,int length)throws Exception;}
 interface Cancel {boolean stopped();}
 final Cancel cancel;
 ExportCheck(Scene s,int w,int h,int fps,int length,Cancel cancel){
  scene=s;width=w;height=h;this.fps=fps;ms=length;this.cancel=cancel;
  frames=(length*fps+999)/1000;
 }
 static int samples(Voice voice,int length){
  return length>=voice.duration?voice.pcm.length:(int)(length*(long)Voice.SR/1000);
 }
 static void require(boolean ok,String issue)throws IOException{
  if(!ok)throw new IOException(issue);
 }
 void running()throws InterruptedIOException{if(cancel.stopped())throw new InterruptedIOException();}
 // AAC is lossy and ends at a packet boundary. Compare decoded levels in 100 ms
 // windows so an all-silent track cannot pass for speech, or the reverse.
 void audioLevel(short[] decoded,int used)throws IOException{
  int count=samples(scene.voice,ms);
  require(used>=count&&used<=count+1024,"Decoded AAC length");
  double source=0,actual=0,overlap=0;
  for(int i=0;i<count;){
   running();
   double a=0,b=0;
   for(int end=min(i+Voice.SR/10,count);i<end;i++){
    double x=scene.voice.pcm[i],y=decoded[i];
    a+=x*x;b+=y*y;
   }
   source+=a;actual+=b;overlap+=sqrt(a*b);
  }
  if(max(source,actual)<count*32.0*32)return;
  require(actual>source*.01&&source>actual*.01&&overlap>sqrt(actual*source)*.65,"Unexpected AAC levels");
 }
 static int le(DataInputStream in)throws IOException{return Integer.reverseBytes(in.readInt());}
 // Read back the destination byte-for-byte after closing its writer. Do not assume
 // matching read boundaries, a seekable provider or a meaningful reported size.
 void compare(File verified,InputStream actual)throws IOException{
  require(actual!=null,"Unreadable destination");
  try(DataInputStream saved=new DataInputStream(actual);InputStream original=new FileInputStream(verified)){
   byte[] a=new byte[65536],b=new byte[a.length];
   long length=0;
   for(int n;(n=original.read(a))!=-1;){
    running();saved.readFully(b,0,n);
    require(Arrays.equals(a,b),"Saved bytes changed");length+=n;
   }
   require(length>0&&saved.read()==-1,"Empty or oversized output");
  }
 }
 void wave(DataInputStream in,long bytes)throws IOException{
  int n=samples(scene.voice,ms);
  require(bytes==44L+2L*n&&le(in)==0x46464952&&le(in)==bytes-8&&le(in)==0x45564157,"WAV length");
  require(le(in)==0x20746d66&&le(in)==16&&le(in)==0x00010001&&le(in)==Voice.SR&&
   le(in)==Voice.SR*2&&le(in)==0x00100002&&le(in)==0x61746164&&le(in)==n*2,"WAV format");
  byte[] data=new byte[16384];ShortBuffer pcm=ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
  for(int pos=0;pos<n;pos+=pcm.capacity()){
   running();
   int count=min(pcm.capacity(),n-pos);in.readFully(data,0,count*2);
   for(int j=0;j<count;j++)if(pcm.get(j)!=scene.voice.pcm[pos+j])throw new IOException("WAV samples changed");
  }
  require(in.read()==-1,"WAV trailing bytes");
 }
 private static ByteBuffer floats(JSONObject doc,ByteBuffer bin,int index,int count,String type)throws Exception{
  JSONObject acc=doc.getJSONArray("accessors").getJSONObject(index);
  int stride=type.equals("SCALAR")?1:type.equals("VEC3")?3:4;
  require(acc.getInt("componentType")==5126&&type.equals(acc.getString("type"))&&acc.getInt("count")==count,"GLB samples");
  JSONObject view=doc.getJSONArray("bufferViews").getJSONObject(acc.getInt("bufferView"));
  long at=(long)view.optInt("byteOffset",0)+acc.optInt("byteOffset",0),length=(long)count*stride*4;
  require(view.optInt("buffer",0)==0&&at>=0&&length==view.getInt("byteLength")&&at+length<=bin.capacity(),"GLB range");
  ByteBuffer values=bin.duplicate();values.position((int)at);values.limit((int)(at+length));
  return values.slice().order(ByteOrder.LITTLE_ENDIAN);
 }
 void glb(DataInputStream in,long total)throws Exception{
  require(le(in)==0x46546c67&&le(in)==2&&le(in)==total,"GLB header");
  int size=le(in);
  require(size>0&&size<=4*1024*1024&&size%4==0&&le(in)==0x4e4f534a,"GLB JSON");
  byte[] metadata=new byte[size];in.readFully(metadata);
  JSONObject doc=new JSONObject(new String(metadata,StandardCharsets.UTF_8));
  int bytes=le(in);
  require(bytes>0&&bytes<=40*1024*1024&&le(in)==0x004e4942&&total==28L+size+bytes&&
   doc.getJSONArray("buffers").getJSONObject(0).getInt("byteLength")==bytes,"GLB binary");
  byte[] data=new byte[bytes];in.readFully(data);require(in.read()==-1,"GLB trailing bytes");
  ByteBuffer bin=ByteBuffer.wrap(data);
  JSONObject extras=doc.getJSONObject("extras");
  require(extras.getInt("frameRate")==fps&&extras.getInt("durationMs")==ms,"GLB duration");
  require(scene.actor().equals(doc.getJSONArray("scenes").getJSONObject(0).getString("name")),"GLB actor");
  JSONObject animation=doc.getJSONArray("animations").getJSONObject(0);
  JSONArray channels=animation.getJSONArray("channels"),samplers=animation.getJSONArray("samplers");
  require(channels.length()>0&&samplers.length()==channels.length(),"GLB channels");
  boolean animated=false,morph=false;
  Set<Integer> clocks=new HashSet<>();
  int keys=frames+1;
  for(int j=0;j<channels.length();j++){
   running();JSONObject channel=channels.getJSONObject(j);
   JSONObject sampler=samplers.getJSONObject(channel.getInt("sampler"));
   int clock=sampler.getInt("input");
   if(clocks.add(clock)){
    ByteBuffer times=floats(doc,bin,clock,keys,"SCALAR");
    for(int i=0;i<keys;i++){
     float value=times.getFloat(),expected=min(i/(float)fps,ms*.001f);
     require(abs(value-expected)<.0001f,"GLB clock");
    }
   }
   JSONObject target=channel.getJSONObject("target");
   JSONObject node=doc.getJSONArray("nodes").getJSONObject(target.getInt("node"));
   String path=target.getString("path"),type;
   int stride;
   if(path.equals("weights")){
    JSONObject mesh=doc.getJSONArray("meshes").getJSONObject(node.getInt("mesh"));
    stride=mesh.getJSONArray("primitives").getJSONObject(0).getJSONArray("targets").length();
    require(stride>0&&stride<=128,"GLB targets");type="SCALAR";morph=true;
   }else{
    require(path.equals("rotation")||path.equals("translation")||path.equals("scale"),"GLB path");
    stride=path.equals("rotation")?4:3;type=stride==4?"VEC4":"VEC3";
   }
   ByteBuffer values=floats(doc,bin,sampler.getInt("output"),type.equals("SCALAR")?keys*stride:keys,type);
   for(int i=0;i<keys*stride;i++){
    float value=values.getFloat();
    require(Float.isFinite(value),"GLB key");
    if(abs(value-values.getFloat(i%stride*4))>.000001f)animated=true;
   }
  }
  require(morph&&animated,"GLB has no animation or facial track");
 }
 private static ZipEntry item(ZipFile archive,String name,long max)throws IOException{
  ZipEntry entry=archive.getEntry(name);
  require(entry!=null&&!entry.isDirectory()&&entry.getSize()>0&&entry.getSize()<=max,"Missing or invalid "+name);
  return entry;
 }
 private static void read(ZipFile zip,ZipEntry entry,byte[] data)throws IOException{
  int count=(int)entry.getSize();
  try(DataInputStream in=new DataInputStream(zip.getInputStream(entry))){
   in.readFully(data,0,count);require(in.read()==-1,"Archive length");
  }
  CRC32 crc=new CRC32();crc.update(data,0,count);require(crc.getValue()==entry.getCrc(),"Archive CRC");
 }
 void motion(JSONObject info)throws Exception{
  Scene cut=scene.trim(ms);
  JSONArray cues=info.getJSONArray("cues");
  require(info.getInt("version")==1&&info.getInt("fps")==fps&&info.getString("character").equalsIgnoreCase(scene.actor())
   &&info.getInt("background")==scene.theme&&abs(info.getDouble("zoom")-scene.zoom)<.00001
   &&cues.length()==cut.cues.size(),"Motion data");
  for(int i=0;i<cues.length();i++){
   Scene.Cue cue=cut.cues.get(i);
   JSONObject exported=cues.getJSONObject(i);
   String key=cue.move>=0?"action":"mouth",value=cue.move>=0?Scene.MOVES[cue.move]:Voice.SHAPES[cue.shape];
   require(exported.getInt("at")==cue.at&&exported.getInt("duration")==cue.length&&value.equals(exported.getString(key))
    &&abs(exported.getDouble("strength")-round(cue.amount*100)/100.0)<.00001,"Motion cue");
  }
 }
 void archive(File file,boolean png,Frames decoder)throws Exception{
  try(ZipFile zip=new ZipFile(file)){
   require(zip.size()==3+(png?frames:1),"Archive count");
   ZipEntry audio=item(zip,"voice.wav",Voice.SR*180L+44);
   try(DataInputStream in=new DataInputStream(new BufferedInputStream(zip.getInputStream(audio)))){
    wave(in,audio.getSize());
   }
   ZipEntry plan=item(zip,"motion.json",1024*1024);
   byte[] metadata=new byte[(int)plan.getSize()];read(zip,plan,metadata);
   JSONObject info=new JSONObject(new String(metadata,StandardCharsets.UTF_8));
   motion(info);
   ZipEntry note=item(zip,"README.txt",65536);read(zip,note,new byte[(int)note.getSize()]);
   if(!png){
    ZipEntry model=item(zip,scene.actor()+".glb",44*1024*1024);
    CRC32 checksum=new CRC32();
    try(DataInputStream in=new DataInputStream(new BufferedInputStream(new CheckedInputStream(zip.getInputStream(model),checksum)))){
     glb(in,model.getSize());
    }
    require(checksum.getValue()==model.getCrc(),"Model CRC");
    return;
   }
   require(info.getInt("width")==width&&info.getInt("height")==height&&info.getInt("frames")==frames,"PNG format");
   byte[] raw=new byte[0];long first=-1;boolean changed=false;
   for(int i=0;i<frames;i++){
    running();
    ZipEntry entry=item(zip,String.format(Locale.US,"frames/%05d.png",i),width*(long)height*5+65536);
    int length=(int)entry.getSize();
    if(raw.length<length)raw=new byte[length+4096];
    read(zip,entry,raw);
    ByteBuffer header=ByteBuffer.wrap(raw);
    require(length>=45&&header.getLong(0)==0x89504e470d0a1a0aL&&header.getInt(12)==0x49484452&&
     header.getInt(16)==width&&header.getInt(20)==height&&raw[25]==6&&header.getInt(length-8)==0x49454e44,"PNG header");
    decoder.read(raw,length);
    if(i==0)first=entry.getCrc();else changed|=entry.getCrc()!=first;
   }
   require(changed,"Static image sequence");
  }
 }
}
