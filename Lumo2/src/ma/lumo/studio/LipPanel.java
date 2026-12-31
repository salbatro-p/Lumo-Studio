package ma.lumo.studio;

import android.view.*;
import android.widget.*;
import java.util.*;
import static java.lang.Math.*;
import static ma.lumo.studio.Art.*;
import ma.lumo.studio.Art.Sheet;

/** LM-003 / LM-004. Review is a local listening aid. Only explicit edits change the scene. */
final class LipPanel {
 private final Main m;
 final LinearLayout strip;
 private LipReview report;
 private int index,previousScale;
 LipPanel(Main editor){
  m=editor;strip=m.col();strip.setVisibility(View.GONE);
 }
 boolean active(){return report!=null;}
 void resume(){
  if(!active()||m.loopFrom>=0)return;
  LipReview.Mark mark=report.marks.get(index);
  m.loopFrom=mark.from;m.loopTo=mark.to;
  if(m.ms<mark.from||m.ms>=mark.to-5)m.show(mark.from);
 }
 void leave(){
  if(!active())return;
  if(m.loopFrom>=0)m.stop();
  report=null;strip.removeAllViews();strip.setVisibility(View.GONE);
  m.strip.setVisibility(m.expanded?View.GONE:View.VISIBLE);
  m.scale=previousScale;m.magnify.setText(m.scale+"×");m.wave.invalidate();
 }
 void review(){
  m.stop();leave();
  Sheet d=m.sheet("مراجعة الشفاه");LinearLayout p=m.body(d);
  Scene target=m.scene;
  TextView message=m.txt("كنراجع التوقيت…",14,FAINT,true,R);
  m.put(p,message,38);m.open(d);
  Main.work.execute(()->{
   LipReview result=new LipReview(target);
   m.runOnUiThread(()->{
    if(m.isDestroyed()||m.activeSheet!=d||m.scene!=target)return;
    int count=result.marks.size();
    if(count==0){
     message.setText("ما لقيناش مقاطع تستحق تنبيه");
     m.note(p,"تقدر تسمع التسجيل كامل أو تصحّح الفم عند المؤشر. التحليل تقديري.");
     m.put(p,m.btn("رجوع للشفاه",SUB,TXT,()->{d.dismiss();m.lips();}),46);return;
    }
    message.setText(count+" مقاطع   ·   "+time(result.covered)+" من "+time(result.duration));
    m.note(p,"هاد العلامات للمراجعة فقط. الوقت كيجمع المقاطع بلا تكرار. الفم كيبقى مسدود فالصمت حتى إلا طلب التوقيت فتحو.");
    int closest=0;
    while(closest+1<count&&result.marks.get(closest).at<m.ms)closest++;
    final int start=closest;
    m.put(p,m.btn("راجع من المؤشر",MINT,INK,()->{d.dismiss();begin(result,start);}),46);
    for(int i=0;i<count;i++){
     final int k=i;LipReview.Mark mark=result.marks.get(i);
     m.gap(p,7);
     LinearLayout line=m.row();m.tap(line,SUB,14,()->{d.dismiss();begin(result,k);});
     m.put(p,line,56);m.pad(line,10,0);
     m.add(line,m.new Icon(9,18,MINT),24,42,0);m.gap(line,5);
     m.add(line,m.txt(time(mark.at),13,CYAN,true,L),74,F,0);
     m.fill(line,m.txt(mark.label(),13,TXT,true,R));
    }
   });
  });
 }
 private void begin(LipReview result,int i){
  if(m.expanded)m.togglePreview();
  report=result;previousScale=m.scale;
  m.strip.setVisibility(View.GONE);strip.setVisibility(View.VISIBLE);listen(i);
 }
 private void listen(int i){
  if(!m.ready()||!active())return;
  index=i;LipReview.Mark mark=report.marks.get(index);
  strip.removeAllViews();
  LinearLayout top=m.row();m.put(strip,top,49);
  m.add(top,m.icon(13,"إنهاء المراجعة",TXT,17,SUB,()->{m.stop();leave();}),38,38,0);
  m.gap(top,8);m.add(top,m.txt((index+1)+" / "+report.marks.size(),13,CYAN,true,L),W,F,0);
  m.fill(top,m.txt(mark.label(),13,PEACH,true,R));
  LinearLayout row=m.row();m.put(strip,row,46);
  m.fill(row,m.btn(index==0?"اللائحة":"السابق",SUB,TXT,()->{if(index==0)review();else listen(index-1);}));
  m.gap(row,6);
  m.add(row,m.btn("تصحيح  "+time(mark.at),MINT,INK,()->{
   m.jump(mark.at);Scene.Cue existing=m.scene.manualAt(mark.at);
   if(existing!=null)m.edit(existing);else m.mouth();
  }),144,F,0);
  m.gap(row,6);
  m.fill(row,m.btn(index+1==report.marks.size()?"تم":"التالي",SUB,TXT,()->{
   if(index+1==report.marks.size()){m.stop();leave();}else listen(index+1);
  }));
  m.isolate(mark.at);
 }
 void draw(android.graphics.Canvas canvas,android.graphics.Paint paint,int start,int span,int w,int h){
  if(!active())return;
  for(int i=0;i<report.marks.size();i++){
   float x=(report.marks.get(i).at-start)*(w/(float)span);
   if(x<0||x>w)continue;
   paint.setColor(i==index?PEACH:VIOLET);paint.setStrokeWidth(m.dp(2));canvas.drawLine(x,0,x,h,paint);
  }
 }
 void analyze(){
  Sheet d=m.sheet("إعادة تحليل الصوت");LinearLayout p=m.body(d);
  m.note(p,"غادي نعوّض توقيت الشفاه بتحليل صوتي جديد. النص والحركات والتصحيحات المقفولة كتبقى. تقدر تتراجع من السهم.");
  m.note(p,"عدد الأقفال   "+m.scene.lockCount()+"    ·    الصمت عنده الأولوية");
  CheckBox clear=m.check(p,"حذف تصحيحات الفم غير المقفولة");
  m.gap(p,10);m.put(p,m.btn("بدء التحليل",MINT,INK,()->{
   boolean remove=clear.isChecked();d.dismiss();m.stop();leave();
   Scene target=m.scene;
   m.busy=true;m.refreshActions();m.filename.setText("إعادة تحليل الصوت…");
   Main.work.execute(()->{
    try{
     Voice fresh=Sound.analyze(m,target.voice.pcm);
     Scene next=new Scene(target);next.reanalyze(fresh.guess,remove);
     m.runOnUiThread(()->{
      if(m.isDestroyed())return;
      m.busy=false;m.apply(next);m.toast("تجدّد التحليل. بقاو "+next.lockCount()+" أقفال");
     });
    }catch(Exception|OutOfMemoryError e){
     m.runOnUiThread(()->{if(!m.isDestroyed()){m.busy=false;m.refresh();m.toast("تعذّر التحليل. التعديلات باقية");}});
    }
   });
  }),48);m.open(d);
 }
 void locks(){
  m.stop();Sheet d=m.sheet("أقفال الشفاه");LinearLayout p=m.body(d);
  m.note(p,"أي تصحيح مقفول كيبقى ثابت حتى تفك القفل ديالو. السكون كيسد الفم دائماً.");
  ArrayList<Scene.Cue> ordered=new ArrayList<>(m.scene.cues);
  Collections.sort(ordered,(a,b)->Integer.compare(a.at,b.at));
  for(Scene.Cue c:ordered)if(c.shape>=0){
   LinearLayout row=m.row();m.put(p,row,48);m.gap(p,6);
   m.add(row,m.btn(c.locked?"فك القفل":"قفل",SUB,c.locked?PEACH:MINT,()->{
    try{Scene next=new Scene(m.scene);next.toggleLock(c);m.apply(next);d.dismiss();locks();}
    catch(Exception e){m.problem(e);}
   }),95,F,0);m.gap(row,6);
   m.fill(row,m.btn(c.name()+"   "+time(c.at),SUB,TXT,()->{d.dismiss();m.jump(c.at);m.edit(c);}));
   if(c.locked&&quietConflict(m.scene,c))m.note(p,"الصمت كيسد الفم فجزء من هاد التصحيح.");
  }
  if(ordered.stream().noneMatch(c->c.shape>=0))m.note(p,"ما عندك حتى تصحيح يدوي. حرّك المؤشر وبدا بأول تصحيح.");
  m.put(p,m.btn("تصحيح عند المؤشر",MINT,INK,()->{d.dismiss();m.mouth();}),48);m.open(d);
 }
 static boolean quietConflict(Scene s,Scene.Cue c){
  if(c.shape<=0)return false;
  for(int i=s.voice.index(c.at);i<=s.voice.index(c.at+c.length-1);i++)if(s.voice.silent(i,s.gate))return true;
  return false;
 }
 // A different recording gets no inherited mouth edits until each selection is confirmed.
 void transfer(Scene old){
  Sheet d=m.sheet("مراجعة الأقفال");LinearLayout p=m.body(d);
  m.note(p,"تبدّل الصوت. اختَر غير التصحيحات اللي كتوافق التسجيل الجديد. ما كاين حتى قفل منقول تلقائياً.");
  Map<CheckBox,Scene.Cue> choices=new LinkedHashMap<>();
  for(Scene.Cue c:old.cues)if(c.locked){
   String label=c.name()+"    "+time(c.at)+" – "+time(c.at+c.length);
   if(c.at+c.length>m.scene.voice.duration){m.note(p,label+"   خارج المدة");continue;}
   if(quietConflict(m.scene,c))label+="   ·   صمت";
   choices.put(m.check(p,label),c);
  }
  m.gap(p,8);
  if(!choices.isEmpty())m.put(p,m.btn("نقل الأقفال المختارة",MINT,INK,()->{
   Scene next=new Scene(m.scene);
   try{
    for(Map.Entry<CheckBox,Scene.Cue> choice:choices.entrySet())if(choice.getKey().isChecked())next.add(choice.getValue());
    if(next.lockCount()==0){m.toast("اختَر قفلاً أو كمّل بلا أقفال");return;}
    m.apply(next);d.dismiss();
   }catch(Exception e){m.problem(e);}
  }),48);
  m.gap(p,7);m.put(p,m.btn("كمّل بلا أقفال",SUB,TXT,d::dismiss),46);
  d.done=m::resumeCommand;m.open(d);
 }
}
