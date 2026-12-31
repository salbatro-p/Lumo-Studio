package ma.lumo.studio;

import android.graphics.*;
import android.net.Uri;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.List;
import ma.lumo.studio.Art.Sheet;
import static ma.lumo.studio.Art.*;

/** The library reads only small summaries. Portraits reuse the two bundled actor icons. */
final class ProjectPanel {
 private final Main m;
 private final Bitmap[] portraits=new Bitmap[2];
 ProjectPanel(Main editor){m=editor;}

 void open(){
  m.stop();
  Sheet d=m.sheet("مشاريعي");LinearLayout p=m.body(d);
  if(m.ready()){
   m.put(p,m.btn("تسجيل جديد",MINT,INK,()->{d.dismiss();m.picker(Main.AUDIO);}),48);
   m.gap(p,8);LinearLayout tools=m.row();m.put(p,tools,45);
   m.fill(tools,m.btn("تغيير الاسم",SUB,TXT,()->{d.dismiss();rename();}));
   m.gap(tools,8);
   m.fill(tools,m.btn("نسخ المشروع",SUB,CYAN,()->{
    d.dismiss();Project copy=m.snapshot().duplicate();m.load(false,()->copy);
   }));
  }else{
   m.put(p,m.btn("إعادة محاولة الفتح",MINT,INK,()->{d.dismiss();m.load(true,m.projects::start);}),48);
  }
  TextView heading=m.txt("فتح المكتبة…",13,FAINT,true,R);m.put(p,heading,42);
  m.open(d);
  Main.work.execute(()->{
   try{
    List<ProjectStore.Entry> items=m.projects.list();
    m.runOnUiThread(()->{
     if(m.isDestroyed()||m.activeSheet!=d)return;
     heading.setText(items.isEmpty()?"ما قدرناش نلقاو مشروع محفوظ":"آخر الحلقات    ·    "+items.size());
     for(ProjectStore.Entry item:items)card(d,p,item);
    });
   }catch(Exception e){m.runOnUiThread(()->heading.setText("تعذّر فتح المكتبة. عاود المحاولة"));}
  });
 }
 private Bitmap portrait(boolean snow){
  int i=snow?1:0;
  if(portraits[i]==null)try(InputStream file=m.getAssets().open(snow?"snow_icon.jpg":"lumo_icon.jpg")){
   portraits[i]=BitmapFactory.decodeStream(file);
  }catch(IOException ignored){}
  return portraits[i];
 }
 private void card(Sheet d,LinearLayout p,ProjectStore.Entry e){
  boolean current=m.project!=null&&e.id==m.project.id;
  int pos=current?m.ms:e.position;
  String title=current?m.project.title:e.title;
  LinearLayout card=m.row();
  m.tap(card,current?0xff22372f:SUB,17,()->{
   d.dismiss();if(!current)m.load(false,()->m.projects.open(e.id));
  });
  m.pad(card,12,10);card.setSelected(current);
  card.setContentDescription(title+" • "+(current?"المشروع الحالي":"فتح المشروع")+" "+e.id+" • "+time(pos));
  m.put(p,card,87);m.gap(p,9);
  LinearLayout details=m.col();m.fill(card,details);
  LinearLayout top=m.row();m.put(details,top,27);
  TextView badge=m.txt(current?"الحالي":"#"+e.id,12,current?MINT:FAINT,true,L);
  m.add(top,badge,W,F,0);m.gap(top,8);
  TextView label=m.txt(title,15,TXT,true,R);
  label.setSingleLine();label.setEllipsize(TextUtils.TruncateAt.END);m.fill(top,label);
  LinearLayout info=m.row();m.put(details,info,26);
  TextView times=m.txt(time(pos)+"  /  "+time(e.duration),12,FAINT,false,L);
  times.setTextDirection(View.TEXT_DIRECTION_LTR);m.add(info,times,W,F,0);
  m.fill(info,m.txt(e.snow?"Snow":"LUMO",12,current?MINT:CYAN,true,R));
  m.gap(details,5);
  LinearLayout progress=m.row();progress.setBackground(m.box(0x36ffffff,3,0));progress.setClipToOutline(true);
  View meter=new View(m);meter.setBackgroundColor(current?MINT:CYAN);
  progress.setWeightSum(e.duration);progress.setGravity(Gravity.LEFT);
  m.add(progress,meter,0,F,pos);m.put(details,progress,4);
  m.gap(card,13);
  ImageView icon=new ImageView(m);icon.setImageBitmap(portrait(e.snow));icon.setScaleType(ImageView.ScaleType.CENTER_CROP);
  icon.setBackground(m.box(BG,12,0));icon.setClipToOutline(true);m.add(card,icon,58,64,0);
 }
 private void rename(){
  Sheet d=m.sheet("تغيير اسم المشروع");LinearLayout p=m.body(d);
  EditText title=m.field(p,"اسم الدرس",m.project.title,1);
  title.setSingleLine();title.setFilters(new InputFilter[]{new InputFilter.LengthFilter(64)});
  title.selectAll();m.gap(p,12);
  m.put(p,m.btn("حفظ الاسم",MINT,INK,()->{
   String value=title.getText().toString().trim();
   if(value.isEmpty()){title.setError("كتب اسم الدرس");return;}
   m.rename(value);d.dismiss();open();
  }),48);m.open(d);
 }
 void choose(Uri uri){
  m.stop();
  Sheet d=m.sheet("تسجيل جديد");LinearLayout p=m.body(d);
  m.note(p,"المشروع الحالي غادي يبقى محفوظ فالمكتبة.");
  m.put(p,m.btn("مشروع جديد",MINT,INK,()->start(d,uri,null)),49);
  m.note(p,"بداية بلا حركات، مع تحليل الشفاه من الصوت الجديد.");
  m.gap(p,8);
  m.put(p,m.btn("نسخة بحركات المشروع",SUB,CYAN,()->start(d,uri,m.snapshot())),49);
  m.note(p,"نحتافظو بالشخصية والكادر والخلفية والحركات اللي كتدخل فمدة التسجيل. تصحيحات الشفاه كتبقى مع الصوت الأصلي.");
  if(m.scene.lockCount()>0)m.note(p,"مع النسخة غادي تراجع الأقفال قبل ما تنقلها للصوت الجديد.");
  d.done=m::resumeCommand;m.open(d);
 }
 private void start(Sheet d,Uri uri,Project template){
  d.done=null;d.dismiss();
  m.load(false,()->Project.imported(Sound.decode(m,uri),m.filename(uri),template),template==null?null:template.scene);
  m.filename.setText("تحليل النطق…");
 }
}
