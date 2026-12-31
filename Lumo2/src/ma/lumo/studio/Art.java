package ma.lumo.studio;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import static java.lang.Math.*;

class Art extends Activity {
 static final int BG=0xff0d0f16,PANEL=0xff191c27,SUB=0xff232737,EDGE=0xff323649,
  MINT=0xffa6f696,VIOLET=0xffb5a3ff,INK=0xff11201c,TXT=0xfff6f7fc,FAINT=0xffa6aec5,PEACH=0xffffc183,CYAN=0xff83dff3;
 static final int C=Gravity.CENTER,L=Gravity.LEFT|Gravity.CENTER_VERTICAL,R=Gravity.RIGHT|Gravity.CENTER_VERTICAL,W=-2,F=-1;
 int dp(float v){return Math.round(getResources().getDisplayMetrics().density*v);}
 int dim(int x){return x<0?x:dp(x);}
 GradientDrawable box(int color,int r,int border){
  GradientDrawable b=new GradientDrawable();b.setColor(color);b.setCornerRadius(dp(r));if(border!=0)b.setStroke(dp(.8f),border);return b;
 }
 void tap(View v,int color,int radius,Runnable task){
  v.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x3066a5a7),box(color,radius,0),box(0xff000000,radius,0)));
  v.setOnClickListener(x->task.run());v.setFocusable(true);
 }
 LinearLayout row(){LinearLayout a=new LinearLayout(this);a.setOrientation(LinearLayout.HORIZONTAL);a.setGravity(C);a.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);return a;}
 LinearLayout col(){LinearLayout a=row();a.setOrientation(LinearLayout.VERTICAL);a.setGravity(Gravity.TOP);return a;}
 void add(LinearLayout p,View v,int w,int h,float wt){p.addView(v,new LinearLayout.LayoutParams(dim(w),dim(h),wt));}
 void put(LinearLayout p,View v,int h){add(p,v,F,h,0);}
 void fill(LinearLayout p,View v){add(p,v,0,F,1);}
 void gap(LinearLayout p,int n){add(p,new Space(this),n,n,0);}
 void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
 TextView txt(String s,int sp,int color,boolean bold,int gravity){
  TextView t=new TextView(this);t.setTextColor(color);t.setText(s);t.setGravity(gravity);t.setTextSize(sp);t.setIncludeFontPadding(false);t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",0));t.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);return t;
 }
 TextView btn(String s,int back,int fore,Runnable task){
  TextView t=txt(s,14,fore,true,C);pad(t,9,6);tap(t,back,14,task);return t;
 }
 void overlay(FrameLayout parent,View child,int w,int h,int gravity,int x,int y){
  FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(dim(w),dim(h),gravity);
  lp.setMargins(dp(x),dp(y),dp(x),dp(y));parent.addView(child,lp);
 }
 static final String[] ICONS={
 "M12 16V3M7 8L12 3L17 8M4 14V19Q4 21 6 21H18Q20 21 20 19V14",
 "M3 10V14M7.5 6V18M12 2V22M16.5 8V16M21 5V19",
 "M2 12Q8 5 10 7L12 8L14 7Q16 5 22 12Q12 24 2 12M3 12Q12 14 21 12",
 "M3 7H10M14 7H21M3 17H14M18 17H21M14 7A2 2 0 1 1 10 7A2 2 0 1 1 14 7M18 17A2 2 0 1 1 14 17A2 2 0 1 1 18 17",
 "M10 4Q10 12 2 13Q10 14 10 22Q11 14 18 13Q11 12 10 4ZM19 2V8M16 5H22",
 "M9 4L4 9L9 14M4 9H14Q21 9 20 15Q20 20 14 20H11",
 "M15 4L20 9L15 14M20 9H10Q3 9 4 15Q4 20 10 20H13",
 "M5 5V19M19 5L9 12L19 19Z","M19 5V19M5 5L15 12L5 19Z","M7 4L20 12L7 20Z","M8 5V19M16 5V19",
 "M3 9V4H9M15 4H21V9M3 15V20H9M15 20H21V15",
 "M4 12H20M12 4V20","M5 5L19 19M19 5L5 19","M4 12L10 18L21 6",
 "M4 12H20M15 7L20 12L15 17","M3 12H21M12 3V21",
 "M3 9Q12 1 21 9M3 15Q12 23 21 15M7 12H17","M10 4H4V10M20 14V20H14M4 4L20 20",
 "M4 9H20L18 21H6ZM8 9V5H16V9M3 9H21M10 12V18M14 12V18",
 "M4 4H20V20H4ZM4 10H20M10 4V20",
 "M4 8L13 8M8 4L4 8L8 12M20 16H11M16 12L20 16L16 20"
 };
 static final String[] SYMBOLS={
 "M6 14L4 10Q3 7 6 8L9 12L6 5Q6 2 8 4L11 9L10 3Q11 1 12 3L14 9L15 5Q16 3 17 6L17 13L19 10Q22 9 21 12L19 17Q17 22 12 21Q8 21 6 14 M3 17Q4 21 7 22 M19 3Q22 5 22 8",
 "M5 8Q5 3 10 3H14Q19 3 19 8V13Q12 21 5 13ZM8 9H9M15 9H16M7 18L12 22L17 18",
 "M2 12H6M4 10L2 12L4 14M22 12H18M20 10L22 12L20 14M6 6Q12 0 18 6V15Q12 23 6 15Z M9 10H10M14 10H15",
 "M2 16L7 18L16 14Q19 13 20 16L12 21L3 20M7 18L6 16Q7 13 12 14M13 2Q13 8 7 8Q13 8 13 13Q13 8 19 8Q13 8 13 2Z",
 "M10 21L4 13Q4 10 7 12L10 14V4Q12 1 13 4V11L19 12Q21 13 20 16L19 21Z",
 "M2 10H5L8 16Q12 20 16 16L19 10H22M7 8Q7 3 12 3Q17 3 17 8Q17 14 12 14Q7 14 7 8M10 8H10.2M14 8H14.2",
 "M9 3Q5 3 5 7Q5 11 9 11Q13 11 13 7Q13 3 9 3M2 20Q4 12 11 14L19 18M20 4V12L17 9M20 12L23 9",
 "M2 12A10 10 0 1 1 22 12A10 10 0 1 1 2 12M8 9H8.4M15.6 9H16M7 14Q12 20 17 14",
 "M3 10Q12 19 21 10M6 13L4 16M12 15V18M18 13L20 16",
 "M2 12A10 10 0 1 1 22 12A10 10 0 1 1 2 12M6 10L10 9M16 9H16.2M8 15Q12 18 16 14",
 "M2 12A10 10 0 1 1 22 12A10 10 0 1 1 2 12M8 8H8.4M15.6 8H16M9 15A3 3 0 1 1 15 15A3 3 0 1 1 9 15",
 "M21 12H3M11 4L3 12L11 20","M3 12H21M13 4L21 12L13 20",
 "M12 3V14M12 19V20M3 6L6 10M21 6L18 10",
 "M2 6L4 16L10 19M22 6L20 16L14 19M12 14L6 8Q5 2 12 5Q19 2 18 8Z",
 "M7 7Q8 2 13 3Q19 4 17 9L12 13V15M12 20V20.3"
 };
 class Icon extends View{
  final Paint p=new Paint(3);int ix,size;Path path;
  Icon(int ix,int size,int color){super(Art.this);this.size=size;p.setColor(color);p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(1.8f);set(ix);}
  void set(int index){ix=index;path=PathParser.createPathFromPathData(index>=30?SYMBOLS[index-30]:ICONS[index]);p.setStyle(ix==9?Paint.Style.FILL:Paint.Style.STROKE);p.setStrokeWidth(ix==10?4:1.8f);invalidate();}
  protected void onDraw(Canvas c){float f=dp(size);c.translate((getWidth()-f)*.5f,(getHeight()-f)*.5f);c.scale(f/24,f/24);c.drawPath(path,p);}
 }
 Icon icon(int ix,String desc,int color,int size,int bg,Runnable task){
  Icon i=new Icon(ix,size,color);i.setContentDescription(desc);tap(i,bg,100,task);return i;
 }
 // All menus share the same window and GL surface, including the live framing controls.
 FrameLayout editor;Sheet activeSheet;
 void setEditor(View root){
  editor=new FrameLayout(this);editor.addView(root,F,F);setContentView(editor);
 }
 class Sheet {
  final FrameLayout shade=new FrameLayout(Art.this);
  final LinearLayout body=col();
  boolean locked;
  Runnable done;
  Sheet(){
   shade.setFocusableInTouchMode(true);shade.setClickable(true);
   shade.setBackgroundColor(0x8002060d);shade.setOnClickListener(v->{if(!locked)dismiss();});
  }
  void dismiss(){
   if(activeSheet!=this)return;
   android.view.inputmethod.InputMethodManager keyboard=(android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);
   if(keyboard!=null&&shade.findFocus() instanceof EditText)keyboard.hideSoftInputFromWindow(shade.getWindowToken(),0);
   editor.removeView(shade);activeSheet=null;
   editor.getChildAt(0).setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
   if(done!=null)done.run();
  }
 }
 Sheet sheet(String title){
  Sheet dialog=new Sheet();
  LinearLayout panel=col();panel.setBackground(box(PANEL,26,EDGE));panel.setPadding(dp(18),dp(12),dp(18),dp(20));panel.setClickable(true);
  LinearLayout bar=row();add(bar,icon(13,"إغلاق",TXT,18,SUB,dialog::dismiss),38,38,0);fill(bar,txt(title,19,TXT,true,R));put(panel,bar,48);gap(panel,8);
  ScrollView sc=new ScrollView(this);sc.setVerticalScrollBarEnabled(false);sc.addView(dialog.body);put(panel,sc,W);
  FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(F,W,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
  lp.topMargin=dp(10);dialog.shade.addView(panel,lp);return dialog;
 }
 LinearLayout body(Sheet d){return d.body;}
 void closeSheet(){if(activeSheet!=null&&!activeSheet.locked)activeSheet.dismiss();}
 void open(Sheet d){
  closeSheet();if(activeSheet!=null)return;activeSheet=d;
  View root=editor.getChildAt(0);root.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
  d.shade.setPadding(0,root.getPaddingTop(),0,root.getPaddingBottom());
  editor.addView(d.shade,F,F);d.shade.requestFocus();
 }
 @Override public void onBackPressed(){if(activeSheet!=null)closeSheet();else super.onBackPressed();}
 CheckBox check(LinearLayout p,String label){
  CheckBox b=new CheckBox(this);b.setText(label);b.setTextColor(TXT);b.setTextSize(14);
  b.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);b.setButtonTintList(android.content.res.ColorStateList.valueOf(MINT));
  b.setMinHeight(dp(46));put(p,b,W);return b;
 }
 void note(LinearLayout p,String text){TextView t=txt(text,13,FAINT,false,R);t.setLineSpacing(dp(2),1);pad(t,0,6);put(p,t,W);}
 void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
 static String time(int ms){return String.format(Locale.US,"%02d:%02d.%02d",ms/60000,ms/1000%60,ms/10%100);}
}

