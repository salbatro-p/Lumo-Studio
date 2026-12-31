package ma.lumo.studio;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.json.*;
import static ma.lumo.studio.Checks.check;

/** LM-003/004/007. All timings in milliseconds. No transcripts or recordings leave these tests. */
final class StudioChecks {
 static void run(short[] lesson)throws Exception{
  cachedVoice(lesson);
  review();
  locks(Arrays.copyOf(lesson,Voice.SR*2));
  capabilities();
 }
 // The owner can import this exact command from the assistant panel on the bundled lesson.
 static void demoPlan(Scene original)throws Exception{
  String before=original.pack(true).toString();
  String input=Files.readString(Paths.get("test/LM-003-demo.txt"));
  Director plan=new Director(original,5500,input);
  Scene demo=plan.scene;
  check(demo.snow&&demo.zoom==1.45f&&plan.transport==Director.PAUSE&&plan.seek==0,"demo preview and transport");
  check(demo.cues.size()==original.cues.size()+4&&demo.cues.containsAll(original.cues),"demo only adds four cues");
  LipReview report=new LipReview(demo);
  LipReview.Mark first=report.marks.get(0),second=report.marks.get(1);
  check(first.at==810&&first.reasons==LipReview.FAST,"demo flicker focus");
  check(second.at==1820&&second.reasons==LipReview.QUIET,"demo silence focus");
  Voice.Mouth mouth=new Voice.Mouth();
  demo.voice.sample(first.at,demo,mouth);
  check(mouth.shape==Scene.id("O")&&!mouth.silence,"demo short vowel");
  demo.voice.sample(second.at,demo,mouth);
  check(mouth.silence&&mouth.gap==0,"demo silence wins");
  check(before.equals(original.pack(true).toString()),"demo preview preserves original");
  System.out.println("LM-003 demo command: rapid change at "+first.at+" ms, blocked opening at "+second.at+" ms");
 }
 static void cachedVoice(short[] lesson){
  for(int length:new int[]{Voice.SR/5,Voice.SR+17,lesson.length,Voice.SR*90}){
   short[] pcm=Arrays.copyOf(lesson,length);Voice original=new Voice(pcm);
   byte[] cached=new byte[original.n];
   for(int i=0;i<cached.length;i++)original.guess[i]=cached[i]=(byte)(i%Voice.SHAPES.length);
   Voice loaded=new Voice(pcm,cached);
   check(loaded.base==original.base&&Arrays.equals(loaded.db,original.db)&&Arrays.equals(loaded.env,original.env)
     &&Arrays.equals(loaded.peak,original.peak)&&Arrays.equals(loaded.guess,original.guess),"cache and waveform equivalence");
   byte[] negative=cached.clone(),high=cached.clone();
   negative[0]=-1;high[high.length-1]=(byte)Voice.SHAPES.length;
   for(byte[] broken:new byte[][]{Arrays.copyOf(cached,cached.length-1),negative,high}){
    boolean failed=false;
    try{new Voice(pcm,broken);}catch(IllegalArgumentException e){failed=true;}
    check(failed,"invalid prediction cache");
   }
  }
  System.out.println("LM-002 restored predictions, waveform, silence threshold and envelope match through 90 seconds");
 }
 static Scene sample(int seconds){
  short[] pcm=new short[Voice.SR*seconds];
  for(int i=0;i<pcm.length;i++)pcm[i]=(short)(9000*Math.sin(i*.12));
  Voice v=new Voice(pcm);Arrays.fill(v.guess,1);
  return new Scene(v,"private-file.mp3");
 }
 static void review(){
  Scene clean=sample(12);
  check(new LipReview(clean).marks.isEmpty(),"no alarm on a stable prediction");
  Voice v=clean.voice;
  // Define independent events before scanning: one flicker, one blocked open vowel,
  // one sustained text/acoustic disagreement. Add brief edge cases as controls.
  Arrays.fill(v.guess,100,103,4);
  Arrays.fill(v.db,350,425,-95);
  clean.add(new Scene.Cue(3800,120,-1,4,1,true));
  clean.track=Voice.empty(v.n);
  Arrays.fill(clean.track,800,818,6);
  Arrays.fill(clean.track,900,906,4);
  // Six hops are above the flicker threshold and below the sustained conflict threshold.
  clean.add(new Scene.Cue(4000,100,-1,6,1));
  int[] previous=v.guess.clone(),track=clean.track.clone();
  LipReview report=new LipReview(clean);
  int[] centers={1010,3860,8080};
  int[] reasons={LipReview.FAST,LipReview.QUIET,LipReview.CONFLICT};
  check(report.marks.size()==centers.length,"three isolated marks, no extra alarms");
  for(int i=0;i<centers.length;i++){
   LipReview.Mark mark=report.marks.get(i);
   check((mark.reasons&reasons[i])!=0&&Math.abs(mark.at-centers[i])<=50,"specific review reason and focus");
   check(mark.from<=centers[i]&&mark.to>centers[i]&&mark.to-mark.from==1600,"bounded review clip");
  }
  check(report.covered==4800,"unique review duration");
  Scene fastText=sample(1);fastText.track=Voice.empty(fastText.voice.n);Arrays.fill(fastText.track,30,33,4);
  check(new LipReview(fastText).marks.get(0).reasons==LipReview.FAST,"three-hop text flicker is a rapid change");
  Scene adjacent=sample(1);adjacent.track=Voice.empty(adjacent.voice.n);
  Arrays.fill(adjacent.track,10,20,4);Arrays.fill(adjacent.track,20,30,6);
  check(new LipReview(adjacent).marks.isEmpty(),"different short phonemes do not form one sustained mismatch");
  Arrays.fill(adjacent.track,10,25,6);
  check(new LipReview(adjacent).marks.get(0).reasons==LipReview.CONFLICT,"persistent family mismatch");
  check(Arrays.equals(track,clean.track)&&Arrays.equals(previous,v.guess),"read-only review");
  check(LipReview.start(200,0)==0&&LipReview.start(3000,2999)==1400,"short clip / end");
  Scene silent=new Scene(new Voice(new short[Voice.SR*2]),"silence");
  check(new LipReview(silent).marks.isEmpty(),"silence alone is safe");
  silent.reanalyze(silent.voice.guess,false);
  check(new LipReview(silent).marks.isEmpty(),"acoustic predictions are not text requests to open in silence");
  silent.add(new Scene.Cue(400,100,-1,3,1,true));
  silent.add(new Scene.Cue(870,140,-1,4,1));
  check(new LipReview(silent).marks.size()==1,"nearby events grouped");
  silent.add(new Scene.Cue(1510,100,-1,4,1));
  LipReview overlap=new LipReview(silent);
  check(overlap.covered==2000&&overlap.marks.size()==2,"overlap counted once");
  System.out.println("LM-003 synthetic fixture: 3/3 target windows, 0 extras, "+report.covered+"/"+report.duration+" ms coverage (no human timing)");
 }
 // One controlled fault at a time in each existing annotated pause of the private lesson.
 static void reviewPauses(Scene automatic,int[] pauses){
  LipReview baseline=new LipReview(automatic);
  for(LipReview.Mark mark:baseline.marks)
   check((mark.reasons&LipReview.QUIET)==0,"no request to open on the unedited acoustic path");
  int found=0,covered=0;
  for(int i=0;i<pauses.length;i+=2){
   int at=(pauses[i]+pauses[i+1])/2;
   Scene test=new Scene(automatic);
   test.add(new Scene.Cue(at-40,80,-1,1,1,true));
   LipReview result=new LipReview(test);
   covered+=result.covered;
   for(LipReview.Mark mark:result.marks){
    if((mark.reasons&LipReview.QUIET)!=0&&mark.from<=at&&at<mark.to){found++;break;}
   }
   Voice.Mouth mouth=new Voice.Mouth();
   test.voice.sample(at,test,mouth);
   check(mouth.silence&&mouth.gap==0,"detected opening remains suppressed");
  }
  int total=pauses.length/2;
  System.out.printf(Locale.US,"LM-003 injected openings on acoustic lesson: %d/%d centred in review windows, %d/%d ms combined coverage%n",
   found,total,covered,total*automatic.voice.duration);
  check(found==total&&covered<total*automatic.voice.duration/2,"annotated pauses covered without full playback");
 }
 static void locks(short[] pcm)throws Exception{
  Voice v=new Voice(pcm);
  Scene s=new Scene(v,"lesson");s.script="private draft";
  s.track=Voice.empty(v.n);Arrays.fill(s.track,1);
  s.add(new Scene.Cue(445,162,-1,6,1,true));
  s.add(new Scene.Cue(833,151,-1,4,1,true));
  s.add(new Scene.Cue(50,100,-1,1,1,true)); // A quiet gap.
  s.add(new Scene.Cue(1450,90,-1,7,1));
  s.add(new Scene.Cue(1000,300,1,-1,.86f));
  Voice.Mouth mouth=new Voice.Mouth();
  int[] locked=new int[2000];
  for(int i=0;i<locked.length;i++){
   v.sample(i,s,mouth);locked[i]=mouth.shape;
   if(i>=50&&i<150)check(mouth.silence&&mouth.gap==0,"silence wins even over lock");
  }
  for(int pass=0;pass<3;pass++){
   Voice fresh=new Voice(pcm);
   new Acoustic(Files.newInputStream(Paths.get("assets/voice.bin"))).analyze(fresh);
   Scene next=new Scene(s);next.reanalyze(fresh.guess,true);
   check(next.lockCount()==3&&next.cues.size()==4,"preserve locks and gestures");
   check(next.script.equals("private draft"),"retain original transcript for later editing");
   for(int i=0;i<locked.length;i++)if(s.manualAt(i)!=null&&s.manualAt(i).locked){
    v.sample(i,next,mouth);check(locked[i]==mouth.shape,"locked shape pass "+pass);
   }
   check(next.track[51]==1&&next.track[150]==fresh.guess[150],"underlying track preserved in locks");
   s=next;
  }
  Scene restored=new Scene(v,"reload");restored.restore(new JSONObject(s.pack(true).toString()));
  check(restored.lockCount()==3&&restored.manualAt(445).shape==6&&restored.manualAt(607)==null,"save and half-open lock bounds");
  Scene trimmed=restored.trim(510);
  check(trimmed.manualAt(500).locked&&trimmed.manualAt(500).length==65,"lock trim");
  Scene replaced=new Director(s,0,"{\"replace\":true,\"cues\":[]}").scene;
  check(replaced.cues.size()==3&&replaced.lockCount()==3,"JSON replace protects locks");
  check(new Director(s,0,s.pack(false).toString()).scene.lockCount()==3,"own plan roundtrip");
  for(String raw:new String[]{"0.42 mouth A 0.1","[{\"at\":500,\"mouth\":\"O\"}]"}){
   boolean failed=false;try{new Director(s,0,raw);}catch(IllegalArgumentException e){failed=e.getMessage().contains("مقفول");}
   check(failed&&s.lockCount()==3,"locked overlap rejected");
  }
  Scene copy=new Project(1,1,"source",s,0,0,false).duplicate().scene;
  copy.toggleLock(copy.manualAt(500));check(s.lockCount()==3&&copy.lockCount()==2,"unlock independent clone");
  check(Project.imported(v,"new",new Project(1,1,"source",s,0,0,false)).scene.lockCount()==0,"new voice requires review");
  Scene legacy=sample(1);legacy.add(new Scene.Cue(125,200,-1,1,1));
  JSONObject old=legacy.pack(true);old.remove("language");
  Scene oldCopy=new Scene(legacy.voice,"old");oldCopy.restore(old);
  check(oldCopy.lockCount()==0&&oldCopy.language.equals("und"),"2.0 default fields");
  Scene attempted=new Director(oldCopy,0,"[{\"at\":600,\"mouth\":\"U\",\"locked\":true}]").scene;
  check(attempted.lockCount()==0,"external locks cannot be injected");
  System.out.println("LM-004 three real acoustic passes, protected overrides, legacy restore and silence priority OK");
 }
 static void capabilities()throws Exception{
  Scene s=sample(2);s.language="ar";s.script="LOCAL_ONLY_TEST";s.snow=true;
  s.add(new Scene.Cue(900,105,-1,6,1,true));
  for(String message:new String[]{Capabilities.card(s,41,false),Director.request(s,41)}){
   check(!message.contains(s.script)&&!message.contains(s.name)&&!message.contains("pcm"),"privacy default");
   check(message.contains("0.900–1.005 MBP")&&message.contains("Language: ar")&&message.contains("Duration: 2.000"),"context");
   for(String action:Scene.MOVES)check(message.contains(action),"allowed gesture");
  }
  String shared=Capabilities.card(s,41,true);
  check(shared.contains(s.script)&&!shared.contains(s.name),"consent only for script");
  String line=shared.split("Example: ")[1].split("\n")[0];
  check(new Director(s,0,line).transport==Director.PLAY,"short card command valid");
  for(String cmd:new String[]{"wvae","[{\"at\":20,\"action\":\"wve\"}]","mouth MPB"}){
   boolean caught=false;
   try{new Director(s,0,cmd);}catch(IllegalArgumentException e){caught=e.getMessage().contains(cmd.startsWith("mouth")?"MBP":"wave");}
   check(caught&&s.cues.size()==1,"reject and suggest without applying");
  }
  System.out.println("LM-007 opt-in transcript, language, locked spans and typo suggestions OK");
 }
}
