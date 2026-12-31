package ma.lumo.studio;
import java.util.*;
import java.nio.*;
import java.nio.file.*;
import org.json.*;
public final class Checks {
 static int n=0;
 static void check(boolean cond,String name){if(!cond)throw new AssertionError(name);n++;}
 static void reject(Scene s,String str){boolean failed=false;try{new Scene(s).commands(str,0);}catch(Exception e){failed=true;}check(failed,"reject "+str);}
 // LM-001. Exact playback-head sequences independent of Android scheduling.
 static void playback(){
  int end=Voice.SR*2,offset=Voice.SR*880/1000;
  for(int origin:new int[]{0,offset}){
   PlaybackClock clock=new PlaybackClock(offset,end,origin,0);
   check(clock.update(origin+4410,100)==PlaybackClock.Step.PLAYING&&clock.positionMs()==980,"seek");
   check(clock.update(origin+end-offset,1120)==PlaybackClock.Step.FINISHED&&clock.positionMs()==2000,"seek end");
  }
  PlaybackClock relative=new PlaybackClock(offset,end,offset,0);
  check(relative.update(4410,100)==PlaybackClock.Step.PLAYING&&relative.positionMs()==980,"reset after seek");
  check(relative.update(2205,120)==PlaybackClock.Step.PLAYING&&relative.positionMs()==980,"cursor never rewinds");
  for(int start:new int[]{0,end-4410}){
   int limit=start==0?Voice.SR/5:end;
   PlaybackClock shortTail=new PlaybackClock(start,limit,0,0);
   check(shortTail.update(0,250)==PlaybackClock.Step.PLAYING,"LM-001 no progress cannot mean completion");
   check(shortTail.update(0,1501)==PlaybackClock.Step.STALLED,"recover a silent stall");
   PlaybackClock retry=new PlaybackClock(start,limit,0,1502);
   check(retry.update(limit-start,1752)==PlaybackClock.Step.FINISHED,"fresh attempt completes");
  }
  PlaybackClock parked=new PlaybackClock(0,end,0,0);
  check(parked.update(end-4410,1900)==PlaybackClock.Step.PLAYING,"last 100 ms");
  check(parked.update(end-4410,2130)==PlaybackClock.Step.FINISHED,"drained counter parked");
  PlaybackClock reset=new PlaybackClock(0,end,0,0);
  reset.update(end-4410,1900);
  check(reset.update(0,2000)==PlaybackClock.Step.FINISHED,"drained counter reset");
  PlaybackClock loop=new PlaybackClock(offset,offset+Voice.SR,0,0);
  check(loop.update(Voice.SR+441,1010)==PlaybackClock.Step.FINISHED&&loop.positionMs()==1880,"loop end");
 }
 // LM-002. Neither the label nor the source filename is a recording key.
 static void projects()throws Exception{
  Voice first=new Voice(new short[Voice.SR*3]),second=new Voice(new short[Voice.SR]);
  Scene source=new Scene(first,"lesson.mp3");
  source.snow=true;source.theme=2;source.zoom=.5f;source.auto=false;
  source.commands("{\"text\":\"lesson\"}",0);
  source.add(new Scene.Cue(250,80,-1,6,1));
  source.add(new Scene.Cue(500,1400,1,-1,.7f));
  source.add(new Scene.Cue(980,200,2,-1,1));
  source.add(new Scene.Cue(2000,500,3,-1,1));
  Project p=new Project(9,4,"حلقة",source,2000,1,true);
  Project copy=p.duplicate();
  check(copy.id==0&&copy.recording==4&&copy.position==2000&&copy.ratio==1&&copy.exact,"copy cursor and frame");
  check(copy.scene.voice==first&&copy.scene.pack(true).toString().equals(source.pack(true).toString()),"copy all edits");
  copy.scene.cues.clear();copy.scene.track[0]=6;copy.scene.snow=false;
  check(source.cues.size()==4&&source.track[0]!=6&&source.snow,"copy isolated");
  Project clean=Project.imported(second,"lesson.mp3",null);
  check(clean.id==0&&clean.recording==0&&clean.scene.voice==second&&clean.scene.name.equals(source.name),"same filename");
  check(clean.scene.cues.isEmpty()&&!clean.scene.snow&&!clean.exact&&clean.position==0,"start fresh");
  Project next=Project.imported(second,"lesson.mp3",p);
  check(next.position==0&&next.exact&&next.ratio==1&&next.scene.snow&&!next.scene.auto&&next.scene.theme==2&&next.scene.zoom==.5f,"template framing");
  check(next.scene.cues.size()==1&&next.scene.cues.get(0).length==500&&next.scene.cues.get(0).move==1,"clip gestures only");
  check(next.scene.track==null&&next.scene.script.isEmpty()&&next.scene.gate==second.base,"new voice resets mouth and calibration");
  Project bounded=new Project(9,4,"  ",source,4000,99,false);
  check(bounded.position==3000&&bounded.ratio==0&&!bounded.title.isEmpty(),"restored bounds");
  check(new Project(9,4,"A\nB",source,-1,0,false).title.equals("A B"),"single line");
  check(Project.shorten("a😀b",2).equals("a😀"),"whole characters");
  System.out.println("LM-002 project copy, timing and recording isolation passed");
 }
 public static void main(String[] args)throws Exception{
  projects();
  playback();
  byte[] b=Files.readAllBytes(Paths.get("assets/burak.pcm"));short[] x=new short[b.length/2];
  ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(x);
  StudioChecks.run(x);
  ExportChecks.run();
  Voice v=new Voice(x);Scene s=new Scene(v,"Burak");s.demo(new String(Files.readAllBytes(Paths.get("assets/burak.txt")),"UTF-8"));
  StudioChecks.demoPlan(s);
  LipReview report=new LipReview(s);
  check(report.covered>0&&report.covered<v.duration/2,"timed lesson review stays selective");
  System.out.printf(Locale.US,"LM-003 timed lesson: %d marks, %d/%d ms unique windows (unlabelled)%n",
   report.marks.size(),report.covered,v.duration);
  Voice.Mouth m=new Voice.Mouth();
  int[] silence={0,374,1606,2080,2914,3568,6602,7183,7736,8049,10950,11555,13290,13577,15582,16287,18921,19459,20884,21167,22990,23312,25918,26533,27190,28269,28565,28864,30321,30699,31411,31644,32843,33137};
  int tested=0,open=0,closed=0,active=0,mbp=0,frames=0;
  for(int i=0;i<silence.length;i+=2){
   for(int t=silence[i]+35;t<silence[i+1]-35;t+=10){
    v.sample(t,s,m);tested++;if(m.gap>0)open++;
   }
  }
  System.out.printf(Locale.US,"%.2f dB auto gate. %d gaps. %d of %d probes open in pause interiors%n",v.base,silence.length/2,open,tested);
  for(int ms=0;ms<v.duration;ms+=10){
   v.sample(ms,s,m);frames++;
   if(m.silence){check(m.gap==0,"silent");closed++;}
   if(m.shape==6){check(m.gap==0,"bilabial");mbp++;}
   if(m.gap>0)active++;
   check(Float.isFinite(m.gap)&&m.gap>=0&&m.gap<=1,"range");
  }
  System.out.println(frames+" observations, "+closed+" silent, "+active+" open, "+mbp+" active MBP");
  check(active>1200&&mbp>20,"coverage");
  Scene a=new Scene(s);a.commands("{\"replace\":true,\"cues\":[{\"at\":0,\"mouth\":\"A\",\"duration\":33000}]}",0);
  for(int offset:new int[]{-300,0,300}){a.lead=offset;for(int t=0;t<33000;t+=10){v.sample(t,a,m);if(m.silence)check(m.gap==0,"silence priority");}}
  for(int id=0;id<Voice.SHAPES.length;id++){
   a=new Scene(s);a.commands("[{\"at\":350,\"mouth\":\""+Voice.SHAPES[id]+"\",\"duration\":1000}]",0);
   v.sample(450,a,m);check(!m.silence&&m.shape==id,"manual mouth "+id);
  }
  for(int id=0;id<Scene.MOVES.length;id++){
   a=new Scene(v,"test");a.commands(Scene.MOVES[id],0);
   a.commands(Scene.AR[id],1000);a.commands(Scene.TR[id],2000);
   float[] pose=new float[16];a.actions(Scene.duration(id)/5,pose);check(Math.abs(pose[id])>.1,"gesture "+id);
  }
  reject(s,"[]BAD");reject(s,"[{\"at\":0,\"action\":\"dance\"}]");reject(s,"[{\"at\":33136,\"action\":\"wave\"}]");
  reject(s,"[{\"at\":-1,\"action\":\"nod\"}]");reject(s,"[{\"at\":100,\"duration\":0,\"mouth\":\"A\"}]");
  reject(s,"[{\"at\":100,\"action\":\"wave\",\"mouth\":\"E\"}]");reject(s,"{\"character\":\"bad\",\"cues\":[]}");
  a=new Scene(v,"new");a.restore(new JSONObject(s.pack(true).toString()));
  check(Arrays.equals(a.track,s.track)&&a.cues.size()==s.cues.size()&&a.method.equals(s.method),"project restore");
  a.commands("{\"original_characters\":[{\"text\":\"m\",\"start_time\":0.35,\"end_time\":0.55}]}",0);
  v.sample(450,a,m);check(m.shape==6&&m.gap==0,"timed");
  a.commands("{\"original_words\":[{\"text\":\"Bunu\",\"start_time\":0.35,\"end_time\":0.75}]}",0);check(a.track[56]==9,"words");
  a.commands("{\"text\":\"Bunu Türkçe anlatabilir misin?\"}",0);check(a.track!=null,"script");
  check(Voice.phon("ب")==6&&Voice.phon("ü")==5&&Voice.phon("ف")==7,"mapping");
  Voice z=new Voice(new short[44100]);Scene silenceScene=new Scene(z,"blank");z.sample(500,silenceScene,m);check(m.silence&&m.gap==0,"zero signal");
  Scene suggestion=new Scene(v,"gestures");int count=suggestion.suggest();
  check(count>2&&count<24,"suggestions");check(suggestion.suggest()==0,"suggestion overlap");
  new Acoustic(Files.newInputStream(Paths.get("assets/voice.bin"))).analyze(v);
  Scene auto=new Scene(v,"acoustic");int quiet=0,lip=0;
  StudioChecks.reviewPauses(auto,silence);
  for(int i=0;i<silence.length;i+=2)for(int t=silence[i]+35;t<silence[i+1]-35;t+=10){
   v.sample(t,auto,m);check(m.gap==0,"without text");quiet++;
  }
  for(int t=0;t<v.duration;t+=10){v.sample(t,auto,m);if(m.gap>0)lip++;}
  check(lip>1000,"automatic activity");System.out.println("Automatic "+quiet+" quiet samples, "+lip+" mouth-open windows, "+count+" suggested poses");
  // v2
  Director linked=new Director(s,0,"lumo://scene?cmd=Snow%20%7C%20full%20%7C%200%20wave%20%7C%20play");
  check(linked.scene.snow&&linked.scene.zoom==.50f&&linked.transport==Director.PLAY,"link import");
  Director replace=new Director(s,0,"Snow | replace | 0 wave | 2 nod | play");
  check(replace.scene.cues.size()==2&&replace.scene.trim(1000).cues.get(0).length==1000&&replace.scene.trim(1000).cues.size()==1,"trim and replace");
  Director movie=new Director(s,942,"Snow | full | green | 0 wave | 0.4 smile | 2 nod | 3.3 explain | 5.2 wink | play");
  check(!s.snow&&movie.scene.snow&&movie.scene.zoom==.5f&&movie.scene.theme==2&&movie.transport==Director.PLAY,"direct text");
  check(movie.start(s,942)==0&&movie.scene.cues.size()==s.cues.size()+5,"relative cursor");
  Scene picked=movie.scene;
  for(int i=0;i<40;i++){
   Scene alt=new Director(picked,1140,picked.snow?"LUMO":"Snow").scene;
   check(alt.snow!=picked.snow&&alt.track==s.track&&alt.voice==s.voice&&alt.theme==2&&alt.zoom==.5f&&alt.cues.equals(picked.cues),"actor change");
   picked=alt;
  }
  Scene project=new Scene(v,"test");project.restore(new JSONObject(picked.pack(true).toString()));
  check(project.snow&&project.zoom==.5f&&project.theme==2&&Arrays.equals(project.track,s.track)&&project.cues.size()==picked.cues.size(),"saved session");
  Scene plan=new Director(s,0,picked.pack(false).toString()).scene;
  check(plan.snow&&plan.theme==2&&plan.zoom==.5f&&plan.cues.size()==picked.cues.size(),"shared plan");
  Director arabic=new Director(s,0,"سنو | كامل | ٠٫٢ لوّح | ابتسم | وقف");
  check(arabic.scene.snow&&arabic.scene.cues.get(s.cues.size()).at==200&&arabic.transport==Director.PAUSE,"Arabic commands");
  check(new Director(s,300,"zoom 30% | seek 1.6 | export").seek==1600,"units");
  check(new Director(s,300,"zoom 145 | 800ms wink 250ms").scene.zoom==1.45f,"close-up");
  for(String bg:new String[]{"space","sunset","green","magenta"}){
   int i=Arrays.asList("space","sunset","green","magenta").indexOf(bg);
   check(new Director(s,241,"bg "+bg).scene.theme==i,"background "+i);
  }
  for(String input:new String[]{"zoom 0","zoom 170","0 wave|fake","0 nod | 10000 wave","seek 88","{\"zoom\":0.21}","{\"background\":4}","-3 wave","", "9999 mouth A"}){
   boolean caught=false;try{new Director(s,321,input);}catch(Exception e){caught=true;}
   check(caught,"bad input "+input);
  }
  check(new Director(s,101,"{\"play\":false,\"seek\":1111}").seek==1111,"seek only");
  for(boolean snow:new boolean[]{true,false}){
   for(float ratio:new float[]{9f/16f,1,16f/9f,.44f,2f}){
    float half=Camera.half(snow,ratio,.5f),center=Camera.center(snow,ratio,.5f);
    check(half*ratio>=(snow?.63f:2.14f)&&center+half>(snow?1.92:1.68)&&center-half<(snow?-.05:-5.78),"head to toe");
    float prev=100;
    for(int z1=30;z1<=145;z1++){
     float h=Camera.half(snow,ratio,z1/100f);
     check(h>0&&h<prev,"continuous widening "+ratio);prev=h;
    }
   }
  }
  for(String script:new String[]{"مَرْحباً بك يا صديقي","bonjour, ça va?","Güzel bir gün","Hola cómo estás","I would like a coffee"}){
   int[] aligned=v.align(script,v.base);int found=0;
   for(int t=0;t<v.n;t++)if(aligned[t]>=1){found++;check(!v.silent(t,v.base)&&aligned[t]<Voice.SHAPES.length,"alignment");}
   check(found>1500,"text coverage");
  }
  for(int i=0;i<silence.length;i+=2)for(int t=silence[i]+35;t<silence[i+1]-35;t+=10){
   v.sample(t,project,m);check(m.silence&&m.gap==0,"snow silence");
  }
  System.out.println("Actor swap, persistence, plan exchange, multilingual text, silence and framing passed");

  check(open==0,"independent pause windows");System.out.println("Passed "+n+" checks");
 }
}