class PathParser {
 static Path createPathFromPathData(String input){
  Path p=new Path(); float x=0,y=0;
  String[] tokens=input.replaceAll("([MLHVQZA])"," $1 ").trim().split(" +");
  for(int i=0;i<tokens.length;){
   String op=tokens[i++];
   switch(op){
    case "M":p.moveTo(x=Float.parseFloat(tokens[i++]),y=Float.parseFloat(tokens[i++]));break;
    case "L":p.lineTo(x=Float.parseFloat(tokens[i++]),y=Float.parseFloat(tokens[i++]));break;
    case "V":p.lineTo(x,y=Float.parseFloat(tokens[i++]));break;
    case "H":p.lineTo(x=Float.parseFloat(tokens[i++]),y);break;
    case "Q":p.quadTo(Float.parseFloat(tokens[i++]),Float.parseFloat(tokens[i++]),x=Float.parseFloat(tokens[i++]),y=Float.parseFloat(tokens[i++]));break;
    case "Z":p.close();break;
    case "A":float r=Float.parseFloat(tokens[i++]);i+=4;float w=Float.parseFloat(tokens[i++]);i++;
       p.arcTo(min(x,w),y-r,max(x,w),y+r,x<w?180:0,180,false);x=w;break;
   }
  }
  return p;
 }
}
