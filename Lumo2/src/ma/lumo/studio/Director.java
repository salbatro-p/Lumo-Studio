package ma.lumo.studio;
import java.util.*;
import java.util.regex.*;
import org.json.*;

/** Text, JSON, and Android intents share this parser. It never opens URIs or runs arbitrary code. */
final class Director {
 static final String RULES="Act as my LUMO Studio animation controller. Respond with one plain command line, no Markdown. Use | as separator. Start with Snow or LUMO. Optional full for head to toe or zoom 30 through zoom 145. Use replace only if I ask to clear earlier gestures. Then write timed actions in seconds, time first and optional duration last. Use only "+String.join(", ",Scene.MOVES)+". Keep gestures inside the clip, no overlapping arm gestures. Finish with play or export. Leave automatic lip sync alone. If duration is unknown, use one gesture starting at 0. Example: Snow | full | 0 wave 1.5 | 0.2 smile | 2 nod | play";
 static final int PLAY=1,PAUSE=2,EXPORT=3;
 static final String EXAMPLE="Snow | full | green | 0 wave | 0.4 smile | 2 nod | 3.3 explain | 5.2 wink | play";
 final Scene scene;
 int transport=0,seek=-1;
 boolean changed=false;
 Director(Scene before,int cursor,String raw)throws Exception{
  scene=new Scene(before);
  String s=raw.trim().replace("\uFEFF","").trim();
  if(s.startsWith("lumo://scene?")){
   String value=null;
   for(String q:s.substring(13).split("&"))if(q.startsWith("cmd=")||q.startsWith("data="))value=java.net.URLDecoder.decode(q.substring(q.indexOf('=')+1),"UTF-8");
   Scene.check(value!=null,"الرابط خاصو أمر cmd");s=value.trim();
  }
  if(s.startsWith("\u0060\u0060\u0060")&&s.endsWith("\u0060\u0060\u0060")&&s.length()>6)s=s.substring(3,s.length()-3).replaceFirst("(?i)^(json|text|lumo)(?=\\s*\\n)","").trim();
  Scene.check(!s.isEmpty()&&s.length()<=1000000,"خصنا أمر أو ملف صغير");
  if(s.startsWith("[")||s.startsWith("{")){
   scene.commands(s,cursor);changed=true;
   if(s.startsWith("{")){
    JSONObject o=new JSONObject(s);
    if(o.has("seek"))seek=Scene.finite(o.getDouble("seek"));
    if(o.has("play"))transport=o.getBoolean("play")?PLAY:PAUSE;
   }
  }else{
   int n=0;for(String part:s.split("[\\r\\n|;؛]+")){
    part=normalize(part);if(part.isEmpty())continue;
    Scene.check(++n<=510,"عدد الأوامر كبير");
    parse(part,cursor);
   }
  }
  Scene.check(changed||seek!=-1||transport!=0,"لم أجد أوامر");
  Scene.check(seek<=scene.voice.duration,"التوقيت أكبر من مدة التسجيل");
 }
 static String normalize(String s){
  s=s.trim().toLowerCase(Locale.ROOT).replaceAll("[\\u064b-\\u065f\\u0670\\u0640]","").replace('٫','.').replace('،',' ').replaceAll("\\s+"," ");
  StringBuilder out=new StringBuilder();
  for(int i=0;i<s.length();i++){char c=s.charAt(i);int d=Character.digit(c,10);out.append(d>=0?(char)('0'+d):c);}
  return out.toString();
 }
 static int millis(String s){
  boolean milli=s.endsWith("ms");String val=s.replaceFirst("m?s$","");
  return Scene.finite(Double.parseDouble(val)*(milli?1:1000));
 }
 static final Pattern LINE=Pattern.compile("^(?:@?([0-9]+(?:[.][0-9]+)?(?:ms|s)?)\\s+)?(.+?)(?:\\s+([0-9]+(?:[.][0-9]+)?(?:ms|s)?))?$");
 void parse(String cmd,int cursor){
  if(cmd.equals("play")||cmd.equals("شغل")||cmd.equals("تشغيل")){transport=PLAY;return;}
  if(cmd.equals("pause")||cmd.equals("وقف")||cmd.equals("توقف")){transport=PAUSE;return;}
  if(cmd.equals("export")||cmd.equals("تصدير")){transport=EXPORT;return;}
  if(cmd.equals("snow")||cmd.equals("سنو")||cmd.equals("lumo")||cmd.equals("لومو")){
   scene.snow=cmd.equals("snow")||cmd.equals("سنو");changed=true;return;
  }
  if(cmd.equals("full")||cmd.equals("wide")||cmd.equals("كامل")||cmd.equals("الجسم كامل")){scene.zoom=.50f;changed=true;return;}
  if(cmd.startsWith("zoom ")){
   float z=Float.parseFloat(cmd.substring(5).replace("%",""))/100f;
   Scene.check(z>=.30f&&z<=1.45f,"التقريب من 30 إلى 145");scene.zoom=z;changed=true;return;
  }
  if(cmd.equals("replace")){scene.cues.removeIf(c->c.move>=0);changed=true;return;}
  if(cmd.equals("auto")||cmd.equals("تلقائي")){scene.suggest();changed=true;return;}
  if(cmd.startsWith("seek ")){seek=millis(cmd.substring(5));return;}
  String[] bg={"space","sunset","green","magenta"};
  for(int i=0;i<4;i++)if(cmd.equals(bg[i])||cmd.equals("bg "+bg[i])){scene.theme=i;changed=true;return;}
  Matcher m=LINE.matcher(cmd);
  Scene.check(m.matches(),"صيغة غير مفهومة");
  int at=m.group(1)==null?cursor:millis(m.group(1));
  String word=m.group(2);
  int motion=Scene.move(word);
  if(motion==-1)for(int j=0;j<Scene.SHORT.length;j++)if(normalize(Scene.SHORT[j]).equals(word)||normalize(Scene.AR[j]).equals(word))motion=j;
  int mouth=word.startsWith("mouth ")?Scene.id(word.substring(6)):-1;
  Scene.check(motion>=0||mouth>=0,"أمر غير معروف • "+word.substring(0,Math.min(27,word.length())));
  int duration=m.group(3)==null?(motion<0?100:Scene.duration(motion)):millis(m.group(3));
  scene.add(new Scene.Cue(at,duration,motion,mouth,1));changed=true;
 }
 int start(Scene before,int cursor){
  if(seek>=0)return seek;
  int first=Integer.MAX_VALUE;
  for(Scene.Cue c:scene.cues)if(!before.cues.contains(c))first=Math.min(first,c.at);
  if(first<Integer.MAX_VALUE)return first;
  if(scene.track!=before.track)return 0;
  return cursor;
 }
 static String request(Scene s,int at){
  StringBuilder quiet=new StringBuilder();int start=-1,end=-1;
  for(int i=0;i<=s.voice.n;i++){
   if(i<s.voice.n&&!s.voice.silent(i,s.gate)){if(start<0)start=i*10;end=Math.min(s.voice.duration,(i+1)*10);}
   else if(start>=0&&(i==s.voice.n||i*10-end>=180)){
    if(end-start>=90)quiet.append(String.format(Locale.US," %.2f-%.2f",start*.001,end*.001));start=-1;
   }
  }
  return "Create one line of LUMO Studio commands for this audio. No explanations. Times in seconds from clip start. Duration "+s.voice.duration/1000.0+" s. Current actor "+s.actor()+". Approximate spoken spans"+quiet+". Start with Snow or Lumo. Use | between commands. Time then action then optional duration in seconds. Avoid overlaps of two arm gestures. Use only "+String.join(", ",Scene.MOVES)+". Optional full for head-to-toe, or zoom 30 to zoom 145. Optional background space, sunset, green or magenta. End with play. Leave automatic lips unchanged. Example syntax only (adapt to duration): "+EXAMPLE+(s.script.isEmpty()?"":"\nSpoken text for context: "+s.script)+"\nMy direction: ";
 }
}
