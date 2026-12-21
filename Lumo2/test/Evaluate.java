package ma.lumo.studio;
import java.io.*;
import java.nio.file.*;
import java.nio.*;
import java.util.*;
import org.json.*;
/** Independent approximate centers from a synthesis duration head, never used as model inputs. */
public class Evaluate {
 public static void main(String[] args)throws Exception{
  Acoustic net=new Acoustic(new FileInputStream(args[0]));
  for(String lang:new String[]{"ar","en","tr","fr","es"}){
   String root=args[1]+"/"+lang;
   byte[] bytes=Files.readAllBytes(Paths.get(root+".pcm"));short[] x=new short[bytes.length/2];ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(x);
   Voice v=new Voice(x);Scene s=new Scene(v,lang);Voice.Mouth mouth=new Voice.Mouth();
   long start=System.nanoTime();net.analyze(v);long cost=(System.nanoTime()-start)/1000000;
   JSONArray seq=new JSONArray(new String(Files.readAllBytes(Paths.get(root+".json")),"UTF-8"));int correct=0,all=0,vis=0;
   double last=.5;
   StringBuilder target=new StringBuilder(),predicted=new StringBuilder();
   int open=0,quiet=0;
   for(int t=0;t<v.duration;t+=10){
    v.sample(t,s,mouth);
    if(t<430||t>v.duration-430){quiet++;if(mouth.gap>0)open++;}
   }
   for(int i=0;i<seq.length();i++){
    JSONArray row=seq.getJSONArray(i);int phon=row.getInt(0);double end=row.getDouble(1);
    int t=(int)(500*(last+end));last=end;all++;
    v.sample(t,s,mouth);int shape=mouth.shape;
    if(phon==shape)correct++;
    if(phon==shape||((phon==6)&&(shape==0)))vis++;
    target.append("·AEIOUMFSTL".charAt(phon));predicted.append("·AEIOUMFSTL".charAt(shape));
   }
   System.out.println(lang+" "+correct+"/"+all+" including silent closures "+vis+" open in silent pads "+open+"/"+quiet+" analysis "+cost+" ms\n"+target+"\n"+predicted);
  }
 }
}
