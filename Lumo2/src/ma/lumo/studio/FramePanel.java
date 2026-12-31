package ma.lumo.studio;

import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.Locale;
import static ma.lumo.studio.Art.*;
import ma.lumo.studio.Art.Sheet;

/** LM-005. Check the whole selected range. The thumbnail is the least safe frame. */
final class FramePanel {
 private final Main m;
 private Movie pending;
 FramePanel(Main editor){m=editor;}
 void cancel(){if(pending!=null)pending.cancel=true;}
 void inspect(boolean exporting){
  m.stop();
  int length=exporting?Math.min(m.limit,m.scene.voice.duration):m.scene.voice.duration;
  int rate=m.fps;
  Scene target=m.scene;int format=m.format;
  show(target,format,exporting,rate,length,null);
 }
 private void show(Scene target,int format,boolean exporting,int fps,int length,FrameScan cached){
  Sheet d=m.sheet("فحص الكادر");LinearLayout p=m.body(d);
  TextView status=m.txt("كنراجع الحركة…",14,MINT,true,R);m.put(p,status,45);
  m.put(p,m.btn("إلغاء الفحص",SUB,TXT,d::dismiss),46);
  int[] dims=Main.dims[format];
  float ratio=dims[0]/(float)dims[1];
  int w=dims[0]/4,h=dims[1]/4;
  cancel();Movie job=pending=new Movie();
  d.done=()->job.cancel=true;
  d.shade.setKeepScreenOn(true);m.open(d);
  Main.work.execute(()->{
   try{
    FrameScan scan=cached!=null?cached:new FrameScan(m.getAssets(),target,fps,length,job,
     value->m.runOnUiThread(()->{if(!job.cancel)status.setText("فحص الإطارات   "+value+" %");}));
    if(job.cancel)return;
    FrameScan.Result result=scan.check(ratio,target.zoom);
    Bitmap thumb=LayerExport.thumbnail(m,target,result.at,fps,w,h);
    m.runOnUiThread(()->{
     if(job.cancel||m.isDestroyed()||m.activeSheet!=d||m.scene!=target){thumb.recycle();return;}
     pending=null;d.shade.setKeepScreenOn(false);p.removeAllViews();
     display(p,d,scan,result,thumb,exporting,format,fps,length);
    });
   }catch(Exception|OutOfMemoryError e){
    if(job.cancel)return;
    m.runOnUiThread(()->{
     if(m.isDestroyed()||m.activeSheet!=d)return;
     pending=null;d.shade.setKeepScreenOn(false);p.removeAllViews();
     m.note(p,"ما قدرناش نكمّلو فحص الكادر. جرّب مدة أقصر أو رجع للمعاينة.");
     m.put(p,m.btn("الرجوع للمحرّر",SUB,TXT,d::dismiss),46);
    });
   }
  });
 }
 private void display(LinearLayout p,Sheet d,FrameScan scan,FrameScan.Result check,Bitmap thumb,
                      boolean exporting,int format,int fps,int length){
  boolean ok=check.unsafe==0;
  int color=ok?MINT:PEACH;
  String subject=check.full?"الجسم كامل":"الرأس فاللقطة القريبة";
  String summary=ok?"هامش 5% محفوظ":check.margin<0?"احتمال قصّ فالكادر":"الحركة قريبة من الحافة";
  m.put(p,m.txt(summary,17,color,true,R),32);
  m.note(p,subject+"   ·   "+m.ratios[format]+"   ·   "+check.count+" إطار   ·   "+fps+" fps");
  int height=thumb.getWidth()>thumb.getHeight()?146:182;
  int width=Math.round(height*thumb.getWidth()/(float)thumb.getHeight());
  LinearLayout holder=m.row();m.put(p,holder,height);
  ImageView image=new ImageView(m){
   final Paint line=new Paint(Paint.ANTI_ALIAS_FLAG);
   protected void onDraw(Canvas c){
    super.onDraw(c);line.setColor(color);line.setStyle(Paint.Style.STROKE);line.setStrokeWidth(m.dp(1));
    float x=getWidth()*.05f,y=getHeight()*.05f;
    c.drawRect(x,y,getWidth()-x,getHeight()-y,line);
   }
  };
  image.setImageBitmap(thumb);image.setScaleType(ImageView.ScaleType.FIT_XY);
  image.setContentDescription("أضيق هامش عند "+time(check.at));
  image.setBackground(m.box(BG,10,0));image.setClipToOutline(true);
  m.add(holder,image,width,height,0);
  String percent=String.format(Locale.US,"%.1f%%",check.margin*100);
  m.note(p,"أضيق هامش تقديري   "+percent+"   عند   "+time(check.at)+"   ·   "+check.unsafe+" إطار تحت 5%");
  if(!ok&&check.suggested>0){
   m.put(p,m.btn("إصلاح الكادر   ·   "+Math.round(check.suggested*100)+"%",MINT,INK,()->{
    d.dismiss();Scene next=new Scene(m.scene);next.zoom=check.suggested;
    m.apply(next);m.setFrame(format,true);show(next,format,exporting,fps,length,scan);
   }),47);m.gap(p,7);
  }
  if(exporting){
   m.put(p,m.btn(ok?"اختيار مكان الحفظ":"متابعة بالقصّ الحالي",ok?MINT:SUB,ok?INK:PEACH,()->{
    d.dismiss();m.pickDestination();
   }),47);m.gap(p,7);
  }
  m.put(p,m.btn("المعاينة عند  "+time(check.at),SUB,CYAN,()->{d.dismiss();m.setFrame(format,true);m.jump(check.at);}),46);
  m.note(p,"الخط كيبين 5% من كل حافة. فاللقطة القريبة كنراجع الرأس فقط. خلفية المحرّر ما كتدخلش فـ PNG.");
 }
}
