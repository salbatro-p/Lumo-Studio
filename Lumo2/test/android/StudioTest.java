package ma.lumo.studio;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import static java.lang.Math.*;

/** Runs inside ma.lumo.studio.quality only. Never included in the private editor. */
public final class StudioTest extends Instrumentation {
 private Main m;
 private Context ctx;
 private String phase;
 private final StringBuilder log=new StringBuilder();
 @Override public void onCreate(Bundle options){
  super.onCreate(options);phase=options.getString("phase","frames");start();
 }
 @Override public void onStart(){
  Bundle result=new Bundle();int code=Activity.RESULT_CANCELED;
  try{
   ctx=getTargetContext();
   require("ma.lumo.studio.quality".equals(ctx.getPackageName()),"package");
   if(phase.equals("frames"))frames();
   else if(phase.equals("exports")||phase.equals("reopen"))exports(phase.equals("reopen"));
   else if(phase.equals("lips"))lips();
   else if(phase.equals("card"))card();
   else if(phase.equals("framing"))framing();
   else if(phase.equals("saved"))saved();
   else if(phase.equals("audio"))audio();
   else if(phase.equals("cache"))cache();
   else throw new AssertionError("phase");
   log.append("Studio ").append(phase).append(" PASS\n");code=Activity.RESULT_OK;
  }catch(Throwable e){log.append("Studio FAIL ").append(Log.getStackTraceString(e));}
  finally{result.putString(REPORT_KEY_STREAMRESULT,"\n"+log);finish(code,result);}
 }
 void require(boolean ok,String message){if(!ok)throw new AssertionError(message);}
 void cache()throws Exception{
  short[] input=Sound.demo(ctx).voice.pcm,pcm=new short[Voice.SR*89];
  for(int i=0;i<pcm.length;i+=input.length)System.arraycopy(input,0,pcm,i,min(input.length,pcm.length-i));
  byte[] saved=new byte[pcm.length/Voice.HOP];
  for(int i=0;i<saved.length;i++)saved[i]=(byte)(i%Voice.SHAPES.length);
  // Run both orders to expose warm-up effects. No timing threshold on a shared emulator.
  for(int pass=0;pass<2;pass++){
   Voice[] results=new Voice[2];long[] elapsed=new long[2];
   for(int step=0;step<2;step++){
    int k=step^pass;
    long start=SystemClock.elapsedRealtime();
    Voice voice=results[k]=new Voice(pcm,k==0?null:saved);
    if(k==0)for(int i=0;i<saved.length;i++)voice.guess[i]=saved[i];
    elapsed[k]=SystemClock.elapsedRealtime()-start;
   }
   Voice a=results[0],b=results[1];
   require(Arrays.equals(a.guess,b.guess)&&Arrays.equals(a.env,b.env)&&Arrays.equals(a.peak,b.peak)
    &&Arrays.equals(a.db,b.db)&&a.base==b.base,"equivalent cached waveform");
   log.append("LM-002 89s voice construction pass ").append(pass+1).append(" originalMs=").append(elapsed[0])
    .append(" cachedMs=").append(elapsed[1]).append(" equal results\n");
  }
 }
 void frames()throws Exception{
  Scene scene=new Scene(new Voice(Arrays.copyOf(Sound.demo(ctx).voice.pcm,Voice.SR*8)),"Frames");
  for(int i=0;i<Scene.MOVES.length;i++)scene.add(new Scene.Cue(i*450,1100,i,-1,1));
  for(boolean snow:new boolean[]{false,true}){
   scene.snow=snow;scene.zoom=.5f;
   for(int fps:new int[]{24,30}){
    FrameScan frames=new FrameScan(ctx.getAssets(),scene,fps,8000,new Movie(),p->{});
    for(float ratio:new float[]{9f/16f,1,16f/9f}){
     float old=1f;
     float unit=snow?max(1.04f,.635f/ratio):max(4.04f,2.15f/ratio);
     for(FrameScan.Bounds b:frames.body)old=min(old,b.margin(unit,snow?.928f:-2.03f,ratio));
     FrameScan.Result result=frames.check(ratio,.5f);
     FrameScan.Result close=frames.check(ratio,1.45f);
     log.append(String.format(Locale.US,"%s %d fps ratio %.3f frames=%d previous=%.4f margin=%.4f warnings=%d worst=%d close=%.4f suggested=%.2f%n",
      scene.actor(),fps,ratio,result.count,old,result.margin,result.unsafe,result.at,close.margin,close.suggested));
     require(result.count==fps*8&&result.unsafe==0,"frame count and 5% body margin");
     require(close.suggested>0&&frames.check(ratio,close.suggested).unsafe==0,"repair near shot");
    }
   }
  }
 }
 void exports(boolean reopen)throws Exception{
  Scene scene=new Scene(new Voice(Arrays.copyOfRange(Sound.demo(ctx).voice.pcm,Voice.SR/2,Voice.SR)),"QA");
  scene.add(new Scene.Cue(0,490,0,-1,1));scene.add(new Scene.Cue(70,90,-1,6,1,true));
  scene.zoom=.5f;
  for(boolean snow:new boolean[]{false,true}){
   scene.snow=snow;
   for(int kind:new int[]{0,1,2,3}){
    int width=720,height=720,rate=snow?24:30,length=scene.voice.duration;
    String name=scene.actor()+"-"+kind+Main.EXT[kind];
    File temp=new File(ctx.getCacheDir(),name);
    Movie task=new Movie();scene.theme=kind==3?(snow?2:3):0;
    ExportCheck expected=new ExportCheck(scene,width,height,rate,length,()->false);
    if(reopen){
     Delivery.verify(new File(ctx.getExternalFilesDir("Evidence"),name),kind,expected);
     log.append(name).append(" reopened in new process and checked\n");
     continue;
    }
    Log.i("StudioTest","render "+name);
    if(kind<=1)ModelExport.render(ctx,scene,temp,kind==1,rate,length,task,n->{});
    else if(kind==2)LayerExport.render(ctx,scene,temp,width,height,rate,length,task,n->{});
    else task.render(ctx,scene,temp,width,height,rate,length,n->{});
    Uri uri=Uri.parse(TestDocument.BASE+name);
    String summary=Delivery.publish(ctx.getContentResolver(),uri,temp,kind,expected,stage->Log.i("StudioTest",stage));
    require(summary.contains("تطابق"),"post-save result");
    log.append(name).append(" bytes=").append(temp.length()).append(" duration=").append(length).append(" frames=").append(expected.frames).append(" verified\n");
    if(kind==0){
     for(String broken:new String[]{"short.glb","unreadable.glb"}){
      boolean blocked=false;
      try{Delivery.publish(ctx.getContentResolver(),Uri.parse(TestDocument.BASE+broken),temp,0,expected,value->{});}
      catch(IOException expectedFailure){blocked=true;}
      require(blocked,"block "+broken);
     }
     log.append("short and unreadable providers rejected\n");
    }
    temp.delete();
   }
  }
 }
 void ui(Runnable task){
  Throwable[] error={null};
  runOnMainSync(()->{try{task.run();}catch(Throwable e){error[0]=e;}});
  if(error[0]!=null)throw new AssertionError(error[0]);
 }
 void audio()throws Exception{
  Scene quiet=new Scene(new Voice(new short[Voice.SR/2]),"Silence");
  quiet.add(new Scene.Cue(0,490,0,-1,1));quiet.zoom=.5f;
  Scene spoken=new Scene(new Voice(Arrays.copyOfRange(Sound.demo(ctx).voice.pcm,Voice.SR/2,Voice.SR)),"Speech");
  File file=new File(ctx.getCacheDir(),"muted.mp4");
  try{
   new Movie().render(ctx,quiet,file,320,320,24,500,n->{});
   Delivery.verify(file,3,new ExportCheck(quiet,320,320,24,500,()->false));
   log.append("Intentional silent scene with animated wave accepted\n");
   boolean blocked=false;
   try{Delivery.verify(file,3,new ExportCheck(spoken,320,320,24,500,()->false));}
   catch(IOException e){blocked=true;}
   require(blocked,"AAC replaced by silence");
   log.append("Silent AAC in a spoken scene rejected\n");
  }finally{file.delete();}
 }
 void await(String label,BooleanSupplier condition){
  boolean[] done={false};long end=SystemClock.elapsedRealtime()+120000;
  while(SystemClock.elapsedRealtime()<end){
   ui(()->done[0]=condition.getAsBoolean());
   if(done[0])return;
   SystemClock.sleep(60);
  }
  throw new AssertionError("timeout "+label);
 }
 void ready(){await("editor",()->m.ready()&&!m.away);}
 void flush()throws Exception{Main.work.submit(()->{}).get(90,TimeUnit.SECONDS);}
 void startEditor(){
  m=(Main)startActivitySync(new Intent(ctx,Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
  ready();
 }
 void load(Scene scene){
  ui(()->m.load(false,()->new Project(0,0,scene.name,scene,0,0,false)));
  ready();require(m.scene==scene,"test scene loaded");
 }
 View find(View v,String label){
  if(v instanceof TextView&&label.contentEquals(((TextView)v).getText()))return v;
  if(v instanceof ViewGroup){
   ViewGroup g=(ViewGroup)v;
   for(int i=0;i<g.getChildCount();i++){View hit=find(g.getChildAt(i),label);if(hit!=null)return hit;}
  }
  return null;
 }
 View item(String label){return find(m.activeSheet==null?m.editor:m.activeSheet.shade,label);}
 void click(String label){
  View v=item(label);
  while(v!=null&&!v.isClickable())v=(View)v.getParent();
  require(v!=null&&v.isEnabled(),label);
  if(v instanceof CheckBox){
   // CompoundButton can return false even after toggling when it has no OnClickListener.
   CheckBox b=(CheckBox)v;boolean before=b.isChecked();
   b.performClick();require(before!=b.isChecked(),label);
  }else require(v.performClick(),label);
 }
 void shot(String name)throws Exception{
  waitForIdleSync();SystemClock.sleep(350);
  android.graphics.Bitmap bitmap=getUiAutomation().takeScreenshot();
  require(bitmap!=null,"screenshot");
  try(FileOutputStream out=new FileOutputStream(new File(ctx.getExternalFilesDir("Evidence"),name+".png"))){
   require(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out),"PNG");
  }finally{bitmap.recycle();}
 }
 void lips()throws Exception{
  startEditor();
  short[] pcm=new short[12*Voice.SR];
  for(int i=0;i<pcm.length;i++)if(i<Voice.SR*3.5||i>=Voice.SR*4.25)
   pcm[i]=(short)((5500+3000*Math.sin(i*.00063))*Math.sin(i*.038));
  Voice v=new Voice(pcm);Arrays.fill(v.guess,1);Arrays.fill(v.guess,100,103,4);
  Scene scene=new Scene(v,"مراجعة الدرس");scene.track=Voice.empty(v.n);Arrays.fill(scene.track,800,818,6);
  scene.add(new Scene.Cue(3800,120,-1,4,1,true));
  load(scene);
  ui(()->{click("الشفاه");click("مراجعة المقاطع المشكوك فيها");});
  await("review",()->item("راجع من المؤشر")!=null);
  shot("review");
  ui(()->click("راجع من المؤشر"));
  await("short loop",()->m.playing&&m.loopFrom==320&&m.loopTo==1920);
  ui(()->{click("التالي");require(m.loopFrom==3150&&m.loopTo==4750,"loop bounds");});
  await("review playback",()->m.playing&&m.ms>3300);
  ui(()->{m.toggle();require(!m.playing&&m.lip.active(),"pause keeps review");m.toggle();});
  await("resume excerpt",()->m.playing);
  ui(()->require(m.loopFrom==3150&&m.loopTo==4750,"resume stays within selected excerpt"));
  ui(()->{m.stop();m.jump(3850);require(m.probe.silence&&m.probe.gap==0,"quiet correction suppressed");});
  shot("focus");
  ui(()->{m.onBackPressed();require(!m.lip.active()&&!m.playing&&m.scale==1,"review back");
   m.lip.locks();click("فك القفل");require(m.scene.lockCount()==0,"unlock");
   m.closeSheet();m.history(false);require(m.scene.lockCount()==1,"undo lock");});
  log.append("LM-003 review, next, bounded loop, silence and Back OK\n");
  Scene old=new Scene(new Voice(Arrays.copyOf(Sound.demo(ctx).voice.pcm,Voice.SR)),"تصحيح الدرس");
  old.snow=true;load(old);
  ui(()->{
   m.jump(450);m.mouth();click("MBP");click("قفل التصحيح بعد الإضافة");click("إضافة التصحيح");
   require(m.scene.lockCount()==1&&m.probe.shape==6,"new lock");
  });
  for(int i=0;i<3;i++){
   ui(()->{m.lip.analyze();click("بدء التحليل");});
   ready();flush();
   ui(()->require(m.scene.method.equals("تحليل الصوت")&&m.scene.lockCount()==1&&m.probe.shape==6,"reanalysis"));
  }
  Scene saved=m.projects.start().scene;
  require(saved.lockCount()==1&&saved.manualAt(450).locked,"saved lock");
  ui(()->{m.sequence();click("إزالة الحركات والتصحيحات غير المقفولة");
   require(m.scene.lockCount()==1,"clear protects lock");});
  Scene fresh=new Scene(new Voice(pcm),"تسجيل جديد");load(fresh);
  ui(()->{
   m.lip.transfer(saved);require(m.scene.lockCount()==0,"transfer default");
   click("كمّل بلا أقفال");require(m.scene.lockCount()==0,"skip lock");
   m.lip.transfer(saved);CheckBox option=(CheckBox)m.activeSheet.body.getChildAt(1);
   require(!option.isChecked(),"explicit per-lock approval");option.performClick();
   click("نقل الأقفال المختارة");require(m.scene.lockCount()==1,"copy after approval");
   m.history(false);require(m.scene.lockCount()==0,"transfer undo");m.history(true);
   m.lip.locks();
  });
  shot("locks");ui(()->m.closeSheet());flush();
  log.append("LM-004 lock, undo, 3 acoustic passes, clear, transfer opt-in and SQLite restore OK\n");
 }
 String clipboard(){
  ClipboardManager cb=(ClipboardManager)ctx.getSystemService(Context.CLIPBOARD_SERVICE);
  return cb.getPrimaryClip().getItemAt(0).getText().toString();
 }
 void card()throws Exception{
  startEditor();
  Scene source=new Scene(new Voice(Arrays.copyOf(Sound.demo(ctx).voice.pcm,Voice.SR*2)),"المقطع الأول");
  source.script="LOCAL_ONLY_TEST";source.add(new Scene.Cue(450,120,-1,6,1,true));load(source);
  ui(()->{click("المساعد");click("بطاقة القدرات");click("العربية");});
  shot("card");
  ui(()->{
   click("نسخ البطاقة");
   require(clipboard().contains("Language: ar")&&clipboard().contains("0.450–0.570 MBP")&&
    !clipboard().contains(source.script)&&!clipboard().contains(source.name),"clipboard privacy");
   click("بطاقة القدرات");click("إضافة النص المنطوق لهاد النسخة فقط");click("نسخ البطاقة");
   require(clipboard().contains(source.script),"consent");
   click("نسخ الطلب");require(!clipboard().contains(source.script),"transient consent");
   m.closeSheet();m.assistant("Snow | 0 nod | pause");click("مراجعة الأوامر");
   require(!m.scene.snow,"preview before changes");click("تطبيق الأوامر");require(m.scene.snow,"approved changes");
   m.assistant("LUMO | 0 wvae");click("مراجعة الأوامر");
   require(item(Capabilities.unknown("wvae"))!=null,"persistent suggestion");
   require(m.scene.snow&&item("تطبيق الأوامر")==null,"bad command rejected");m.closeSheet();
  });
  Uri uri=Uri.parse(TestDocument.BASE+"watch.txt");
  try(OutputStream out=ctx.getContentResolver().openOutputStream(uri,"wt")){out.write("LUMO | 0 wave | pause".getBytes("UTF-8"));}
  ui(()->m.connect(uri));await("live review",()->item("تطبيق الأوامر")!=null);
  ui(()->{
   require(m.scene.snow,"live file cannot apply itself");click("تطبيق الأوامر");
   require(!m.scene.snow,"live approval");m.disconnect();
  });
  flush();require(m.projects.start().scene.language.equals("ar"),"language saved");
  log.append("LM-007 language, consent, no filename, valid/invalid commands and live review OK\n");
 }
 void framing()throws Exception{
  startEditor();
  Scene scene=new Scene(new Voice(Arrays.copyOf(Sound.demo(ctx).voice.pcm,Voice.SR*4)),"مراجعة الكادر");
  scene.zoom=1.45f;scene.snow=true;
  for(int i=0;i<8;i++)scene.add(new Scene.Cue(i*450,1100,i,-1,1));
  load(scene);
  ui(()->{m.setFrame(2,true);m.exportOptions(2);click("فحص الكادر قبل الحفظ");});
  await("warning",()->item("متابعة بالقصّ الحالي")!=null);
  shot("warning");
  ui(()->{
   LinearLayout p=m.activeSheet.body;
   TextView repair=null;
   for(int i=0;i<p.getChildCount();i++)if(p.getChildAt(i) instanceof TextView){
    TextView v=(TextView)p.getChildAt(i);if(v.getText().toString().contains("إصلاح الكادر"))repair=v;
   }
   require(repair!=null&&repair.performClick(),"repair");
  });
  await("fixed framing",()->item("هامش 5% محفوظ")!=null&&item("اختيار مكان الحفظ")!=null);
  shot("safe");
  ui(()->{require(m.scene.zoom<1.45f,"widened");m.closeSheet();m.history(false);require(m.scene.zoom==1.45f,"undo repair");});
  log.append("LM-005 raster preflight, preview, repair, repeat check and undo OK\n");
 }
 void saved()throws Exception{
  startEditor();
  Scene scene=new Scene(new Voice(Arrays.copyOf(Sound.demo(ctx).voice.pcm,Voice.SR)),"نتيجة التصدير");
  load(scene);
  for(String sample:new String[]{"short","unreadable","full","cancel","checked"}){
   ui(()->{m.limit=420;m.output=0;m.render(Uri.parse(TestDocument.BASE+sample+".glb"));if(sample.equals("cancel"))click("إلغاء");});
   ready();
   ui(()->{
    if(sample.equals("checked"))require(item("مشاركة الملف")!=null,"verified actions");
    else{
     require(item("مشاركة الملف")==null,"unverified file has no share option");
     if(sample.equals("full"))require(TestDocument.spaceExhausted,"ENOSPC during write");
     if(!sample.equals("cancel"))require(item("التصدير ما تكملش")!=null,"failure explained");
    }
   });
   if(sample.equals("checked"))shot("verified");
   if(sample.equals("short"))shot("incomplete");
   ui(()->m.closeSheet());
  }
  log.append("LM-006 short save, denied readback, simulated ENOSPC after 4096 bytes and cancelled job never show success. Verified GLB enabled sharing.\n");
 }
}
