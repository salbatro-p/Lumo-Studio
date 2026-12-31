package ma.lumo.studio;

import java.util.*;

/** LM-007. Explicit field list. Never serialize the project, audio, file path or name. */
final class Capabilities {
 static final String[] CODES={"und","ar","fr","tr","en","es"};
 static final String[] LABELS={"غير محدّدة","العربية","Français","Türkçe","English","Español"};
 static int index(String code){return Math.max(0,Arrays.asList(CODES).indexOf(code));}
 static String seconds(int ms){return String.format(Locale.US,"%.3f",ms*.001);}
 static String card(Scene scene,int cursor,boolean includeText){
  StringBuilder out=new StringBuilder("LUMO Studio · local capability card v1\n");
  out.append("Actors: LUMO, Snow. Current: ").append(scene.actor());
  out.append(". Language: ").append(scene.language.equals("und")?"unspecified":scene.language);
  out.append(". Duration: ").append(seconds(scene.voice.duration)).append(" s. Cursor: ").append(seconds(cursor)).append(" s.\n");
  out.append("Gestures: ").append(String.join(", ",Scene.MOVES)).append(".\n");
  out.append("Locked mouth intervals (seconds, start inclusive, end exclusive):");
  if(scene.lockCount()==0)out.append(" none");
  else{
   ArrayList<Scene.Cue> sorted=new ArrayList<>(scene.cues);
   Collections.sort(sorted,(a,b)->Integer.compare(a.at,b.at));
   for(Scene.Cue cue:sorted)if(cue.locked)out.append(" ").append(seconds(cue.at)).append("–")
    .append(seconds(cue.at+cue.length)).append(" ").append(Voice.SHAPES[cue.shape]).append(";");
  }
  out.append("\nRespond with one plain line. Separate commands with |. Use the actor, optionally full or zoom 30–145, then START ACTION DURATION in seconds. ")
     .append("Stay within the clip. Leave mouth corrections unchanged. End with play or pause. ")
     .append("Example: ").append(scene.actor()).append(" | full | 0 nod ")
     .append(seconds(Math.min(800,scene.voice.duration))).append(" | play");
  if(includeText&&!scene.script.isEmpty())out.append("\nTranscript for context only:\n").append(scene.script);
  return out.toString();
 }
 // Adjacent transpositions count as one edit. Bound work even for untrusted long input.
 private static int distance(String a,String b){
  int[][] d=new int[a.length()+1][b.length()+1];
  for(int i=0;i<=a.length();i++)d[i][0]=i;
  for(int j=0;j<=b.length();j++)d[0][j]=j;
  for(int i=1;i<=a.length();i++)for(int j=1;j<=b.length();j++){
   int cost=a.charAt(i-1)==b.charAt(j-1)?0:1;
   int best=Math.min(d[i-1][j-1]+cost,Math.min(d[i-1][j],d[i][j-1])+1);
   if(i>1&&j>1&&a.charAt(i-1)==b.charAt(j-2)&&a.charAt(i-2)==b.charAt(j-1))best=Math.min(best,d[i-2][j-2]+1);
   d[i][j]=best;
  }
  return d[a.length()][b.length()];
 }
 static String unknown(String raw){
  if(raw.length()>48)return "أمر طويل وغير معروف. راجع بطاقة القدرات";
  String word=Director.normalize(raw);
  boolean mouth=word.startsWith("mouth ");
  String value=mouth?word.substring(6):word;
  String suggestion=null;
  int best=100;
  String[][] groups=mouth?new String[][]{Voice.SHAPES}:new String[][]{
   Scene.MOVES,Scene.AR,Scene.SHORT,Scene.TR,
   {"play","pause","export","full","replace","auto","LUMO","Snow","space","sunset","green","magenta","تشغيل","توقف","تصدير","كامل"}
  };
  for(String[] choices:groups)for(String choice:choices){
   int score=distance(value,Director.normalize(choice));
   if(score<best){best=score;suggestion=choice;}
  }
  String label="أمر غير معروف «"+word+"»";
  if(best<=Math.max(1,value.length()/3))return label+"، واش قصدك "+(mouth?"mouth ":"")+suggestion+"؟";
  return label+". راجع أسماء الحركات فبطاقة القدرات";
 }
}
