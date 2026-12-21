package ma.lumo.studio;
import java.util.*;
import org.json.*;
import static java.lang.Math.*;

final class Scene {
 static final String[] MOVES={"wave","nod","shake","explain","point","shrug","bow","smile","blink","wink","surprise","left","right","emphasis","welcome","think"};
 static final String[] AR={"تلويح","إيماء","رفض","شرح","إشارة","حيرة","انحناء","ابتسامة","رمشة","غمزة","دهشة","نظر لليسار","نظر لليمين","تأكيد","ترحيب","تفكير"};
 static final String[] SHORT={"لوح","أومئ","ارفض","اشرح","أشر","احتَر","انحن","ابتسم","ارمش","اغمز","اندهش","يسار","يمين","أكد","رحب","فكر"};
 static final String[] TR={"selam","onay","hayır","anlat","işaret","şaşır","eğil","gülümse","kırp","göz kırp","şaşkın","sol","sağ","vurgu","hoş geldin","düşün"};
 static class Cue {
  final int at,length,move,shape;final float amount;
  Cue(int at,int length,int move,int shape,float amount){this.at=at;this.length=length;this.move=move;this.shape=shape;this.amount=amount;}
  String name(){return move>=0?AR[move]:Voice.SHAPES[shape];}
  JSONObject pack()throws JSONException{
   return new JSONObject().put("at",at).put("duration",length).put(move>=0?"action":"mouth",move>=0?MOVES[move]:Voice.SHAPES[shape]).put("strength",(double)Math.round(amount*100)/100);
  }
 }
 final Voice voice;
 String name,method="تلقائي",script="";
 int[] track;
 float gain=1,gate,zoom=1;int lead=0,theme=0;
 boolean auto=true,snow=false;
 String actor(){return snow?"Snow":"LUMO";}
 boolean natural(int ms){
  if(!auto)return false;
  for(Cue c:cues)if((c.move==1||c.move==2||c.move==6||c.move==13)&&ms>=c.at&&ms<c.at+c.length)return false;
  return true;
 }
 ArrayList<Cue> cues=new ArrayList<>();
 Scene(Voice v,String name){voice=v;this.name=name;gate=v.base;}
 Scene(Scene a){voice=a.voice;snow=a.snow;name=a.name;method=a.method;script=a.script;gain=a.gain;gate=a.gate;zoom=a.zoom;lead=a.lead;theme=a.theme;auto=a.auto;track=a.track;cues=new ArrayList<>(a.cues);}
 static int move(String str){
  for(int i=0;i<MOVES.length;i++)if(MOVES[i].equalsIgnoreCase(str)||AR[i].equals(str)||SHORT[i].equals(str)||TR[i].equalsIgnoreCase(str))return i;
  return -1;
 }
 static int id(String x){for(int i=0;i<Voice.SHAPES.length;i++)if(Voice.SHAPES[i].equalsIgnoreCase(x))return i;return -1;}
 static void check(boolean condition,String message){if(!condition)throw new IllegalArgumentException(message);}
 static int duration(int m){return m==8?210:m==9?380:m==1||m==2||m==13?1000:m==0?2100:1700;}
 void add(Cue c){
  check(c.at>=0&&c.at<=voice.duration-30,"التوقيت خارج التسجيل");
  check(c.length>=30&&c.length<=90000&&c.amount>=0&&c.amount<=1,"راجع المدة أو قوة الحركة");
  check(cues.size()<500,"الحد 500 حركة");
  cues.add(new Cue(c.at,min(voice.duration-c.at,c.length),c.move,c.shape,c.amount));
 }
 void demo(String times)throws Exception{
  int[] t=Voice.empty(voice.n);
  for(String line:times.split("\n")){
   String[] a=line.split(" ");if(a.length<3)continue;
   String s=a[2];int start=Integer.parseInt(a[0]),end=Integer.parseInt(a[1]);
   String[] splits=a.length>3?a[3].split(","):new String[0];
   for(int j=0;j<s.length();j++){
    int st=splits.length==s.length()-1&&j>0?Integer.parseInt(splits[j-1]):start+(end-start)*j/s.length();
    int e=splits.length==s.length()-1&&j<s.length()-1?Integer.parseInt(splits[j]):start+(end-start)*(j+1)/s.length();
    int p=Voice.phon(s.substring(j,j+1)); Voice.mark(t,p==6?st-16:st,e,p);
   }
  }
  track=t;method="حروف";
  int[][] a={{250,0},{2140,1},{3500,3},{6800,4},{8150,13},{11180,11},{13400,10},{15950,5},{19350,2},{21650,3},{23800,13},{26260,9},{27400,7},{28270,14},{30600,1},{31450,0}};
  for(int[] q:a)add(new Cue(q[0],duration(q[1]),q[1],-1,.88f));
 }
 // Suggest gestures only inside sufficiently long voiced passages. Keep
 // all existing manual edits and skip time already occupied by another pose.
 int suggest(){
  int added=0,last=-2600;
  int[] cycle={0,1,3,13,4,7,11,3,9,14,1,15};
  for(int i=0;i<voice.n&&cues.size()<500;){
   if(voice.silent(i,gate)){i++;continue;}
   int first=i,end=i,active=0;
   while(i<voice.n&&i-end<=21){
    if(!voice.silent(i,gate)){end=i;active++;}
    i++;
   }
   if(active<25)continue;
   for(int t=first*10;t<=end*10-220&&cues.size()<500;t+=3300){
    if(t-last<2180)continue;
    int id=cycle[added%cycle.length],at=max(0,t-100),len=min(duration(id),end*10-at+230);
    if(id==0&&len<850)id=1;
    boolean clear=true;
    for(Cue c:cues)if(c.move>=0&&(abs(c.at-at)<2180||(c.at+c.length>at-200&&c.at<at+len+200))){clear=false;break;}
    if(!clear)continue;
    add(new Cue(at,len,id,-1,id==0?.94f:.77f));added++;last=t;
   }
  }
  return added;
 }
 static int finite(double n){check(!Double.isNaN(n)&&!Double.isInfinite(n)&&n>=0&&n<=90000,"توقيت غير صالح");return (int)Math.round(n);}
 void timed(JSONArray a,boolean words)throws Exception {
  int[] t=Voice.empty(voice.n);
  check(a.length()>0&&a.length()<=12000,"ملف التوقيت فارغ أو طويل جدا");
  int last=-1,used=0;
  for(int j=0;j<a.length();j++){
   JSONObject o=a.getJSONObject(j);String x=o.getString("text");
   int st=finite(o.getDouble("start_time")*1000),end=finite(o.getDouble("end_time")*1000);
   check(st>=last&&end>=st&&end<=voice.duration+50&&x.length()<=100,"راجع ترتيب التوقيت ومدته بالثواني");last=st;
   for(int f=0;f<x.length();f++){
    int p=Voice.phon(x.substring(f,f+1));if(p==0)continue;
    Voice.mark(t,st+(end-st)*f/x.length(),st+(end-st)*(f+1)/x.length(),p);used++;
   }
  }
  check(used>0,"لا توجد حروف");track=t;method=words?"كلمات":"حروف";script="";
 }
 void commands(String data,int current)throws Exception{
  String value=data.trim(); check(value.length()>0&&value.length()<=1000000,"أدخل نصا أو خطة أصغر");
  int n=move(value);
  if(n>=0){add(new Cue(current,duration(n),n,-1,1));return;}
  JSONTokener reader=new JSONTokener(value);
  Object item=reader.nextValue();
  check((item instanceof JSONArray||item instanceof JSONObject)&&reader.nextClean()==0,"أدخل أمراً واحداً أو خطة JSON صالحة");
  JSONObject json=item instanceof JSONArray?new JSONObject().put("cues",item):(JSONObject)item;
  check(!json.has("version")||json.getInt("version")==1,"إصدار غير مدعوم");
  if(json.has("character")){
   String who=json.getString("character").toLowerCase(Locale.ROOT);
   check(who.equals("lumo")||who.equals("snow"),"اختر Snow أو LUMO");snow=who.equals("snow");
  }
  if(json.has("background")){theme=json.getInt("background");check(theme>=0&&theme<4,"الخلفية غير معروفة");}
  if(json.has("zoom")){zoom=(float)json.getDouble("zoom");check(zoom>=.30f&&zoom<=1.45f,"zoom بين 0.30 و1.45");}
  check(json.has("zoom")||json.has("play")||json.has("seek")||json.has("character")||json.has("background")||json.has("cues")||json.has("original_characters")||json.has("original_words")||json.has("text"),"الخطة تحتاج cues أو توقيت الحروف");
  if(json.has("original_characters"))timed(json.getJSONArray("original_characters"),false);
  else if(json.has("original_words"))timed(json.getJSONArray("original_words"),true);
  else if(json.has("text")){script=json.getString("text");check(script.length()<=10000,"النص طويل");track=script.isEmpty()?null:voice.align(script,gate);method=track==null?"تلقائي":"نص تقديري";}
  if(json.has("cues")){
   JSONArray arr=json.getJSONArray("cues");check(arr.length()<=500,"الحد 500 حركة");if(json.optBoolean("replace",false))cues.clear();
   for(int j=0;j<arr.length();j++){
    JSONObject o=arr.getJSONObject(j);int at=finite(o.getDouble("at"));
    int mo=move(o.optString("action","")),shape=id(o.optString("mouth",""));
    check(o.has("action")!=o.has("mouth")&&(mo>=0||shape>=0),"أمر غير معروف في السطر "+(j+1));
    int len=o.has("duration")?finite(o.getDouble("duration")):mo>=0?duration(mo):110;
    add(new Cue(at,len,mo,shape,(float)(o.has("strength")?o.getDouble("strength"):1)));
   }
  }
 }
 Scene trim(int duration){
  Scene out=new Scene(this);out.cues.clear();
  for(Cue c:cues){
   int length=min(c.length,duration-c.at);
   if(length>=30)out.cues.add(new Cue(c.at,length,c.move,c.shape,c.amount));
  }
  return out;
 }
 JSONObject pack(boolean full)throws JSONException{
  JSONObject o=new JSONObject().put("version",1).put("character",snow?"snow":"lumo").put("background",theme).put("zoom",zoom).put("replace",true);
  JSONArray a=new JSONArray();for(Cue c:cues)a.put(c.pack());o.put("cues",a);
  if(full){
   o.put("name",name).put("gain",gain).put("lead",lead).put("gate",gate).put("theme",theme).put("zoom",zoom).put("auto",auto).put("method",method).put("script",script);
   if(track!=null){StringBuilder b=new StringBuilder();for(int x:track)b.append((char)(65+x));o.put("track",b.toString());}
  }
  return o;
 }
 void restore(JSONObject o)throws Exception{
  commands(o.toString(),0);gain=(float)o.getDouble("gain");lead=o.getInt("lead");gate=(float)o.getDouble("gate");theme=o.getInt("theme");zoom=(float)o.getDouble("zoom");auto=o.getBoolean("auto");method=o.getString("method");script=o.getString("script");
  if(o.has("track")){String s=o.getString("track");check(s.length()==voice.n,"ملف مختلف");track=new int[voice.n];for(int i=0;i<voice.n;i++)track[i]=s.charAt(i)-65;}
 }
 void actions(int ms,float[] values) {
  Arrays.fill(values,0);
  for(Cue c:cues){
   if(c.move<0||ms<c.at||ms>=c.at+c.length)continue;
   float u=(ms-c.at)/(float)c.length;
   float e=Voice.clamp(min(u,1-u)*5);e=e*e*(3-2*e);
   if(c.move==1||c.move==2||c.move==13)e*=sin(u*(c.move==2?4:2)*PI);
   if(c.move==8||c.move==9)e=Voice.clamp(min(u,1-u)*2.7f);
   if(abs(values[c.move])<abs(e*c.amount))values[c.move]=e*c.amount;
  }
 }
}
