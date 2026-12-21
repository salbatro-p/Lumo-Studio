package ma.lumo.studio;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.util.Arrays;
import java.util.function.BooleanSupplier;

/** LM-001. Runs only inside the isolated replay package, never in the editor APK. */
public final class ReplayTest extends Instrumentation {
 private Main editor;
 private final StringBuilder log=new StringBuilder();

 @Override public void onCreate(Bundle options){super.onCreate(options);start();}
 @Override public void onStart(){
  Bundle result=new Bundle();
  int code=Activity.RESULT_CANCELED;
  try{
   require("ma.lumo.studio.replay".equals(getTargetContext().getPackageName()),"test package");
   Intent launch=new Intent(getTargetContext(),Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
   editor=(Main)startActivitySync(launch);
   await("initial load",()->editor.ready()&&!editor.away);
   openLesson();
   interrupt();
   controls();
   replay();
   // Wait for the serialized project writes before reading the saved clip back.
   editor.work.submit(()->{}).get(30,java.util.concurrent.TimeUnit.SECONDS);
   String saved=editor.getSharedPreferences("lumo",0).getString("active",null);
   Scene restored=Sound.load(editor,new org.json.JSONObject(saved));
   require(restored.voice.duration==2000&&!restored.snow&&restored.cues.size()==1&&
           restored.cues.get(0).shape==6&&restored.cues.get(0).at==500,"saved correction");
   log.append("saved clip and manual cue restored\n");
   code=Activity.RESULT_OK;
   log.append("LM-001 PASS\n");
  }catch(Throwable e){
   log.append("LM-001 FAIL ").append(e).append('\n');
  }finally{
   result.putString(REPORT_KEY_STREAMRESULT,"\n"+log);
   finish(code,result);
  }
 }
 static void require(boolean ok,String why){if(!ok)throw new AssertionError(why);}
 // Propagate failed assertions to the instrumentation thread without crashing the activity.
 void ui(Runnable task){
  Throwable[] error={null};
  runOnMainSync(()->{try{task.run();}catch(Throwable e){error[0]=e;}});
  if(error[0]!=null)throw new AssertionError(error[0]);
 }
 void await(String label,BooleanSupplier condition){
  long deadline=SystemClock.elapsedRealtime()+20000;
  boolean[] done={false};
  while(SystemClock.elapsedRealtime()<deadline){
   ui(()->done[0]=condition.getAsBoolean());
   if(done[0])return;
   SystemClock.sleep(40);
  }
  throw new AssertionError("timeout: "+label);
 }
 static View find(View view,String label){
  if(label.contentEquals(String.valueOf(view.getContentDescription()))||
     (view instanceof TextView&&label.contentEquals(((TextView)view).getText())))return view;
  if(view instanceof ViewGroup){
   ViewGroup group=(ViewGroup)view;
   for(int i=0;i<group.getChildCount();i++){
    View hit=find(group.getChildAt(i),label);
    if(hit!=null)return hit;
   }
  }
  return null;
 }
 void click(String label){
  View button=find(editor.activeSheet==null?editor.editor:editor.activeSheet.shade,label);
  while(button!=null&&!button.isClickable())button=(View)button.getParent();
  require(button!=null&&button.isEnabled()&&button.performClick(),label);
 }
 void openLesson(){
  ui(()->{
   click("استبدال الصوت");
   click("درس Burak بتوقيت الحروف");
   require(editor.busy&&editor.play.getContentDescription().toString().contains("تحليل"),"loading hint");
   editor.play.performClick();
   require(!editor.playing&&!editor.resetting,"busy tap has no side effects");
  });
  await("Burak",()->editor.ready()&&editor.key.equals("demo")&&editor.ms==0);
  ui(()->{
   require(editor.back.getContentDescription().toString().contains("ما كاين")&&
           editor.forward.getContentDescription().toString().contains("ما كاين"),"empty history hints");
   Scene original=editor.scene;
   editor.back.performClick();
   editor.forward.performClick();
   require(editor.scene==original,"empty history keeps scene");
  });
  log.append("Burak opened via audio menu, busy and empty history hints OK\n");
 }
 void interrupt(){
  AudioManager manager=editor.getSystemService(AudioManager.class);
  AudioFocusRequest other=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
    .setOnAudioFocusChangeListener(change->{}).build();
  ui(()->editor.play.performClick());
  await("lesson playback",()->editor.playing&&editor.ms>0);
  int[] paused={-1};
  try{
   require(manager.requestAudioFocus(other)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED,"second focus request");
   SystemClock.sleep(600);
   ui(()->{
    log.append("focus interruption playing=").append(editor.playing).append(" ms=").append(editor.ms).append('\n');
    require(!editor.playing&&!editor.resetting&&editor.ms<editor.scene.voice.duration,"pause on focus loss");
    require(editor.audioFocus==null&&editor.sound.getPlayState()==AudioTrack.PLAYSTATE_PAUSED,"track paused");
    paused[0]=editor.ms;
   });
  }finally{manager.abandonAudioFocusRequest(other);}
  SystemClock.sleep(300);
  ui(()->{
   require(!editor.playing&&!editor.resetting&&editor.ms==paused[0],"wait for explicit resume");
   editor.play.performClick();
  });
  await("manual resume",()->editor.playing&&editor.ms>paused[0]);
  ui(()->editor.play.performClick());
  log.append("manual resume OK\n");
 }
 void controls(){
  ui(()->{
   Voice original=editor.scene.voice;
   int cues=editor.scene.cues.size();
   for(String actor:new String[]{"Snow","LUMO"}){
    editor.actorTag.performClick();
    if(editor.scene.actor().equals(actor))editor.onBackPressed();
    else click(actor+" • اختيار");
    require(editor.scene.actor().equals(actor)&&editor.activeSheet==null,"pick "+actor);
   }
   for(int i:new int[]{1,2,3,0}){
    editor.themeTag.performClick();
    click(Main.themes[i]+(i>=2?"   •   كروما":""));
    require(editor.scene.theme==i&&editor.activeSheet==null,"theme "+i);
   }
   editor.back.performClick();
   require(editor.scene.theme==3,"undo");
   editor.forward.performClick();
   require(editor.scene.theme==0,"redo");
   click("ضبط الكاميرا");
   click("الجسم كامل");
   require(editor.scene.zoom==.5f,"full body");
   editor.expand.performClick();
   require(editor.expanded&&editor.tabs.getVisibility()==View.GONE,"expand");
   editor.actorTag.performClick();
   editor.onBackPressed();
   require(editor.activeSheet==null&&editor.expanded,"Back dismisses sheet first");
   editor.onBackPressed();
   require(!editor.expanded&&!editor.isFinishing()&&editor.tabs.getVisibility()==View.VISIBLE,"Back should collapse preview");
   require(editor.scene.voice==original&&editor.scene.cues.size()==cues,"preserve timeline");
  });
  log.append("actors, 4 themes, undo/redo, full body and Back OK\n");
 }
 void replay(){
  // Use an in-memory two-second excerpt. Keep a manual cue across all edits.
  ui(()->{
   editor.stop();
   editor.releaseTrack();
   Voice voice=new Voice(Arrays.copyOf(editor.scene.voice.pcm,Voice.SR*2));
   Scene excerpt=new Scene(voice,"QA");
   excerpt.add(new Scene.Cue(500,150,-1,6,1));
   editor.scene=excerpt;
   editor.key="clip1";
   editor.save(true);
   editor.past.clear();
   editor.future.clear();
   editor.show(0);
   editor.refresh();
  });
  for(String test:new String[]{"play","replay","pause","seek","tail","cancel","switch","back","rewind","end"}){
   for(boolean snow:new boolean[]{true,false})cycle(test,snow);
  }
 }
 void cycle(String test,boolean snow){
  int start=test.equals("seek")?880:test.equals("tail")?1800:0;
  long[] pressed={0};
  int[] first={-1};
  ui(()->{
   if(editor.scene.snow!=snow)editor.actorTag.performLongClick();
   if(start>0)editor.jump(start);
   if(test.equals("end"))find(editor.editor,"تقدم 33 ms").performLongClick();
   if(test.equals("rewind"))find(editor.editor,"رجوع 33 ms").performLongClick();
   if(test.equals("cancel")){
    editor.play.performClick();
    require(editor.resetting,"requested new track");
    editor.play.performClick();
    require(!editor.resetting&&!editor.playing&&editor.audioFocus==null,"cancel pending track");
   }
   pressed[0]=SystemClock.elapsedRealtime();
   editor.play.performClick();
   require(editor.ms==start,"start "+test);
  });
  await(test+" progress",()->{
   if(editor.ms<=start)return false;
   first[0]=(int)(SystemClock.elapsedRealtime()-pressed[0]);
   return true;
  });
  ui(()->{
   if(test.equals("pause")){
    require(editor.playing,"playing before pause");
    int at=editor.ms;
    editor.play.performClick();
    require(!editor.playing&&editor.ms==at,"pause");
    editor.play.performClick();
    require(editor.ms==at&&editor.playing,"resume");
   }
   if(test.equals("switch")){
    require(editor.playing,"playing before live swap");
    editor.actorTag.performLongClick();
    require(editor.playing&&editor.scene.snow!=snow,"live swap");
    editor.actorTag.performLongClick();
   }
   if(test.equals("back")){
    editor.expand.performClick();
    editor.onBackPressed();
    require(editor.playing&&!editor.expanded,"Back during playback");
   }
  });
  await(test+" completion",()->!editor.playing&&!editor.resetting);
  ui(()->{
   require(editor.ms==2000&&editor.sound==null&&editor.audioFocus==null&&
           !editor.gl.getKeepScreenOn()&&"إعادة التشغيل".contentEquals(editor.play.getContentDescription()),"finish "+test);
   require(editor.playback.positionMs()>start&&editor.playback.positionMs()>=1800,"audio head "+test);
   require(editor.scene.snow==snow&&editor.scene.cues.size()==1&&editor.scene.cues.get(0).shape==6,"manual cue");
   log.append(test).append(" ").append(editor.scene.actor()).append(" start=").append(start)
      .append(" firstProgressMs=").append(first[0]).append(" end=").append(editor.ms)
      .append(" headMs=").append(editor.playback.positionMs()).append(" recovered=").append(editor.recovered).append('\n');
  });
 }
}
