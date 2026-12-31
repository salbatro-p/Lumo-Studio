package ma.lumo.studio;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.*;
import android.database.DatabaseUtils;
import android.database.sqlite.*;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/** LM-002. Run prepare, interrupt and restore as separate processes in the isolated package. */
public final class ProjectTest extends Instrumentation {
 private Main editor;
 private String phase;
 private final StringBuilder log=new StringBuilder();
 private static final String PACKAGE="ma.lumo.studio.projectsqa";

 @Override public void onCreate(Bundle options){super.onCreate(options);phase=options.getString("phase","prepare");start();}
 @Override public void onStart(){
  Bundle result=new Bundle();int code=Activity.RESULT_CANCELED;
  try{
   Context ctx=getTargetContext();
   require(PACKAGE.equals(ctx.getPackageName()),"test package");
   if(phase.equals("prepare")&&!ctx.getSharedPreferences("lumo",0).contains("active"))seed(ctx);
   editor=(Main)startActivitySync(new Intent(ctx,Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
   ready();
   if(phase.equals("prepare"))prepare();
   else if(phase.equals("upgrade"))upgrade();
   else if(phase.equals("protected"))protectedCopy();
   else if(phase.equals("interrupt"))interrupt();
   else if(phase.equals("restore"))restore();
   else throw new AssertionError("phase");
   code=Activity.RESULT_OK;log.append("LM-002 ").append(phase).append(" PASS\n");
  }catch(Throwable e){log.append("LM-002 FAIL ").append(Log.getStackTraceString(e));}
  finally{result.putString(REPORT_KEY_STREAMRESULT,"\n"+log);finish(code,result);}
 }
 // Recreate the 2.0 fixture if an in-place upgrade was not used.
 void seed(Context ctx)throws Exception{
  short[] pcm=Arrays.copyOfRange(Sound.demo(ctx).voice.pcm,44100,176400);
  Scene old=new Scene(new Voice(pcm),"lesson.mp3");
  old.snow=true;old.theme=1;old.zoom=.5f;old.add(new Scene.Cue(500,150,-1,6,1));
  ByteBuffer b=ByteBuffer.allocate(2*pcm.length).order(ByteOrder.LITTLE_ENDIAN);b.asShortBuffer().put(pcm);
  try(FileOutputStream out=ctx.openFileOutput("clip2.raw",0)){out.write(b.array());}
  org.json.JSONObject legacy=old.pack(true);legacy.remove("language");
  require(ctx.getSharedPreferences("lumo",0).edit().putString("active",legacy.put("key","clip2").toString()).commit(),"seed");
 }
 void require(boolean ok,String message){if(!ok)throw new AssertionError(message);}
 void ui(Runnable task){
  Throwable[] error={null};
  runOnMainSync(()->{try{task.run();}catch(Throwable e){error[0]=e;}});
  if(error[0]!=null)throw new AssertionError(error[0]);
 }
 void await(String label,BooleanSupplier condition){
  boolean[] done={false};
  long end=SystemClock.elapsedRealtime()+90000;
  while(SystemClock.elapsedRealtime()<end){
   ui(()->done[0]=condition.getAsBoolean());
   if(done[0])return;
   SystemClock.sleep(50);
  }
  throw new AssertionError("timeout "+label);
 }
 void ready(){await("editor",()->editor.ready()&&!editor.away);}
 void flush()throws Exception{Main.work.submit(()->{}).get(30,TimeUnit.SECONDS);}
 View find(View v,String label){
  if(v instanceof TextView&&label.contentEquals(((TextView)v).getText()))return v;
  if(v instanceof EditText&&label.isEmpty())return v;
  if(v instanceof ViewGroup){
   ViewGroup group=(ViewGroup)v;
   for(int i=0;i<group.getChildCount();i++){View item=find(group.getChildAt(i),label);if(item!=null)return item;}
  }
  return null;
 }
 View item(String label){return find(editor.activeSheet==null?editor.editor:editor.activeSheet.shade,label);}
 void click(String label){
  View v=item(label);
  while(v!=null&&!v.isClickable())v=(View)v.getParent();
  require(v!=null&&v.performClick(),label);
 }
 void open(String title){
  ui(()->click("مشاريعي"));
  await("card "+title,()->item(title)!=null);
  ui(()->click(title));ready();
  ui(()->require(editor.project.title.equals(title)&&editor.past.isEmpty()&&editor.future.isEmpty(),"switch and reset history"));
 }
 void checkLegacy()throws Exception{
  Scene old=editor.scene;
  require(editor.project.id==1&&old.snow&&old.theme==1&&old.zoom==.5f&&old.voice.duration==3000,"legacy scene");
  require(old.cues.size()==1&&old.cues.get(0).shape==6&&old.cues.get(0).at==500,"legacy cue");
  String json=editor.getSharedPreferences("lumo",0).getString("active","");
  require(new org.json.JSONObject(json).getString("key").equals("clip2"),"legacy preferences");
  require(Arrays.equals(Sound.fromBytes(Sound.read(editor.openFileInput("clip2.raw"),300000)),old.voice.pcm),"legacy PCM");
 }
 void audio(int duration,boolean template){
  Uri uri=Uri.parse("content://"+PACKAGE+".audio/"+duration);
  ui(()->{
   if(template)editor.handle(new Intent(Intent.ACTION_SEND).setType("audio/mpeg").putExtra(Intent.EXTRA_STREAM,uri));
   else editor.onActivityResult(Main.AUDIO,Activity.RESULT_OK,new Intent().setData(uri));
   require(item("مشروع جديد")!=null&&item("نسخة بحركات المشروع")!=null,"choice before load");
   click(template?"نسخة بحركات المشروع":"مشروع جديد");
  });
  ready();
  require(editor.scene.name.equals("lesson.mp3")&&Math.abs(editor.scene.voice.duration-duration*1000)<100,"decoded MP3");
 }
 void prepare()throws Exception{
  checkLegacy();require(editor.projects.list().size()==1,"single migration");
  log.append("2.0 scene, raw PCM, MBP and preferences preserved\n");
  audio(3,false);
  ui(()->{
   require(!editor.scene.snow&&editor.scene.cues.isEmpty()&&editor.project.id==2,"clean import");
   Scene edited=new Scene(editor.scene);
   edited.add(new Scene.Cue(300,140,-1,6,1));edited.add(new Scene.Cue(1200,1620,1,-1,1));
   editor.apply(edited);editor.setFrame(1,true);editor.jump(1730);
  });
  audio(2,true);
  ui(()->{
   Scene next=editor.scene;
   require(editor.project.id==3&&editor.ms==0&&editor.exact&&editor.format==1,"new recording");
   require(next.cues.size()==1&&next.cues.get(0).move==1&&next.cues.get(0).length==next.voice.duration-1200,"trim and no stale mouth");
   editor.swapActor(true);editor.setFrame(2,true);editor.jump(860);
   click("مشاريعي");click("نسخ المشروع");
  });
  ready();
  ui(()->{
   require(editor.project.id==4&&editor.ms==860&&editor.scene.snow,"duplicate");
   editor.swapActor(false);editor.jump(470);
   click("مشاريعي");click("تغيير الاسم");((EditText)item("")).setText("الحلقة الرابعة");click("حفظ الاسم");
  });
  await("rename",()->item("الحلقة الرابعة")!=null);
  ui(()->editor.closeSheet());flush();
  ProjectStore store=editor.projects;
  require(store.open(4).recording==store.open(3).recording&&store.open(2).recording!=store.open(3).recording,"recording ids");
  require(Arrays.equals(store.open(4).scene.voice.guess,editor.scene.voice.guess),"cached prediction");
  require(store.list().size()==4&&store.start().id==4,"selection");
  log.append("picker + share, same name MP3 x2, trim, copy, rename, framing and cached prediction OK\n");
 }
 // Upgrade the four projects created by LM-002, without clearing the test package.
 void upgrade()throws Exception{
  require(editor.projects.list().size()==4,"project count");
  if(editor.project.id!=1)open("lesson.mp3");
  checkLegacy();
  require(editor.scene.lockCount()==0&&editor.scene.language.equals("und"),"prior project defaults");
  open("الحلقة الرابعة");
  require(editor.ms==470&&editor.scene.lockCount()==0&&editor.scene.language.equals("und"),"old copy");
  ui(()->{
   Scene changed=new Scene(editor.scene);changed.language="ar";
   changed.add(new Scene.Cue(470,100,-1,6,1,true));editor.apply(changed);
  });
  flush();
  require(editor.projects.start().scene.lockCount()==1,"durable lock");
  log.append("LM-004 previous library and 2.0 defaults OK, saved lock and language in copy\n");
 }
 void protectedCopy()throws Exception{
  require(editor.project.id==4&&editor.ms==470&&editor.scene.language.equals("ar"),"language and cursor");
  Scene.Cue lock=editor.scene.manualAt(470);
  require(lock!=null&&lock.locked&&lock.shape==6,"protected correction across process exit");
  Scene source=editor.projects.open(3).scene;
  require(source.lockCount()==0&&source.language.equals("und"),"source unaffected");
  ui(()->{
   Scene clean=new Scene(editor.scene);clean.toggleLock(lock);
   clean.cues.removeIf(c->c.shape>=0);clean.language="und";editor.apply(clean);
  });
  flush();
  require(editor.projects.start().scene.lockCount()==0,"unlocked copy saved");
  log.append("LM-004 independent lock, cursor and language after process exit OK\n");
 }
 void interrupt()throws Exception{
  require(editor.project.id==4&&editor.ms==470,"before interruption");
  SQLiteDatabase db=editor.projects.getWritableDatabase();
  db.beginTransaction();
  Project p=editor.project;
  editor.projects.save(new Project(4,p.recording,"incomplete",p.scene,2,0,false));
  editor.projects.activate(editor.projects.open(2));
  require(editor.projects.start().id==2&&editor.projects.open(4).title.equals("incomplete"),"uncommitted updates");
  Log.i("ProjectTest","LM-002 kill inside open transaction");
  android.os.Process.killProcess(android.os.Process.myPid());
  throw new AssertionError("process alive");
 }
 void restore()throws Exception{
  require(editor.project.id==4&&editor.ms==470&&editor.project.title.equals("الحلقة الرابعة")&&!editor.scene.snow,"rollback");
  open("lesson.mp3 (2)");
  require(editor.project.id==2&&editor.ms==1730&&editor.exact&&editor.format==1&&!editor.scene.snow,"first MP3");
  require(editor.scene.cues.size()==2&&editor.scene.cues.get(0).shape==6,"first correction");
  short[] first=editor.scene.voice.pcm;
  open("lesson.mp3 (3)");
  require(editor.project.id==3&&editor.ms==860&&editor.format==2&&editor.exact&&editor.scene.snow,"second MP3");
  require(editor.scene.cues.size()==1&&!Arrays.equals(Arrays.copyOf(first,44100),Arrays.copyOf(editor.scene.voice.pcm,44100)),"different PCM");
  open("lesson.mp3");checkLegacy();
  log.append("rollback, selection, both MP3s and legacy after process death OK\n");
  ProjectStore store=editor.projects;SQLiteDatabase db=store.getWritableDatabase();
  long max=db.getMaximumSize(),pages=DatabaseUtils.longForQuery(db,"PRAGMA page_count",null);
  db.setMaximumSize(pages*db.getPageSize());
  boolean failed=false;
  try{store.activate(Project.imported(new Voice(new short[Voice.SR*8]),"full",null));}
  catch(SQLiteFullException expected){failed=true;}
  finally{db.setMaximumSize(max);}
  require(failed&&store.start().id==1&&store.list().size()==4,"full disk rollback");
  require(DatabaseUtils.longForQuery(db,"SELECT count(*) FROM recordings",null)==3,"no orphan recording");
  require("ok".equals(DatabaseUtils.stringForQuery(db,"PRAGMA integrity_check",null)),"integrity");
  ui(()->editor.load(false,()->store.open(999)));
  ready();flush();
  require(editor.project.id==1&&store.start().id==1,"failed switch retains editor");
  checkLegacy();
  log.append("SQLITE_FULL rollback, failed switch, recording count and integrity OK\n");
 }
}
