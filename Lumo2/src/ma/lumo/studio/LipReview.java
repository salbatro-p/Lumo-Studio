package ma.lumo.studio;

import java.util.*;
import static java.lang.Math.*;

/** LM-003. Inspect 10 ms hops without mutating the prediction or overriding silence. */
final class LipReview {
 static final int FAST=1,QUIET=2,CONFLICT=4;
 static final int WINDOW=1600;
 static int start(int duration,int focus){return max(0,min(duration-WINDOW,focus-700));}
 static final class Mark {
  final int at,from,to;
  int reasons;
  Mark(int at,int reason,int duration){
   this.at=at;reasons=reason;from=start(duration,at);to=min(duration,from+WINDOW);
  }
  String label(){
   ArrayList<String> labels=new ArrayList<>();
   if((reasons&QUIET)!=0)labels.add("فتح وسط الصمت");
   if((reasons&FAST)!=0)labels.add("تبدّل سريع");
   if((reasons&CONFLICT)!=0)labels.add("اختلاف الصوت والنص");
   return String.join(" · ",labels);
  }
 }
 final ArrayList<Mark> marks=new ArrayList<>();
 final int duration;
 int covered;
 // Group nearby observations into one listenable excerpt and count overlap only once.
 LipReview(Scene s){
  Voice v=s.voice;duration=v.duration;
  int n=(duration+9)/10;
  int[] shapes=new int[n],flags=new int[n],blocked=new int[n],disagreement=new int[n];
  boolean[] quiet=new boolean[n];
  boolean textBased=s.track!=null&&!Scene.ACOUSTIC.equals(s.method);
  for(int i=0;i<n;i++){
   int ms=i*10,look=ms+s.lead;
   quiet[i]=v.silent(i,s.gate);
   Scene.Cue override=s.manualAt(ms);
   int k=v.index(look);
   boolean inside=look>=0&&look<duration;
   int text=inside&&textBased?s.track[k]:-1;
   int wanted=override!=null?override.shape:text;
   if(quiet[i]){
    // The renderer closes the mouth. Flag only intentional openings that were suppressed.
    if(wanted>0&&wanted!=6)blocked[i]=1;
    continue;
   }
   if(override!=null){shapes[i]=override.shape;continue;}
   if(!inside||v.silent(k,s.gate))continue;
   shapes[i]=v.shape(k,s);
   // Different adjacent phonemes cannot be added up into one persistent mismatch.
   if(text>0&&family(text)!=family(v.guess[k]))disagreement[i]=family(text);
  }
  for(int i=0;i<n;){
   if(!quiet[i]){i++;continue;}
   int end=i+1;while(end<n&&quiet[end])end++;
   if(end-i>=18)flagRuns(blocked,i+3,end-3,2,QUIET,flags);
   i=end;
  }
  flagRuns(disagreement,0,n,15,CONFLICT,flags);
  // An isolated 10–30 ms flicker between stable matching poses, or a rapid burst.
  // Ordinary phoneme boundaries and transitions beside silence are not flicker.
  int changes=0,lastChange=-100;
  for(int i=1;i<n;i++){
   if(shapes[i]==0||shapes[i-1]==0){changes=0;lastChange=-100;continue;}
   if(shapes[i]==shapes[i-1])continue;
   int gap=i-lastChange;
   changes=gap<=2?changes+1:1;
   if(changes>=4||gap<=3&&lastChange>=4&&i+3<n&&
    stable(shapes,lastChange-4,shapes[i])&&stable(shapes,i,shapes[i]))flags[i-1]|=FAST;
   lastChange=i;
  }
  int previousEnd=0;
  for(int i=0;i<n;i++)if(flags[i]!=0){
   int at=min(duration-30,i*10);
   Mark last=marks.isEmpty()?null:marks.get(marks.size()-1);
   if(last!=null&&at-last.at<=500){last.reasons|=flags[i];continue;}
   Mark current=new Mark(at,flags[i],duration);
   marks.add(current);covered+=current.to-max(previousEnd,current.from);previousEnd=current.to;
  }
 }
 private static boolean stable(int[] values,int offset,int shape){
  for(int i=offset;i<offset+4;i++)if(values[i]!=shape)return false;
  return true;
 }
 private static int family(int shape){return shape<=3?1:shape<=5?2:shape<=7?shape:8;}
 private static void flagRuns(int[] data,int from,int to,int minimum,int reason,int[] flags){
  for(int i=from;i<to;){
   if(data[i]==0){i++;continue;}
   int end=i+1;while(end<to&&data[end]==data[i])end++;
   if(end-i>=minimum){
    for(int pos=i;pos<end;pos+=110)flags[(pos+min(pos+110,end)-1)/2]|=reason;
   }
   i=end;
  }
 }
}
