package ma.lumo.studio;

import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import org.json.*;
import static ma.lumo.studio.Checks.check;

/** LM-006. Small deterministic failure fixtures, without audio files in the repository. */
final class ExportChecks {
 interface Trial {void run()throws Exception;}
 static void reject(String label,Trial trial)throws Exception{
  boolean refused=false;
  try{trial.run();}catch(IOException|JSONException e){refused=true;}
  check(refused,label);
 }
 static DataInputStream stream(byte[] raw){return new DataInputStream(new ByteArrayInputStream(raw));}
 static byte[] animation(int frames,boolean moving,boolean channel,boolean corruptTime)throws Exception{
  int keys=frames+1;
  JSONObject motion=new JSONObject("{\"target\":{\"node\":0,\"path\":\"weights\"},\"sampler\":0}");
  JSONObject anim=new JSONObject().put("samplers",new JSONArray("[{\"input\":0,\"output\":1}]"))
   .put("channels",channel?new JSONArray().put(motion):new JSONArray());
  JSONObject info=new JSONObject().put("extras",new JSONObject().put("frameRate",24).put("durationMs",1000))
   .put("scenes",new JSONArray("[{\"name\":\"LUMO\"}]")).put("animations",new JSONArray().put(anim))
   .put("nodes",new JSONArray("[{\"mesh\":0}]")).put("meshes",new JSONArray("[{\"primitives\":[{\"targets\":[{}]}]}]"))
   .put("buffers",new JSONArray().put(new JSONObject().put("byteLength",keys*8)));
  JSONArray views=new JSONArray(),accessors=new JSONArray();
  for(int i=0;i<2;i++){
   views.put(new JSONObject().put("byteOffset",i*keys*4).put("byteLength",keys*4));
   accessors.put(new JSONObject().put("bufferView",i).put("componentType",5126).put("count",keys).put("type","SCALAR"));
  }
  byte[] meta=info.put("bufferViews",views).put("accessors",accessors).toString().getBytes(StandardCharsets.UTF_8);
  int size=(meta.length+3)/4*4,total=28+size+keys*8;
  ByteBuffer b=ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN);
  b.putInt(0x46546c67).putInt(2).putInt(total).putInt(size).putInt(0x4e4f534a).put(meta);
  while(b.position()%4!=0)b.put((byte)' ');
  b.putInt(keys*8).putInt(0x004e4942);
  for(int i=0;i<keys;i++)b.putFloat(corruptTime&&i==frames?.6f:i/24f);
  for(int i=0;i<keys;i++)b.putFloat(moving&&i==3?.7f:0);
  return b.array();
 }
 static void run()throws Exception{
  Scene scene=StudioChecks.sample(1);
  ExportCheck e=new ExportCheck(scene,320,320,24,1000,()->false);
  scene.add(new Scene.Cue(410,90,-1,6,1,true));
  JSONObject motion=scene.pack(false).put("fps",24);
  e.motion(motion);
  motion.getJSONArray("cues").getJSONObject(0).put("at",415);
  reject("edited timing with the same cue count",()->e.motion(motion));
  int count=scene.voice.pcm.length;
  e.audioLevel(Arrays.copyOf(scene.voice.pcm,count+956),count+956);
  reject("missing decoded AAC",()->e.audioLevel(scene.voice.pcm,count-2100));
  reject("unexpected silence",()->e.audioLevel(new short[count],count));
  ExportCheck quiet=new ExportCheck(new Scene(new Voice(new short[count]),"quiet"),320,320,24,1000,()->false);
  quiet.audioLevel(new short[count],count);
  reject("unexpected sound",()->quiet.audioLevel(scene.voice.pcm,count));
  byte[] valid=animation(24,true,true,false);
  e.glb(stream(valid),valid.length);
  for(byte[] bad:new byte[][]{Arrays.copyOf(valid,valid.length-1),animation(24,false,true,false),
    animation(24,true,false,false),animation(24,true,true,true),animation(23,true,true,false)}){
   reject("short, static, missing or mistimed animation",()->e.glb(stream(bad),bad.length));
  }
  byte[] data=new byte[140345];new Random(34).nextBytes(data);
  Path file=Files.createTempFile("lm006",".bin");
  try{
   Files.write(file,data);
   e.compare(file.toFile(),new ByteArrayInputStream(data){
    public int read(byte[] b,int off,int n){return super.read(b,off,Math.min(n,37));}
   });
   for(int length:new int[]{0,16,data.length-1,data.length+1}){
    reject("wrong readback length",()->e.compare(file.toFile(),stream(Arrays.copyOf(data,length))));
   }
   byte[] changed=data.clone();changed[changed.length-1]^=1;
   reject("same length different bytes",()->e.compare(file.toFile(),stream(changed)));
   reject("read refused",()->e.compare(file.toFile(),null));
   ExportCheck cancelled=new ExportCheck(scene,320,320,24,1000,()->true);
   reject("cancel compare",()->cancelled.compare(file.toFile(),stream(data)));
   reject("incomplete zip",()->e.archive(file.toFile(),true,null));
  }finally{Files.deleteIfExists(file);}
  int samples=ExportCheck.samples(scene.voice,1000);
  ByteBuffer wav=ByteBuffer.allocate(44+samples*2).order(ByteOrder.LITTLE_ENDIAN);
  wav.putInt(0x46464952).putInt(36+2*samples).putInt(0x45564157).putInt(0x20746d66).putInt(16).putInt(0x10001);
  wav.putInt(44100).putInt(88200).putInt(0x100002).putInt(0x61746164).putInt(samples*2);
  wav.asShortBuffer().put(scene.voice.pcm,0,samples);
  e.wave(stream(wav.array()),wav.capacity());
  wav.array()[102]^=1;
  reject("altered audio",()->e.wave(stream(wav.array()),wav.capacity()));
  check(ExportCheck.samples(new Voice(new short[44117]),1000)==44117,"full final partial millisecond");
  System.out.println("LM-006 failed readback, cancellation, WAV, AAC levels, altered cues, static animation and invalid clock rejected");
 }
}
