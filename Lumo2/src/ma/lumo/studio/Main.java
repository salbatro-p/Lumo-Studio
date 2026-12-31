package ma.lumo.studio;

import android.app.*;
import android.os.*;
import android.content.*;
import android.net.Uri;
import android.opengl.GLSurfaceView;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.database.Cursor;
import android.provider.OpenableColumns;
import android.widget.*;
import android.view.*;
import android.graphics.*;
import android.text.TextUtils;import android.text.InputType;import android.text.InputFilter;
import android.util.Log;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;
import static java.lang.Math.*;

/** One non-destructive timeline. The GL renderer sees only published snapshots. */
public final class Main extends Art implements GLSurfaceView.Renderer {
 static final ExecutorService work=Executors.newSingleThreadExecutor();
 final ArrayDeque<Scene> past=new ArrayDeque<>(),future=new ArrayDeque<>();
 final Stage stage=new Stage();final Voice.Mouth probe=new Voice.Mouth();
 volatile Scene scene;volatile int ms;int sw,sh;
 GLSurfaceView gl;AudioTrack sound;
 ProjectStore projects;Project project;ProjectPanel library;LipPanel lip;FramePanel frames;Uri pendingAudio;
 boolean playing,busy=true,away,expanded;
 Wave wave;TextView clock,total,filename,shape,mode,motion,magnify;
 Icon play,back,forward,expand;
 LinearLayout actions,tabs;View strip;
 volatile int format=0;int scale=1,fps=30,limit,loopFrom=-1,loopTo;Movie movie;
 static final int AUDIO=11, PLAN=12, VIDEO=13;
 static final int[] accents={MINT,CYAN,PEACH,VIOLET};
 static final String EXAMPLE="{\"version\":1,\"cues\":[{\"at\":0,\"action\":\"wave\",\"duration\":1750},{\"at\":250,\"action\":\"smile\",\"duration\":1400}]}";
 public void onCreate(Bundle bundle){
  super.onCreate(bundle);
  projects=new ProjectStore(this);library=new ProjectPanel(this);lip=new LipPanel(this);frames=new FramePanel(this);ui();
  if(bundle!=null){output=bundle.getInt("output",1);chroma=bundle.getInt("chroma",2);pending=bundle.getString("pending","");fullHD=bundle.getBoolean("hd");limit=bundle.getInt("limit");fps=bundle.getInt("fps",30);}
  load(true,projects::start);
 }
 protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putInt("output",output);b.putInt("chroma",chroma);if(pending.length()<50000)b.putString("pending",pending);b.putBoolean("hd",fullHD);b.putInt("limit",limit);b.putInt("fps",fps);}
 public void onSurfaceCreated(GL10 g,EGLConfig c){stage.init(getAssets());}
 public void onSurfaceChanged(GL10 g,int w,int h){sw=w;sh=h;}
 public void onDrawFrame(GL10 g){Scene s=scene;int p=ms;if(s!=null&&sh>0){
   int w=sw,h=sh;
   if(exact){
    int[] dim=dims[format];float r=dim[0]/(float)dim[1];w=min(sw,round(sh*r));h=min(sh,round(sw/r));
   }
   stage.left=(sw-w)/2;stage.bottom=(sh-h)/2;stage.render(s,p,p/1000f,w,h);
  }}
 protected void onPause(){away=true;stop();save();gl.onPause();super.onPause();}
 protected void onResume(){super.onResume();away=false;gl.onResume();gl.requestRender();}
 protected void onDestroy(){frames.cancel();disconnect();if(movie!=null)movie.cancel=true;releaseTrack();reader.shutdownNow();work.execute(projects::close);super.onDestroy();}
 void ui(){
  LinearLayout root=col();root.setBackgroundColor(BG);root.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
  int px=dp(14);root.setPadding(px,0,px,0);
  if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,i)->{
   v.setPadding(px+i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),px+i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
  LinearLayout header=row();put(root,header,58);
  ImageView logo=new ImageView(this);logo.setImageResource(getApplicationInfo().icon);logo.setContentDescription("طريقة الاستعمال");logo.setOnClickListener(v->help());add(header,logo,34,34,0);gap(header,9);
  TextView brand=txt("LUMO",20,TXT,true,L);brand.setLetterSpacing(.06f);add(header,brand,W,40,0);gap(header,6);
  brand.setOnClickListener(v->help());
  LinearLayout shelf=row();tap(shelf,SUB,14,()->{if(!busy)library.open();else toast(unavailable());});
  add(shelf,new Icon(20,17,MINT),20,28,0);gap(shelf,5);add(shelf,txt("مشاريعي",14,TXT,true,C),W,32,0);
  add(header,shelf,0,37,1);gap(header,8);
  LinearLayout export=row();tap(export,MINT,14,()->{if(readyForTap())exportSheet();});
  add(export,new Icon(0,18,INK),22,30,0);gap(export,5);add(export,txt("تصدير",14,INK,true,C),W,30,0);add(header,export,94,37,0);
  FrameLayout screen=new FrameLayout(this);screen.setBackground(box(PANEL,23,0));screen.setClipToOutline(true);add(root,screen,F,0,1);
  gl=new GLSurfaceView(this);gl.setEGLContextClientVersion(2);gl.setPreserveEGLContextOnPause(true);
  gl.setRenderer(this);gl.setRenderMode(GLSurfaceView.RENDERMODE_WHEN_DIRTY);overlay(screen,gl,F,F,C,0,0);
  gl.setOnClickListener(v->toggle());gl.setContentDescription("معاينة ثلاثية الأبعاد");
  // A mask also rounds the corners on Android versions where a SurfaceView bypasses clipping.
  View mask=new View(this){protected void onDraw(Canvas c){
   Path p=new Path();p.addRect(0,0,getWidth(),getHeight(),Path.Direction.CW);p.addRoundRect(0,0,getWidth(),getHeight(),dp(22),dp(22),Path.Direction.CCW);
   Paint a=new Paint(3);a.setColor(BG);c.drawPath(p,a);}};
  overlay(screen,mask,F,F,C,0,0);
  int shade=0x99101322;
  actorTag=txt("LUMO  ⇄",13,MINT,true,C);tap(actorTag,0xc4161926,15,()->{if(readyForTap())people();});
  actorTag.setOnLongClickListener(v->{if(readyForTap())swapActor(!scene.snow);return true;});
  overlay(screen,actorTag,90,39,Gravity.TOP|Gravity.LEFT,10,10);
  overlay(screen,icon(3,"ضبط الكاميرا",TXT,20,0xc4161926,()->{if(readyForTap())camera();}),39,39,Gravity.RIGHT|Gravity.TOP,10,10);
  TextView bg=themeTag=txt("الخلفية",13,TXT,true,C);
  tap(bg,0xc4161926,15,()->{if(readyForTap())background();});
  FrameLayout.LayoutParams bgPos=new FrameLayout.LayoutParams(dp(82),dp(39),Gravity.TOP|Gravity.RIGHT);
  bgPos.rightMargin=dp(55);bgPos.topMargin=dp(10);screen.addView(bg,bgPos);
  linkTag=txt("●  ربط مباشر  ×",12,MINT,true,C);tap(linkTag,0xe1152031,13,this::disconnect);linkTag.setVisibility(View.GONE);
  overlay(screen,linkTag,112,33,Gravity.LEFT|Gravity.TOP,10,55);
  ratioTag=txt(exact?ratios[format]:"الكادر",12,exact?MINT:TXT,true,C);tap(ratioTag,0xc4161926,12,()->{if(readyForTap())framing();});
  FrameLayout.LayoutParams framePos=new FrameLayout.LayoutParams(dp(61),dp(37),Gravity.BOTTOM|Gravity.RIGHT);framePos.bottomMargin=dp(12);framePos.rightMargin=dp(57);screen.addView(ratioTag,framePos);
  expand=icon(11,"توسيع المعاينة",TXT,18,shade,this::togglePreview);
  overlay(screen,expand,39,39,Gravity.BOTTOM|Gravity.RIGHT,11,11);
  LinearLayout hud=row();tap(hud,shade,12,()->{if(readyForTap())mouthFromHUD();});pad(hud,9,2);
  add(hud,new Icon(2,17,CYAN),19,22,0);gap(hud,5);shape=txt("…",12,TXT,true,L);add(hud,shape,W,24,0);
  motion=txt("",12,VIOLET,true,R);motion.setPadding(dp(6),0,0,0);add(hud,motion,W,24,0);overlay(screen,hud,W,30,Gravity.LEFT|Gravity.BOTTOM,12,12);
  gap(root,10);
  LinearLayout timeline=col();timeline.setBackground(box(PANEL,19,0));pad(timeline,10,6);put(root,timeline,146);
  LinearLayout track=row();put(timeline,track,36);
  add(track,icon(1,"المسار الصوتي",MINT,20,0,()->{if(readyForTap())audio();}),32,36,0);gap(track,4);
  filename=txt("تحليل النطق…",14,TXT,true,L);filename.setSingleLine();filename.setEllipsize(TextUtils.TruncateAt.END);fill(track,filename);
  filename.setOnClickListener(v->{if(!busy&&scene==null)load(true,projects::start);else if(readyForTap())audio();});
  mode=txt("",11,FAINT,false,C);mode.setOnClickListener(v->{if(readyForTap())lips();});add(track,mode,W,34,0);gap(track,7);
  magnify=txt("1×",12,CYAN,true,C);tap(magnify,SUB,9,()->{scale=scale==1?4:scale==4?16:scale==16?64:1;magnify.setText(scale+"×");wave.invalidate();});
  add(track,magnify,41,29,0);
  wave=new Wave();put(timeline,wave,65);
  LinearLayout timebar=row();put(timeline,timebar,31);
  clock=txt("00:00.00",12,MINT,true,L);total=txt("00:00.00",12,FAINT,false,R);
  clock.setTypeface(Typeface.MONOSPACE);total.setTypeface(Typeface.MONOSPACE);
  fill(timebar,clock);TextView seek=txt("اسحب للتنقّل",11,FAINT,false,C);add(timebar,seek,W,F,0);fill(timebar,total);
  actions=row();put(root,actions,66);
  back=icon(5,"تراجع",TXT,21,0,()->history(false));forward=icon(6,"إعادة",TXT,21,0,()->history(true));
  add(actions,back,42,46,0);fill(actions,new Space(this));
  Icon prev=icon(7,"رجوع 33 ms",TXT,22,0,()->jump(ms-33));prev.setOnLongClickListener(v->{jump(0);return true;});
  add(actions,prev,52,46,0);gap(actions,8);play=icon(9,"تشغيل",INK,27,MINT,this::toggle);add(actions,play,54,54,0);gap(actions,8);
  Icon next=icon(8,"تقدم 33 ms",TXT,22,0,()->jump(ms+33));next.setOnLongClickListener(v->{if(readyForTap())jump(scene.voice.duration);return true;});
  add(actions,next,52,46,0);fill(actions,new Space(this));add(actions,forward,42,46,0);
  put(root,lip.strip,106);
  LinearLayout library=col();strip=library;put(root,library,106);
  LinearLayout title=row();put(library,title,32);
  TextView edit=txt("تعديل المسار",13,MINT,true,L);tap(edit,0,9,()->{if(readyForTap())sequence();});add(title,edit,W,F,0);
  fill(title,txt("أضف حركة",16,TXT,true,R));
  HorizontalScrollView dock=new HorizontalScrollView(this);dock.setHorizontalScrollBarEnabled(false);dock.setOverScrollMode(View.OVER_SCROLL_NEVER);
  LinearLayout cards=row();dock.addView(cards);put(library,dock,69);
  for(int i:new int[]{0,7,1,4,3,9,14,15,2,10,11,12,5,6,8,13}){
   LinearLayout card=col();card.setGravity(C);tap(card,PANEL,15,()->insert(i));add(card,new Icon(i+30,24,accents[i%4]),31,32,0);
   add(card,txt(Scene.AR[i],12,TXT,false,C),W,22,0);add(cards,card,70,63,0);gap(cards,7);
  }
  gap(root,7);tabs=row();tabs.setBackground(box(PANEL,20,0));put(root,tabs,66);
  tool("المساعد",4,VIOLET,()->assistant(""));tool("الحركات",17,TXT,this::sequence);
  tool("الشفاه",2,TXT,this::lips);tool("الصوت",1,TXT,this::audio);gap(root,9);
  setEditor(root);refresh();
 }
 void togglePreview(){
  expanded=!expanded;
  int visibility=expanded?View.GONE:View.VISIBLE;
  (lip.active()?lip.strip:strip).setVisibility(visibility);
  tabs.setVisibility(visibility);
  expand.set(expanded?18:11);
  expand.setContentDescription(expanded?"إظهار أدوات التعديل":"توسيع المعاينة");
 }
 @Override public void onBackPressed(){
  if(activeSheet==null&&expanded)togglePreview();
  else if(activeSheet==null&&lip.active()){stop();lip.leave();}
  else super.onBackPressed();
 }
 void tool(String label,int ix,int color,Runnable run){
  LinearLayout cell=col();cell.setGravity(C);tap(cell,0,17,()->{if(readyForTap())run.run();});
  add(cell,new Icon(ix,23,color),34,30,0);add(cell,txt(label,13,color,true,C),W,23,0);fill(tabs,cell);
 }
 boolean ready(){return scene!=null&&!busy;}
 boolean readyForTap(){
  if(ready())return true;
  toast(unavailable());
  return false;
 }
 String unavailable(){
  if(movie!=null)return "انتظر حتى ينتهي التصدير";
  return busy?"انتظر حتى يكتمل فتح المشروع وتحليل الصوت":"عاود فتح المشروع من مشاريعي";
 }
 String historyHint(boolean redo){
  if(!ready())return unavailable();
  if(redo)return future.isEmpty()?"ما كاين حتى تعديل باش تعاودو":"إعادة";
  return past.isEmpty()?"ما كاين حتى تعديل باش ترجع فيه":"تراجع";
 }
 void refreshActions(){
  back.setAlpha(ready()&&!past.isEmpty()?1:.26f);
  forward.setAlpha(ready()&&!future.isEmpty()?1:.26f);
  back.setContentDescription(historyHint(false));
  forward.setContentDescription(historyHint(true));
  play.setAlpha(ready()?1:.5f);
  if(!ready())play.setContentDescription(unavailable());
  else if(!playing&&!resetting)play.setContentDescription(ms>=scene.voice.duration?"إعادة التشغيل":"تشغيل");
 }
 void refresh(){
  refreshActions();
  if(scene==null)return;
  actorTag.setContentDescription("تبديل الشخصية • "+scene.actor());actorTag.setText(scene.actor()+"  ⇄");themeTag.setText("●  "+themes[scene.theme]);themeTag.setTextColor(colors[scene.theme]);
  filename.setText(project.title);total.setText(time(scene.voice.duration));mode.setText(scene.method);show(ms);
 }
 void show(int pos){
  Scene s=scene;ms=min(max(pos,0),s.voice.duration);s.voice.sample(ms,s,probe);
  String a="";for(Scene.Cue c:s.cues)if(c.move>=0&&ms>=c.at&&ms<c.at+c.length)a=c.name();
  motion.setText(a);shape.setText(probe.silence?"سكون":Voice.SHAPES[probe.shape]);clock.setText(time(ms));wave.invalidate();gl.requestRender();
 }
 class Wave extends View{
  final Paint p=new Paint(3);int start,span;boolean dragging;
  Wave(){super(Main.this);setContentDescription("الموجة الصوتية. اسحب لتغيير موضع المؤشر");}
  int visibleShape(int t){
   Scene s=scene;Voice v=s.voice;
   if(t>=v.duration||v.silent(v.index(t),s.gate))return 0;
   Scene.Cue manual=s.manualAt(t);if(manual!=null)return manual.shape;
   int look=t+s.lead;return look<0||look>=v.duration||v.silent(v.index(look),s.gate)?0:v.shape(v.index(look),s);
  }
  protected void onDraw(Canvas canvas){
   if(scene==null)return;
   int w=getWidth()-dp(12),h=getHeight();canvas.translate(dp(6),0);Voice v=scene.voice;
   if(!dragging){span=max(1,v.duration/scale);start=max(0,min(ms-span/2,v.duration-span));}
   float k=w/(float)span;float mid=h*.42f;
   boolean detailed=scale>1&&span<=3500;
   if(detailed){
    float height=h*.24f;
    p.setTextSize(dp(9));p.setTextAlign(Paint.Align.CENTER);
    for(int startT=start;startT<start+span;){
     int endT=startT+10;int id=visibleShape(startT);
     while(endT<start+span&&visibleShape(endT)==id)endT+=10;
     float x1=(startT-start)*k,x2=min(w,(endT-start)*k);
     p.setColor(id==0?0xff292b3d:id==6?0x9950936b:id<=5?0x805783bb:0x805f5186);
     canvas.drawRoundRect(x1,0,x2-1,height,dp(3),dp(3),p);
     String code=Voice.SHAPES[id];p.setColor(TXT);
     if(id!=0&&x2-x1>p.measureText(code)+dp(3))canvas.drawText(code,(x1+x2)*.5f,height*.72f,p);
     startT=endT;
    }
    mid=h*.52f;
   }
   int step=dp(3.4f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(dp(2));
   for(int x=0;x<=w;x+=step){
    int t=start+(int)(x/k);float q=0;int samples=0;
    for(int j=v.index(t);j<=v.index(t+(int)(step/k));j++){q+=v.peak[j]*v.peak[j];samples++;}
    float r=dp(.7f)+min(1,(float)pow(q/max(1,samples),.31)*1.12f)*h*(detailed?.223f:.33f);
    p.setColor(t<=ms?MINT:0xff786fa6);canvas.drawLine(x,mid-r,x,mid+r,p);
   }
   for(Scene.Cue c:scene.cues){
    float l=max(0,(c.at-start)*k),r=min(w,(c.at+c.length-start)*k);if(r<=l)continue;
    p.setColor(c.locked?PEACH:c.move<0?CYAN:accents[c.move%4]);float y=h*(c.move<0?.96f:.85f);
    canvas.drawRoundRect(l,y-dp(2),max(l+dp(1),r-1),y+dp(2),dp(2),dp(2),p);
   }
   lip.draw(canvas,p,start,span,w,h);
   p.setColor(TXT);float head=(ms-start)*k;canvas.drawLine(head,dp(4),head,h-dp(3),p);canvas.drawCircle(head,dp(5),dp(4),p);
  }
  public boolean onTouchEvent(MotionEvent e){
   if(!ready())return false;
   if(e.getAction()==0){stop();dragging=true;getParent().requestDisallowInterceptTouchEvent(true);}
   if(e.getAction()!=3)show(start+round(span*Voice.clamp((e.getX()-dp(6))/(getWidth()-dp(12)))));
   if(e.getAction()==1||e.getAction()==3){dragging=false;invalidate();save();}return true;
  }
 }

 // Static AudioTrack playback can finish without PLAYSTATE_STOPPED. Treat the
 // sample cursor as authoritative and discard a drained track before replay.
 int playbackEpoch;
 PlaybackClock playback;
 AudioFocusRequest audioFocus;
 boolean resetting,recovered;
 int frameAt(int t){return min(scene.voice.pcm.length-1,(int)(t*(long)Voice.SR/1000));}
 final Runnable tick=new Runnable(){public void run(){
  if(!playing||sound==null)return;
  PlaybackClock.Step step;
  try{
   step=playback.update(sound.getPlaybackHeadPosition(),SystemClock.elapsedRealtime());
   if(step==PlaybackClock.Step.STALLED||
      (step==PlaybackClock.Step.PLAYING&&sound.getPlayState()!=AudioTrack.PLAYSTATE_PLAYING)){
    recover();return;
   }
  }catch(IllegalStateException e){recover();return;}
  if(step==PlaybackClock.Step.FINISHED){
   if(loopFrom>=0){
    int start=loopFrom,to=loopTo;
    playing=false;
    try{sound.stop();if(sound.reloadStaticData()!=AudioTrack.SUCCESS)releaseTrack();}catch(IllegalStateException e){releaseTrack();}
    loopFrom=start;loopTo=to;show(start);startAudio();return;
   }
   show(scene.voice.duration);stop();releaseTrack();
   play.setContentDescription("إعادة التشغيل");return;
  }
  int pos=playback.positionMs();if(ms!=pos)show(pos);gl.postOnAnimation(this);
 }};
 void releaseTrack(){
  if(sound==null)return;
  try{sound.stop();}catch(IllegalStateException ignored){}
  sound.release();sound=null;
 }
 void recover(){
  playing=false;gl.removeCallbacks(tick);releaseTrack();
  if(!recovered){recovered=true;startAudio();}
  else{stop();toast("تعذّر تشغيل الصوت. اضغط تشغيل للمحاولة مجدداً");}
 }
 // One focus request covers preparation, retries and loops. A late callback from
 // a cancelled request must not pause a subsequent play, even on the same clip.
 boolean requestPlaybackFocus(){
  int epoch=++playbackEpoch;
  AudioFocusRequest request=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
   .setAudioAttributes(Sound.speech()).setWillPauseWhenDucked(true)
   .setOnAudioFocusChangeListener(change->{
    if(change<0&&epoch==playbackEpoch){
     stop();
     toast("توقف الصوت مؤقتاً. اضغط تشغيل للمتابعة");
    }
   }).build();
  AudioManager manager=getSystemService(AudioManager.class);
  if(manager.requestAudioFocus(request)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED)return false;
  audioFocus=request;
  return true;
 }
 void stop(){
  playbackEpoch++;resetting=false;loopFrom=-1;gl.removeCallbacks(tick);
  if(playing&&sound!=null)try{sound.pause();}catch(IllegalStateException e){releaseTrack();}
  if(audioFocus!=null){
   getSystemService(AudioManager.class).abandonAudioFocusRequest(audioFocus);
   audioFocus=null;
  }
  if(playing)save();
  playing=false;play.set(9);play.setContentDescription("تشغيل");gl.setKeepScreenOn(false);
 }
 void isolate(int focus){
  stop();int duration=scene.voice.duration;loopFrom=LipReview.start(duration,focus);loopTo=min(duration,loopFrom+LipReview.WINDOW);
  scale=duration>50000?64:duration>12000?16:4;magnify.setText(scale+"×");show(loopFrom);toggle();if(!lip.active())toast("تكرار المقطع. اضغط على توقيف للرجوع");
 }
 void jump(int pos){if(readyForTap()){stop();show(pos);save();}}
 void toggle(){
  if(away||!readyForTap())return;if(playing||resetting){stop();return;}
  if(!requestPlaybackFocus()){
   stop();toast("الصوت مشغول حالياً. جرّب التشغيل من بعد");return;
  }
  if(lip.active())lip.resume();
  else if(ms>=scene.voice.duration-5)show(0);
  recovered=false;startAudio();
 }
 void startAudio(){
  if(sound==null){
   resetting=true;int epoch=playbackEpoch;Voice v=scene.voice;
   play.set(10);play.setContentDescription("إلغاء إعادة التشغيل");
   work.execute(()->{
    try{
     AudioTrack fresh=Sound.make(v);
     runOnUiThread(()->{
      if(isDestroyed()||epoch!=playbackEpoch||away||!ready()||scene.voice!=v){fresh.release();return;}
      resetting=false;sound=fresh;startAudio();
     });
    }catch(Exception e){runOnUiThread(()->{if(epoch==playbackEpoch&&!isDestroyed()){stop();toast("تعذّر تحضير الصوت");}});}
   });
   return;
  }
  try{
   if(sound.getPlayState()!=AudioTrack.PLAYSTATE_STOPPED){
    sound.stop();
    if(sound.reloadStaticData()!=AudioTrack.SUCCESS)throw new IllegalStateException();
   }
   int startSample=frameAt(ms);
   if(sound.setPlaybackHeadPosition(startSample)!=AudioTrack.SUCCESS)throw new IllegalStateException();
   int headOrigin=sound.getPlaybackHeadPosition();
   int end=loopFrom>=0?frameAt(loopTo):scene.voice.pcm.length;
   sound.play();playing=true;
   playback=new PlaybackClock(startSample,end,headOrigin,SystemClock.elapsedRealtime());
   play.set(10);play.setContentDescription("توقيف");gl.setKeepScreenOn(true);gl.removeCallbacks(tick);gl.postOnAnimation(tick);
  }catch(IllegalStateException e){recover();}
 }

 void apply(Scene next){
  if(!ready())return;
  lip.leave();
  if(past.size()>=50)past.removeFirst();past.addLast(scene);future.clear();scene=next;refresh();save();
 }
 void history(boolean redo){
  ArrayDeque<Scene> src=redo?future:past;
  if(!ready()||src.isEmpty()){toast(historyHint(redo));return;}
  stop();lip.leave();(redo?past:future).addLast(scene);scene=src.removeLast();refresh();save();
 }
 void insert(int i){
  if(!readyForTap())return;
  if(ms>=scene.voice.duration-30)jump(0);
  try{Scene a=new Scene(scene);a.add(new Scene.Cue(ms,Scene.duration(i),i,-1,1));apply(a);if(!playing)toggle();}
  catch(Exception e){problem(e);}
 }
 Project snapshot(){
  return new Project(project.id,project.recording,project.title,scene,ms,format,exact);
 }
 void save(){
  if(!ready())return;
  Project state=snapshot();
  work.execute(()->{try{projects.save(state);}catch(Exception e){
   Log.w("Lumo","project save",e);
   runOnUiThread(()->{if(!isDestroyed())toast("ما تحفّظش آخر تعديل. تأكّد من المساحة وعاود المحاولة");});
  }});
 }
 void rename(String title){
  project=new Project(project.id,project.recording,title,scene,ms,format,exact);
  filename.setText(project.title);save();
 }
 void problem(Exception e){
  Log.w("Lumo","operation",e);
  toast(explanation(e));
 }
 String explanation(Exception e){
  if(e instanceof NumberFormatException)return "راجع التوقيت والأرقام فالأمر";
  return e instanceof IllegalArgumentException&&e.getMessage()!=null?e.getMessage():e instanceof JSONException?"راجع تنسيق JSON والحقول المطلوبة":"تعذّرت قراءة الملف. جرّب صيغة أخرى";
 }
 String filename(Uri uri){
  try(Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
   if(c!=null&&c.moveToFirst()&&c.getString(0)!=null)return c.getString(0);
  }catch(Exception ignored){}return "مسار صوتي";
 }
 interface Source {Project read()throws Exception;}
 void lesson(boolean raw){
  load(false,()->{
   Scene next=raw?new Scene(Sound.analyze(this,Sound.fromBytes(Sound.read(getAssets().open("burak.pcm"),Voice.SR*180))),"Burak  ·  Auto"):Sound.demo(this);
   next.language="tr";
   return new Project(0,raw?Project.NEW:Project.DEMO,next.name,next,0,0,false);
  });
 }
 void resumeCommand(){
  if(!pending.isEmpty()){String text=pending;pending="";assistant(text);}
 }
 void load(boolean initial,Source source){load(initial,source,null);}
 void load(boolean initial,Source source,Scene transfer){
  stop();lip.leave();
  Project previous=scene==null?null:snapshot();
  busy=true;filename.setText("فتح المشروع…");refreshActions();
  work.execute(()->{
   AudioTrack track=null;
   boolean writing=true;
   try{
    if(previous!=null)projects.save(previous);
    writing=false;
    Project draft=source.read();
    track=Sound.make(draft.scene.voice);
    writing=true;
    Project next=initial&&draft.id!=Project.NEW?draft:projects.activate(draft);
    AudioTrack prepared=track;
    runOnUiThread(()->{
     if(isDestroyed()){prepared.release();return;}
     disconnect();releaseTrack();sound=prepared;project=next;scene=next.scene;ms=next.position;
     format=next.ratio;exact=next.exact;frameLabel();
     busy=false;past.clear();future.clear();
     if(!initial)limit=0;
     scale=1;magnify.setText("1×");refresh();
     if(initial)handle(getIntent());
     if(pendingAudio!=null){Uri uri=pendingAudio;pendingAudio=null;library.choose(uri);}
     else if(transfer!=null&&transfer.lockCount()>0)lip.transfer(transfer);
     else if(!initial)resumeCommand();
    });
   }catch(Exception e){
    if(track!=null)track.release();
    boolean failedWrite=writing;
    runOnUiThread(()->{
     if(isDestroyed())return;
     busy=false;refresh();
     if(scene==null)filename.setText("تعذّر الفتح · اضغط لإعادة المحاولة");
     if(failedWrite||e instanceof android.database.sqlite.SQLiteFullException)
      toast("ما تحفّظش المشروع. تأكّد من المساحة وعاود المحاولة");
     else if(scene==null)toast("تعذّر استرجاع المشروع. تقدر تعاود المحاولة أو تفتح مشاريعي");
     else problem(e);
     if(scene!=null)resumeCommand();
    });
   }
  });
 }
 void picker(int code){
  Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
  i.putExtra(Intent.EXTRA_MIME_TYPES,code==AUDIO?new String[]{"audio/*","video/*","application/ogg"}:new String[]{"application/json","text/*","application/octet-stream"});
  try{startActivityForResult(i,code);}catch(Exception e){toast("تحتاج إلى تطبيق الملفات");if(!pending.isEmpty()){String raw=pending;pending="";assistant(raw);}}
 }
 protected void onActivityResult(int request,int result,Intent data){
  super.onActivityResult(request,result,data);if(result!=RESULT_OK||data==null||data.getData()==null){
   if(request==AUDIO&&!pending.isEmpty()){String text=pending;pending="";assistant(text);}return;
  }
  Uri uri=data.getData();if(!"content".equals(uri.getScheme()))return;
  if(request==AUDIO&&scene==null){pendingAudio=uri;return;}
  if(busy)return;
  if(request==BRIDGE)connect(uri);else if(request==AUDIO)library.choose(uri);else if(request==PLAN)readPlan(uri);else if(request==VIDEO)render(uri);
 }
 void audio(){
  stop();Sheet d=sheet("المسار الصوتي");LinearLayout p=body(d);
  note(p,scene.name+"     ·     "+time(scene.voice.duration));
  note(p,"اختَر MP3 بصوت واحد بلا موسيقى، بين 0.2 و90 ثانية. نقدر نستعملو حتى الصوت ديال الفيديو.");
  note(p,"كنحلّلو النطق مباشرة فالهاتف، بلا نص وبلا اختيار لغة. شكل كل حرف تقديري. تقدر تزيد توقيت الحروف من قسم الشفاه.");gap(p,6);put(p,btn("اختيار صوت أو فيديو",MINT,INK,()->{d.dismiss();picker(AUDIO);}),50);gap(p,10);
  put(p,btn("درس Burak بتوقيت الحروف",SUB,TXT,()->{d.dismiss();lesson(false);}),48);
  gap(p,8);put(p,btn("جرّب Burak بالصوت وحده",SUB,CYAN,()->{d.dismiss();lesson(true);}),48);
  note(p,"كل تسجيل أو تجربة للدرس كيتحفظ فمشروع مستقل. رجع لأي حلقة من «مشاريعي».");
  open(d);
 }
 int[] slider(LinearLayout p,String title,int from,int to,int current,String unit){
  int[] value={current};LinearLayout r=row();TextView v=txt(current+" "+unit,14,MINT,true,L);
  v.setTextDirection(View.TEXT_DIRECTION_LTR);fill(r,v);fill(r,txt(title,14,TXT,true,R));put(p,r,29);
  SeekBar b=new SeekBar(this);b.setMax(to-from);b.setProgress(current-from);b.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
  b.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
   public void onStartTrackingTouch(SeekBar x){}public void onStopTrackingTouch(SeekBar x){}
   public void onProgressChanged(SeekBar x,int pos,boolean user){value[0]=from+pos;v.setText(value[0]+" "+unit);}
  });
  put(p,b,38);return value;
 }
 int[] choose(LinearLayout p,String[] labels,int index,int columns){
  return choose(p,labels,index,columns,null);
 }
 int[] choose(LinearLayout p,String[] labels,int index,int columns,java.util.function.IntConsumer changed){
  int[] value={index};TextView[] cells=new TextView[labels.length];LinearLayout bar=null;
  Runnable refresh=()->{for(int i=0;i<cells.length;i++){
   cells[i].setTextColor(i==value[0]?MINT:TXT);cells[i].setBackground(box(i==value[0]?0xff253a31:SUB,12,i==value[0]?MINT:0));}};
  for(int i=0;i<labels.length;i++){
   int f=i;if(i%columns==0){bar=row();put(p,bar,42);}
   else gap(bar,5);
   TextView cell=cells[i]=txt(labels[i],14,TXT,true,C);
   cell.setOnClickListener(a->{value[0]=f;refresh.run();if(changed!=null)changed.accept(f);});fill(bar,cell);
   if(i%columns==columns-1||i==labels.length-1)gap(p,6);
  }
  refresh.run();return value;
 }
 void mouthFromHUD(){stop();mouth();}
 void swapActor(boolean snow){
  if(!ready()||scene.snow==snow)return;
  Scene a=new Scene(scene);a.snow=snow;apply(a);
 }
 void people(){
  stop();Sheet d=sheet("اختيار الشخصية");LinearLayout p=body(d);
  note(p,"نفس الصوت والتوقيت والحركات. اختَر صورة باش تبدّل الشخصية.");
  gap(p,8);LinearLayout pair=row();put(p,pair,194);
  for(int k=0;k<2;k++){
   boolean snow=k==1;boolean on=snow==scene.snow;
   String name=snow?"Snow":"LUMO";
   LinearLayout card=col();tap(card,on?MINT:SUB,18,()->{swapActor(snow);d.dismiss();});
   card.setContentDescription(name+(on?" • الشخصية الحالية":" • اختيار"));card.setSelected(on);
   if(k>0)gap(pair,12);fill(pair,card);
   pad(card,4,4);ImageView img=new ImageView(this);
   try(InputStream in=getAssets().open(snow?"snow_icon.jpg":"lumo_icon.jpg")){img.setImageBitmap(BitmapFactory.decodeStream(in));}catch(Exception e){Log.w("Lumo","icon",e);}
   img.setBackground(box(BG,15,0));img.setClipToOutline(true);img.setScaleType(ImageView.ScaleType.CENTER_CROP);add(card,img,F,0,1);
   LinearLayout label=row();put(card,label,43);pad(label,9,0);
   fill(label,txt(name,18,on?INK:TXT,true,L));
   add(label,new Icon(on?14:21,20,on?INK:FAINT),28,38,0);
  }
  gap(p,8);note(p,"للمقارنة السريعة، ضغط مطوّل على اسم الشخصية فالمحرّر كيبدّلها حتى أثناء التشغيل.");
  gap(p,3);note(p,"Snow من Blender Studio • CC BY 4.0\nنسخة محوّلة للهاتف مع تعديل الخامات والتحريك.");
  put(p,btn("نسخ تنويه Snow للفيديو",SUB,CYAN,()->copy("Snow by Blender Studio • https://studio.blender.org/characters/snow/ • CC BY 4.0 • Mobile adaptation and animation in LUMO Studio • https://creativecommons.org/licenses/by/4.0/")),45);
  open(d);
 }
 static final String[] themes={"مجرّة","غروب","أخضر","بنفسجي"};
 static final int[] colors={0xff96b1fe,0xffffab77,0xff28ea71,0xffe565ff};
 void background(){
  stop();Sheet d=sheet("خلفية المشهد");LinearLayout p=body(d);
  note(p,"اضغط على الخلفية باش تتطبّق فوراً. كيبقى الاختيار محفوظ حتى من بعد ما تبدّل الصوت.");
  for(int i=0;i<themes.length;i++){
   int choice=i;LinearLayout option=row();boolean chosen=scene.theme==i;
   tap(option,chosen?0xff233a32:SUB,14,()->{Scene a=new Scene(scene);a.theme=choice;apply(a);d.dismiss();});
   pad(option,10,5);
   View color=new View(this);android.graphics.drawable.GradientDrawable tile=new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR,i==0?new int[]{0xff182343,0xff4b4f96}:i==1?new int[]{0xff37254b,0xffed8750}:i==2?new int[]{0xff00ff00,0xff00ff00}:new int[]{0xffe600ff,0xffe600ff});tile.setCornerRadius(dp(9));color.setBackground(tile);add(option,color,54,38,0);
   gap(option,12);if(chosen)add(option,new Icon(14,22,MINT),30,42,0);
   fill(option,txt(themes[i]+(i>=2?"   •   كروما":""),16,chosen?MINT:TXT,true,R));put(p,option,59);gap(p,7);
  }
  note(p,"للمونتاج استعمل الأخضر مع Snow والبنفسجي مع LUMO. اختَر PNG وقت التصدير إذا بغيتي خلفية شفافة.");open(d);
 }
 void camera(){
  stop();Sheet d=sheet("الكاميرا والحركة");LinearLayout p=body(d);
  d.shade.setBackgroundColor(0x2502060d);note(p,"اختَر الجسم كامل أو بعّد أكثر حتى 30%. كيتحفظ التغيير عند الإغلاق.");
  Scene original=scene;Scene[] editing={original};
  int[] zoom=slider(p,"تقريب الكاميرا",30,145,round(scene.zoom*100),"%");
  SeekBar control=(SeekBar)p.getChildAt(p.getChildCount()-1);
  TextView value=(TextView)((LinearLayout)p.getChildAt(p.getChildCount()-2)).getChildAt(0);
  control.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
   public void onStartTrackingTouch(SeekBar x){}public void onStopTrackingTouch(SeekBar x){}
   public void onProgressChanged(SeekBar x,int index,boolean user){zoom[0]=index+30;value.setText(zoom[0]+" %");Scene a=new Scene(original);a.zoom=zoom[0]/100f;scene=editing[0]=a;gl.requestRender();}
  });
  note(p,"تفاعل الرأس مع نبرة الصوت");
  int[] auto=choose(p,new String[]{"مفعّل","متوقّف"},scene.auto?0:1,2);
  d.done=()->{
   if(scene!=editing[0])return;
   Scene next=new Scene(original);next.auto=auto[0]==0;next.zoom=zoom[0]/100f;
   scene=original;
   if(Math.abs(original.zoom-next.zoom)>.001f||next.auto!=original.auto)apply(next);else gl.requestRender();
  };
  gap(p,5);LinearLayout r=row();put(p,r,46);fill(r,btn("الجسم كامل",SUB,MINT,()->{control.setProgress(20);d.dismiss();}));gap(r,6);fill(r,btn("100 %",SUB,CYAN,()->control.setProgress(70)));gap(r,8);
  fill(r,btn("تم",MINT,INK,d::dismiss));gap(p,8);
  put(p,btn("اختيار الخلفية",SUB,TXT,()->{d.dismiss();gl.post(this::background);}),46);open(d);
 }
 void setFrame(int ratio,boolean match){
  format=ratio;exact=match;
  frameLabel();save();gl.requestRender();
 }
 void frameLabel(){
  ratioTag.setText(exact?ratios[format]:"الكادر");ratioTag.setTextColor(exact?MINT:TXT);
 }
 void framing(){
  stop();Sheet d=sheet("كادر الفيديو");LinearLayout b=body(d);
  note(b,"اختَر الكادر باش تشوف نفس الجزء اللي غادي يظهر فالفيديو. المساحة السوداء خارج الكادر ما كتخرجش معاه.");
  String[] names={"مربّع   1:1","عمودي   9:16","أفقي   16:9"};
  for(int i=0;i<3;i++){int id=i;put(b,btn(names[i],format==i&&exact?MINT:SUB,format==i&&exact?INK:TXT,()->{setFrame(id,true);d.dismiss();}),46);gap(b,7);}
  put(b,btn("فحص الكادر الحالي",SUB,MINT,()->{d.dismiss();frames.inspect(false);}),47);gap(b,7);
  put(b,btn("ملء مساحة المحرر",SUB,CYAN,()->{setFrame(format,false);d.dismiss();}),46);open(d);
 }
 void help(){
  stop();Sheet d=sheet("LUMO Studio  2.0");LinearLayout p=body(d);
  note(p,"1   من «مشاريعي» فتح حلقة، نسخها أو اختَر تسجيل جديد. بدّل بين LUMO وSnow من اسم الشخصية فوق الصورة.");
  note(p,"2   اضغط على الخلفية لاختيارها مباشرة، أو زر الضبط لاختيار الجسم كامل وتغيير التقريب. الكادر كيبيّن لك حدود الفيديو.");
  note(p,"3   اسحب فوق الموجة. كبّرها باش تشوف أشكال النطق. الضغط المطوّل على سهم الرجوع أو التقدّم كينقلك للبداية أو النهاية.");
  note(p,"4   اختَر الحركات من الشريط أو من المساعد. المزامنة التلقائية كتقدّر شكل الفم ويمكن تصحيحو من الشفاه.");
  note(p,"5   قطع الربط من زر × كيوقف متابعة ملف الأوامر. فالتصدير، اختَر حزمة 3D للمجسّم مع الصوت أو PNG الشفاف للمونتاج.");
  put(p,btn("فتح المساعد",VIOLET,INK,()->{d.dismiss();assistant("");}),47);open(d);
 }
 EditText field(LinearLayout p,String hint,String value,int lines){
  EditText box=new EditText(this);box.setTextColor(TXT);box.setHintTextColor(FAINT);box.setTextSize(14);
  box.setHint(hint);box.setText(value);box.setBackground(box(BG,13,EDGE));pad(box,12,10);
  box.setGravity(Gravity.TOP|Gravity.START);box.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
  box.setMinLines(lines);box.setMaxLines(lines+2);box.setHorizontallyScrolling(false);
  box.setOnTouchListener((v,e)->{v.getParent().requestDisallowInterceptTouchEvent(e.getAction()!=1&&e.getAction()!=3);return false;});
  put(p,box,W);return box;
 }
 void lips(){
  stop();Sheet d=sheet("مزامنة الشفاه");LinearLayout p=body(d);
  note(p,"المصدر الحالي • "+scene.method+"     |     ضبط تلقائي للصمت "+round(scene.voice.base)+" dB");
  put(p,btn("مراجعة المقاطع المشكوك فيها",MINT,INK,()->{d.dismiss();lip.review();}),47);
  gap(p,7);LinearLayout tools=row();put(p,tools,46);
  fill(tools,btn("إعادة التحليل",SUB,TXT,()->{d.dismiss();lip.analyze();}));gap(tools,8);
  fill(tools,btn("أقفال الشفاه   ·   "+scene.lockCount(),SUB,CYAN,()->{d.dismiss();lip.locks();}));gap(p,8);
  int[] offset=slider(p,"تقديم حركة الفم",-300,300,scene.lead,"ms");
  int[] gain=slider(p,"فتحة الفم",35,165,round(scene.gain*100),"%");
  int[] gate=slider(p,"عتبة الصمت",-68,-18,round(scene.gate),"dB");
  note(p,"إلا تحرّك الفم مع الضجيج، طلّع العتبة شوية. التقديم الموجب كيخلّي الفم يسبق الصوت. السكون كيبقى مربوط بالصوت الأصلي.");
  LinearLayout r=row();put(p,r,48);
  fill(r,btn("إعادة الضبط",SUB,TXT,()->{Scene s=new Scene(scene);s.lead=0;s.gate=s.voice.base;s.gain=1;if(!s.script.isEmpty())s.track=s.voice.align(s.script,s.gate);apply(s);d.dismiss();}));
  gap(r,8);fill(r,btn("تطبيق وتجربة",MINT,INK,()->{
   Scene s=new Scene(scene);s.lead=offset[0];s.gain=gain[0]*.01f;s.gate=gate[0];if(!s.script.isEmpty())s.track=s.voice.align(s.script,s.gate);
   apply(s);d.dismiss();toggle();
  }));gap(p,14);
  put(p,btn("تعديل شكل الفم عند  "+time(ms),SUB,CYAN,()->{d.dismiss();mouth();}),47);
  gap(p,8);put(p,btn("كرّر 1.6 ثانية حول المؤشر",SUB,MINT,()->{d.dismiss();isolate(ms);}),47);
  gap(p,8);put(p,btn("إضافة نص مطابق للتسجيل",SUB,TXT,()->{d.dismiss();script();}),47);
  gap(p,8);put(p,btn("استيراد توقيت الحروف أو الكلمات",SUB,VIOLET,()->{d.dismiss();picker(PLAN);}),47);
  note(p,"الأدق هو توقيت الحروف. النص بلا توقيت كيتقارن مع أشكال النطق المقدّرة من الصوت. كل زر كيطبق التعديل ديالو بوحدو.");open(d);
 }
 void script(){
  Sheet d=sheet("النص المنطوق");LinearLayout p=body(d);note(p,"ألصق الكلام بنفس الترتيب. هاد الخيار كيبدّل توقيت الحروف الحالي بتقدير حسب فترات الكلام. خلي الخانة فارغة للرجوع لتحليل الصوت وحده.");
  EditText b=field(p,"Bunu Türkçe anlatabilir misin?",scene.script,4);gap(p,12);
  put(p,btn("تطبيق النص",MINT,INK,()->{try{Scene a=new Scene(scene);a.commands(new JSONObject().put("text",b.getText().toString().trim()).toString(),ms);apply(a);d.dismiss();}catch(Exception e){problem(e);}}),48);open(d);
 }
 void mouth(){
  Sheet d=sheet("تصحيح يدوي");LinearLayout p=body(d);note(p,"بداية التصحيح    "+time(ms)+"   •   السكون الآلي عنده الأولوية");
  int[] type=choose(p,Voice.SHAPES,probe.shape,4);
  note(p,"REST إغلاق هادئ، و MBP ضمّ الشفتين. O و U للتدوير، و FV للشفة مع الأسنان.");
  int[] length=slider(p,"المدة",30,650,100,"ms");
  CheckBox protect=check(p,"قفل التصحيح بعد الإضافة");
  put(p,btn("إضافة التصحيح",MINT,INK,()->{try{Scene a=new Scene(scene);Scene.Cue cue=new Scene.Cue(ms,min(length[0],a.voice.duration-ms),-1,type[0],1,protect.isChecked());a.add(cue);apply(a);d.dismiss();if(LipPanel.quietConflict(a,cue))toast("التصحيح محفوظ. إغلاق الفم عند الصمت عنده الأولوية");}catch(Exception e){problem(e);}}),48);open(d);
 }
 void sequence(){
  stop();Sheet d=sheet("مسار الحركات");LinearLayout p=body(d);note(p,"اضغط على حركة لتعديل وقتها وقوتها. اضغط على زر التشغيل بجانبها للمعاينة.");
  put(p,btn("إضافة حركة عند  "+time(ms),MINT,INK,()->{d.dismiss();newMove();}),46);gap(p,10);
  put(p,btn("اقتراح حركات حسب إيقاع الكلام",SUB,VIOLET,()->{
   Scene a=new Scene(scene);int count=a.suggest();
   if(count==0){toast("ما كاينش مقطع كلام كافي بلا حركات");return;}
   try{d.dismiss();review(a,a.pack(false).toString());}catch(Exception e){problem(e);}
  }),46);gap(p,10);
  ArrayList<Scene.Cue> sorted=new ArrayList<>(scene.cues);Collections.sort(sorted,(a,b)->Integer.compare(a.at,b.at));
  for(Scene.Cue c:sorted){
   LinearLayout line=row();put(p,line,53);line.setBackground(box(SUB,14,0));
   add(line,icon(9,"معاينة",MINT,19,0,()->{jump(c.at);d.dismiss();toggle();}),42,45,0);
   LinearLayout details=row();fill(line,details);tap(details,0,10,()->{d.dismiss();edit(c);});
   add(details,txt(time(c.at),12,FAINT,true,L),79,F,0);fill(details,txt(c.name()+(c.locked?" · مقفول":""),14,c.locked?PEACH:TXT,true,R));gap(details,8);add(details,new Icon(c.move>=0?30+c.move:2,22,c.move>=0?VIOLET:CYAN),28,38,0);
   add(line,icon(19,"حذف",PEACH,18,0,()->{if(c.locked){toast("فك القفل قبل الحذف");return;}Scene s=new Scene(scene);s.cues.remove(c);apply(s);d.dismiss();sequence();}),44,45,0);gap(p,5);
  }
  if(!sorted.isEmpty())put(p,btn("إزالة الحركات والتصحيحات غير المقفولة",SUB,PEACH,()->{Scene a=new Scene(scene);a.cues.removeIf(c->!c.locked);apply(a);d.dismiss();}),48);
  open(d);
 }
 void newMove(){
  Sheet d=sheet("حركة جديدة");LinearLayout p=body(d);int[] pick=choose(p,Scene.AR,0,3);
  int[] len=slider(p,"المدة",80,5000,1500,"ms");int[] power=slider(p,"القوة",1,100,90,"%");
  put(p,btn("إضافة ومعاينة",MINT,INK,()->{try{Scene a=new Scene(scene);a.add(new Scene.Cue(ms,len[0],pick[0],-1,power[0]*.01f));apply(a);d.dismiss();toggle();}catch(Exception e){problem(e);}}),48);open(d);
 }
 void edit(Scene.Cue cue){
  Sheet d=sheet(cue.name());LinearLayout p=body(d);
  if(cue.shape>=0){
   note(p,time(cue.at)+"   –   "+time(cue.at+cue.length));
   if(LipPanel.quietConflict(scene,cue))note(p,"السكون كيسد الفم فجزء من هاد التصحيح.");
   put(p,btn(cue.locked?"فك القفل":"قفل التصحيح",SUB,PEACH,()->{
    try{Scene next=new Scene(scene);next.toggleLock(cue);apply(next);d.dismiss();lip.locks();}catch(Exception e){problem(e);}
   }),46);
   if(cue.locked){note(p,"فك القفل باش تقدر تبدّل التوقيت أو تمسح التصحيح.");open(d);return;}
  }
  note(p,"وقت البداية بالميلي ثانية، بين 0 و "+(scene.voice.duration-30));
  EditText at=field(p,"0",String.valueOf(cue.at),1);at.setInputType(InputType.TYPE_CLASS_NUMBER);gap(p,7);
  int[] len=slider(p,"المدة",30,max(cue.length,cue.move<0?1000:6000),cue.length,"ms");
  int[] power=cue.move<0?new int[]{100}:slider(p,"القوة",0,100,round(cue.amount*100),"%");
  gap(p,10);put(p,btn("حفظ ومعاينة",MINT,INK,()->{try{
   Scene a=new Scene(scene);a.cues.remove(cue);int t=Integer.parseInt(at.getText().toString());
   a.add(new Scene.Cue(t,len[0],cue.move,cue.shape,power[0]*.01f));apply(a);jump(t);d.dismiss();toggle();
  }catch(Exception e){problem(e);}}),48);open(d);
 }

 static final int BRIDGE=14;
 Uri watch;
 String lastMessage="";
 boolean fetching;
 int generation=0,retries=0;
 final ExecutorService reader=Executors.newSingleThreadExecutor();
 TextView actorTag,ratioTag,linkTag,themeTag;
 volatile boolean exact;
 boolean fullHD;int output=1,chroma=2;String pending="";
 final String[] ratios={"1:1","9:16","16:9"};
 void disconnect(){
  generation++;retries=0;watch=null;lastMessage="";fetching=false;
  if(gl!=null)gl.removeCallbacks(watcher);
  if(linkTag!=null)linkTag.setVisibility(View.GONE);
 }
 void connect(Uri uri){
  disconnect();watch=uri;linkTag.setText("●  ربط مباشر  ×");linkTag.setVisibility(View.VISIBLE);
  gl.post(watcher);
 }
 final Runnable watcher=new Runnable(){
  public void run(){
   if(watch==null||isDestroyed())return;
   gl.postDelayed(this,2300);
   if(fetching||away||!ready()||activeSheet!=null||!hasWindowFocus())return;
   final int token=generation;final Uri source=watch;fetching=true;
   reader.execute(()->{
    String value=null;
    try{value=new String(Sound.read(getContentResolver().openInputStream(source),65536),StandardCharsets.UTF_8).trim();}catch(Exception ignored){}
    final String incoming=value;
    runOnUiThread(()->{
     if(isDestroyed()||token!=generation)return;
     fetching=false;
     if(incoming==null){if(++retries<3){linkTag.setText("إعادة الاتصال  ×");return;}disconnect();toast("تعذّرت قراءة ملف الأوامر. عاود الربط");return;}
     if(retries>0){retries=0;linkTag.setText("●  ربط مباشر  ×");}
     if(away||!ready()||activeSheet!=null||!hasWindowFocus()||incoming.equals(lastMessage))return;
     lastMessage=incoming;if(incoming.isEmpty()){linkTag.setText("●  ربط مباشر  ×");return;}
     try{Director d=new Director(scene,ms,incoming);stop();review(d.scene,incoming,d);linkTag.setText("●  ربط مباشر  ×");}
     catch(Exception e){linkTag.setText("خطأ في الأمر  ×");problem(e);}
    });
   });
  }
 };
 void liveSheet(){
  Sheet d=sheet("تحكّم من ملف");LinearLayout p=body(d);
  note(p,"مناسب لـ Dot أو أي أداة كتقدر تعدّل نفس الملف. التطبيق كيقرا ملف واحد باختيارك وهو مفتوح فالواجهة.");
  note(p,"1   جهّز ملف TXT أو JSON يقدر المساعد يعدّلو. خليه فارغ أو كتب فيه أمر بحال Snow | 0 wave | play");
  note(p,"2   اختَر الملف هنا. كل أمر جديد غادي يبان للمراجعة قبل التطبيق. كنقراو الملف كل ثانيتين تقريباً. بدّل المحتوى فبلاصتو، بلا ما تحذف الملف.");
  note(p,"3   راجع التغيير واضغط تطبيق الأوامر. التصدير كيحتاج اختيارك لمكان الحفظ. الربط كيسالي عند تبديل المشروع أو إغلاق التطبيق أو الضغط على ×.");
  note(p,"استعمل غير ملف كتثق فيه. الأوامر تقدر تبدل المشهد والحركات، وتقدر تتراجع من السهم.");
  put(p,btn(watch==null?"اختيار الملف وتفعيل الربط":"قطع الربط",MINT,INK,()->{
    d.dismiss();if(watch!=null)disconnect();else picker(BRIDGE);
  }),48);open(d);
 }
 void copy(String value){
  ClipboardManager cb=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);cb.setPrimaryClip(ClipData.newPlainText("LUMO",value));toast("تم النسخ");
 }
 void capabilityCard(String draft){
  Sheet d=sheet("بطاقة القدرات");LinearLayout p=body(d);
  note(p,"اختَر لغة التسجيل. البطاقة كتبيّن الحركات والمدة والأقفال. ما كنشاركوش الصوت أو اسم الملف.");
  Scene card=new Scene(scene);
  TextView preview=txt("",13,TXT,false,L);preview.setTextDirection(View.TEXT_DIRECTION_LTR);
  preview.setBackground(box(BG,12,EDGE));pad(preview,12,12);
  boolean[] consent={false};
  Runnable update=()->preview.setText(Capabilities.card(card,ms,consent[0]));
  choose(p,Capabilities.LABELS,Capabilities.index(card.language),3,k->{card.language=Capabilities.CODES[k];update.run();});
  CheckBox include=check(p,"إضافة النص المنطوق لهاد النسخة فقط");
  if(scene.script.isEmpty()){include.setEnabled(false);include.setText("ما كاينش نص مضاف لهاد التسجيل");}
  include.setOnCheckedChangeListener((b,checked)->{consent[0]=checked;update.run();});
  update.run();
  put(p,btn("نسخ البطاقة",MINT,INK,()->{
   if(!card.language.equals(scene.language))apply(card);
   copy(preview.getText().toString());d.dismiss();assistant(draft);
  }),47);
  gap(p,8);put(p,btn("رجوع للطلب",SUB,CYAN,()->{d.dismiss();assistant(draft);}),44);
  gap(p,10);put(p,preview,W);open(d);
 }
 void fromAI(String value){
  Sheet d=sheet("من المساعد إلى LUMO");LinearLayout p=body(d);
  note(p,"1   أعطِ المساعد قواعد الأوامر مرة وحدة، وزِد عليها مدة التسجيل وشنو بغيتي الشخصية تدير.");
  put(p,btn("نسخ القواعد لأي مساعد",VIOLET,INK,()->copy(Director.RULES)),46);
  note(p,"2   من ChatGPT أو Gemini أو Dot أو غيرهم، حدّد سطر الجواب واختَر LUMO Studio من قائمة التحديد أو شارك النص مع التطبيق. إذا ما لقيتيش المشاركة، نسخو ورجع للمساعد هنا واضغط لصق.");
  note(p,"3   إذا كان الصوت واجد فالمحرّر اضغط مراجعة الأوامر. وإلا اختَر صوت جديد مع الاحتفاظ بالأمر. راجع التوقيت واضغط تطبيق الأوامر.");
  note(p,"يمكن للأداة فتح رابط lumo://scene إذا كتدعم روابط التطبيقات. الربط بملف متاح للأدوات اللي تقدر تعدّل نفس الملف. ما كنطلبو حتى كلمة سر.");
  put(p,btn("نسخ رابط تجريبي",SUB,CYAN,()->copy("lumo://scene?cmd="+Uri.encode("Snow | full | 0 wave | play"))),45);
  gap(p,8);put(p,btn("رجوع للأوامر",MINT,INK,()->{d.dismiss();assistant(value);}),46);open(d);
 }
 void assistant(String value){
  stop();Sheet d=sheet("المساعد والتحكّم");LinearLayout p=body(d);
  EditText[] draft=new EditText[1];put(p,btn("بديت من المساعد؟   •   طريقة الربط",SUB,CYAN,()->{d.dismiss();fromAI(draft[0].getText().toString());}),44);
  gap(p,8);put(p,btn("بطاقة القدرات",SUB,MINT,()->{d.dismiss();capabilityCard(draft[0].getText().toString());}),45);
  note(p,"1   الطلب فيه المدة وتوقيت الكلام والأقفال. النص اختياري فبطاقة القدرات. الصوت ما كيتصيفطش.");
  LinearLayout r=row();put(p,r,45);
  fill(r,btn("نسخ الطلب",VIOLET,INK,()->copy(Director.request(scene,ms))));gap(r,7);
  fill(r,btn("مشاركة الطلب",SUB,TXT,()->{
   Intent send=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,Director.request(scene,ms));
   startActivity(Intent.createChooser(send,"اختَر المساعد"));
  }));
  note(p,"2   لصق الجواب هنا، أو شاركو من التطبيق الآخر إلى LUMO Studio. تقدر حتى تكتب سطر بسيط. التوقيت بالثواني.");
  EditText b=draft[0]=field(p,"Snow | 0 wave | 2 nod | play",value,3);
  b.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG_LTR);b.setFilters(new InputFilter[]{new InputFilter.LengthFilter(1000000)});
  TextView issue=txt("",14,PEACH,true,R);issue.setVisibility(View.GONE);
  issue.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);pad(issue,0,8);put(p,issue,W);
  b.addTextChangedListener(new android.text.TextWatcher(){
   public void onTextChanged(CharSequence s,int start,int before,int count){issue.setVisibility(View.GONE);}
   public void beforeTextChanged(CharSequence s,int start,int count,int after){}
   public void afterTextChanged(android.text.Editable s){}
  });
  LinearLayout q=row();gap(p,7);put(p,q,44);
  fill(q,btn("ملف",SUB,TXT,()->{d.dismiss();picker(PLAN);}));gap(q,6);
  fill(q,btn("مثال",SUB,TXT,()->b.setText(scene.voice.duration>6000?Director.EXAMPLE:"Snow | 0 wave | play")));gap(q,6);
  fill(q,btn("لصق",SUB,TXT,()->{
   ClipboardManager cb=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
   ClipData clip=cb.getPrimaryClip();if(clip!=null&&clip.getItemCount()>0&&clip.getItemAt(0).getText()!=null)b.setText(clip.getItemAt(0).getText());else toast("الحافظة فارغة");
  }));
  gap(p,10);put(p,btn("مراجعة الأوامر",MINT,INK,()->{
   try{
    String data=b.getText().toString().trim();
    Director plan=new Director(scene,ms,data);d.dismiss();review(plan.scene,data,plan);
   }catch(Exception e){issue.setText(explanation(e));issue.setVisibility(View.VISIBLE);}
  }),47);
  gap(p,8);put(p,btn("اختيار صوت جديد مع الاحتفاظ بالأمر",SUB,TXT,()->{
   String raw=b.getText().toString().trim();if(raw.isEmpty()){toast("لصق الأمر أولاً");return;}
   d.dismiss();Sheet warning=sheet("تسجيل جديد");LinearLayout panel=body(warning);
   note(panel,"التسجيل الجديد غادي يتحفظ فمشروع مستقل. غادي نرجعوك لنفس الأمر للمراجعة من بعد التحليل.");
   put(panel,btn("اختيار التسجيل",MINT,INK,()->{warning.dismiss();pending=raw;picker(AUDIO);}),49);
   gap(panel,8);put(panel,btn("الرجوع للأمر",SUB,TXT,()->{warning.dismiss();assistant(raw);}),44);open(warning);
  }),46);
  gap(p,10);put(p,btn(watch==null?"ربط مباشر بملف أوامر":"إدارة الربط المباشر",SUB,CYAN,()->{d.dismiss();liveSheet();}),45);
  gap(p,8);put(p,btn("نسخ خطة المشهد JSON",SUB,TXT,()->{try{copy(scene.pack(false).toString());}catch(Exception e){problem(e);}}),43);
  note(p,"تقدر تكتب لوح أو ابتسم. استعمل full للجسم كامل وzoom 100 للرجوع. فالخطة النصية 2 nod كتعني إيماءة فالثانية الثانية. JSON كيستعمل الميلي ثانية. ما كاينش تسجيل دخول لحسابات المساعدين.");open(d);
 }
 void runPlan(Director plan){
  int pos=plan.start(scene,ms);stop();
  if(plan.changed)apply(plan.scene);
  jump(pos);
  if(plan.transport==Director.EXPORT)exportSheet();
  else if(plan.transport==Director.PLAY||plan.transport==0&&plan.changed&&plan.seek<0)toggle();
 }
 void review(Scene next,String original){review(next,original,null);}
 void review(Scene next,String original,Director plan){
  Sheet d=sheet("مراجعة الخطة");LinearLayout p=body(d);
  note(p,"الشخصية    "+next.actor()+"     •     الخلفية    "+new String[]{"مجرّة","غروب","خضراء","بنفسجية"}[next.theme]);
  if(plan!=null&&plan.seek>=0)note(p,"المؤشر    "+time(plan.seek));
  note(p,"تقريب الكاميرا    "+round(next.zoom*100)+"%"+(abs(next.zoom-.5f)<.001?"    •    الجسم كامل":""));
  note(p,"الحركات والتصحيحات قبل التعديل   "+scene.cues.size()+"    وبعده   "+next.cues.size());
  if(next.track!=scene.track)note(p,"غادي يتغير توقيت الشفاه إلى "+next.method);
  if(!next.cues.containsAll(scene.cues))note(p,"الخطة غادي تعوّض الحركات السابقة.");
  int first=Integer.MAX_VALUE,count=0;
  for(Scene.Cue c:next.cues)if(!scene.cues.contains(c)){
   first=min(first,c.at);if(count++<8){LinearLayout row=row();put(p,row,37);fill(row,txt(time(c.at),13,CYAN,true,L));fill(row,txt(c.length+" ms",12,FAINT,false,C));fill(row,txt(c.name(),14,TXT,true,R));}
  }
  final int pos=first==Integer.MAX_VALUE?0:first;
  if(count>8)note(p,"وحركات أخرى بعدد "+(count-8));
  gap(p,9);put(p,btn("تطبيق الأوامر",MINT,INK,()->{d.dismiss();if(plan!=null)runPlan(plan);else{apply(next);jump(pos);toggle();}}),49);
  gap(p,8);put(p,btn("تعديل الأوامر",SUB,TXT,()->{d.dismiss();assistant(original);}),45);open(d);
 }

 void readPlan(Uri uri){
  if(uri==null||!"content".equals(uri.getScheme()))return;
  long target=project.id;
  work.execute(()->{try{
   String text=new String(Sound.read(getContentResolver().openInputStream(uri),1000000),StandardCharsets.UTF_8);
   runOnUiThread(()->{if(!isDestroyed()&&ready()&&project.id==target)assistant(text);});
  }catch(Exception e){runOnUiThread(()->problem(e));}});
 }
 protected void onNewIntent(Intent intent){
  super.onNewIntent(intent);if(ready())handle(intent);else if(scene==null)setIntent(intent);else toast("أكمل العملية الحالية أولاً");
 }
 void handle(Intent i){
  if(i==null)return;setIntent(new Intent());if(Intent.ACTION_SEND.equals(i.getAction())||Intent.ACTION_VIEW.equals(i.getAction())||Intent.ACTION_PROCESS_TEXT.equals(i.getAction()))closeSheet();
  try{
   String action=i.getAction();
   if(Intent.ACTION_PROCESS_TEXT.equals(action)){
    CharSequence selection=i.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT);
    if(selection!=null&&selection.length()<=1000000)assistant(selection.toString());
   }else if(Intent.ACTION_VIEW.equals(action)){
    Uri u=i.getData();if(u==null||!"lumo".equals(u.getScheme())||!"scene".equals(u.getHost()))return;
    String data=u.getQueryParameter("data");if(data==null)data=u.getQueryParameter("cmd");
    if(data==null){
     JSONObject c=new JSONObject().put("at",u.getQueryParameter("at")==null?ms:Integer.parseInt(u.getQueryParameter("at"))).put("action",u.getQueryParameter("action"));
     if(u.getQueryParameter("duration")!=null)c.put("duration",Integer.parseInt(u.getQueryParameter("duration")));
     JSONObject cmd=new JSONObject().put("cues",new JSONArray().put(c));if(u.getQueryParameter("character")!=null)cmd.put("character",u.getQueryParameter("character"));data=cmd.toString();
    }
    assistant(data);
   }else if(Intent.ACTION_SEND.equals(action)){
    String type=i.getType();CharSequence text=i.getCharSequenceExtra(Intent.EXTRA_TEXT);
    Uri stream=i.getParcelableExtra(Intent.EXTRA_STREAM);
    if(type!=null&&(type.startsWith("audio/")||type.startsWith("video/"))&&stream!=null){
     library.choose(stream);
    }else if(text!=null&&text.length()<=1000000)assistant(text.toString());else if(stream!=null)readPlan(stream);
   }
  }catch(Exception e){toast("الطلب غير صالح");}
 }
 static final int[][] dims={{720,720},{720,1280},{1280,720}};
 static final String[] MIME={"model/gltf-binary","application/zip","application/zip","video/mp4"};
 static final String[] EXT={".glb",".zip",".zip",".mp4"};
 static final String[] EXPORT={"مجسّم GLB متحرك","حزمة 3D بالصوت","إطارات PNG شفافة","فيديو MP4 للكروما"};
 void exportSheet(){
  stop();Sheet d=sheet("تصدير للمونتاج");LinearLayout p=body(d);
  note(p,scene.actor()+"   •   "+time(scene.voice.duration)+"    |    خلفية المحرّر للمعاينة فقط");
  String[] help={"مجسّم مستقل مع حركة الوجه والجسم. بلا صوت أو خلفية.","الاختيار الأنسب لـ Blender. فيه GLB و WAV وخطة الحركة داخل ZIP.","صور بلا خلفية مع الصوت WAV في ZIP. كيحتاج مساحة كبيرة.","فيديو بالصوت ولون موحد لإزالته فالمونتاج."};
  for(int i=0;i<4;i++){
   int choice=i;LinearLayout card=col();tap(card,i==1?0xff213931:SUB,15,()->{d.dismiss();exportOptions(choice);});
   pad(card,13,9);put(card,txt(EXPORT[i],16,i==1?MINT:i==2?CYAN:TXT,true,R),28);note(card,help[i]);put(p,card,W);gap(p,8);
  }
  note(p,"اختَر GLB أو حزمة 3D باش تنقل الشخصية كاملة، حتى إلا كنت مقرّب الكاميرا.");open(d);
 }
 void exportOptions(int choice){
  output=choice;boolean raster=choice>=2;
  Sheet d=sheet(EXPORT[choice]);LinearLayout p=body(d);
  note(p,raster?"اختَر أبعاد الصورة. التقريب الحالي "+round(scene.zoom*100)+"%.":"الشخصية كاملة بكل الحركات وتوقيت الشفاه، بلا كاميرا أو إضاءة أو خلفية. دقة العرض كتحددها في برنامج 3D.");
  int[] ratio=raster?choose(p,ratios,format,3):null;
  int[] quality=raster?choose(p,new String[]{"720p","1080p"},fullHD?1:0,2):null;
  if(choice==3)note(p,"لون الكروما في الفيديو");
  int[] keyColor=choice==3?choose(p,new String[]{"أخضر","بنفسجي"},scene.snow?0:1,2):null;
  note(p,"معدّل الإطارات والمدة");
  int[] speed=choose(p,new String[]{"24 fps","30 fps"},fps==30?1:0,2);
  int[] length=scene.voice.duration>3000?choose(p,new String[]{"كامل","أول 3 ثوانٍ"},limit==3000?1:0,2):new int[]{0};
  Runnable prepare=()->{
   fps=speed[0]==0?24:30;limit=length[0]==0?scene.voice.duration:3000;
   if(raster){fullHD=quality[0]==1;setFrame(ratio[0],true);}
   if(choice==3)chroma=keyColor[0]+2;
  };
  if(raster){gap(p,8);put(p,btn("معاينة الكادر في المحرّر",SUB,CYAN,()->{prepare.run();d.dismiss();}),45);}
  gap(p,8);put(p,btn(raster?"فحص الكادر قبل الحفظ":"اختيار مكان الحفظ",MINT,INK,()->{
   prepare.run();d.dismiss();if(raster)frames.inspect(true);else pickDestination();
  }),49);
  gap(p,8);put(p,btn("تغيير الصيغة",SUB,TXT,()->{d.dismiss();exportSheet();}),43);
  note(p,choice<2?"خاص برنامج كيدعم GLB مع حركة المجسّم والوجه. الخامات ممكن تختلف حسب البرنامج.":"خلّي التطبيق مفتوح حتى يكمل الحفظ. جرّب 3 ثوانٍ قبل تصدير مقطع طويل.");open(d);
 }

 void pickDestination(){
   int choice=output;
   String tag=choice==1?"-3D":choice==2?"-PNG":"";
   Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(MIME[choice])
    .putExtra(Intent.EXTRA_TITLE,scene.actor()+tag+"-"+fps+"fps-"+System.currentTimeMillis()+EXT[choice]);
   try{startActivityForResult(i,VIDEO);}catch(Exception e){toast("تحتاج إلى تطبيق الملفات");}
 }

 void render(Uri uri){
  if(!ready()||limit<=0)return;stop();busy=true;Scene snapshot=new Scene(scene);if(output==3)snapshot.theme=chroma;Movie job=movie=new Movie();
  final int kind=output;boolean alpha=kind==2;String mime=MIME[kind];int factor=fullHD?3:2;
  int w=dims[format][0]*factor/2,h=dims[format][1]*factor/2;
  int duration=min(limit,snapshot.voice.duration),speed=fps;
  Sheet d=new Sheet();d.locked=true;
  LinearLayout p=col();p.setBackground(box(PANEL,18,EDGE));pad(p,20,18);
  put(p,txt(EXPORT[kind],19,TXT,true,R),36);note(p,(kind<2?snapshot.actor():w+" × "+h)+"    •    "+speed+" fps    •    "+time(duration));
  ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(100);put(p,bar,21);
  TextView label=txt("تجهيز المشهد…",15,MINT,true,C);put(p,label,43);
  TextView cancel=btn("إلغاء",SUB,PEACH,()->{job.cancel=true;label.setText("جاري الإلغاء");});put(p,cancel,43);
  d.shade.setKeepScreenOn(true);overlay(d.shade,p,302,W,C,0,0);open(d);
  work.execute(()->{
   File f=new File(getCacheDir(),"movie-"+System.currentTimeMillis()+EXT[kind]);
   String[] stage={""};String details=null;
   try{
    Movie.Progress cb=n->runOnUiThread(()->{if(!job.cancel){bar.setProgress(n*85/100);label.setText("التصيير   "+n+" %");}});
    if(kind<2)ModelExport.render(this,snapshot,f,kind==1,speed,duration,job,cb);
    else if(alpha)LayerExport.render(this,snapshot,f,w,h,speed,duration,job,cb);
    else job.render(this,snapshot,f,w,h,speed,duration,cb);
    ExportCheck expected=new ExportCheck(snapshot,w,h,speed,duration,()->job.cancel);
    details=Delivery.publish(getContentResolver(),uri,f,kind,expected,value->{
     stage[0]=value;
     runOnUiThread(()->{if(!job.cancel){
      bar.setProgress(value.equals(Delivery.READ)?97:value.equals(Delivery.WRITE)?93:86);
      label.setText(value);
     }});
    });
   }catch(Exception|OutOfMemoryError e){if(!job.cancel)Log.w("Lumo","export "+stage[0],e);}
   finally{f.delete();}
   String verified=details;
   runOnUiThread(()->{
    if(isDestroyed())return;busy=false;movie=null;d.dismiss();refresh();
    if(job.cancel){toast("تلغى التصدير. ممكن يبقى ملف ناقص فمكان الحفظ");return;}
    if(verified==null){
     Sheet issue=sheet("التصدير ما تكملش");LinearLayout body=body(issue);
     String why=stage[0].equals(Delivery.READ)?"ما قدرناش نأكدو تطابق الملف بعد الحفظ. جرّب مجلّد محلي كيسمح بالقراءة.":
      stage[0].equals(Delivery.WRITE)?"تعذّر حفظ النسخة كاملة. تأكّد من المساحة أو بدّل المجلّد.":
      stage[0].equals(Delivery.VALIDATE)?"الملف ما اجتازش فحص المحتوى. جرّب مدة أقصر أو صيغة أخرى.":
      "تعذّر التصيير. تأكّد من المساحة وجرّب مدة أقصر.";
     note(body,why+" ممكن يبقى ملف فارغ أو ناقص. ما تعتمدش عليه قبل التحقق.");
     put(body,btn("مراجعة إعدادات التصدير",MINT,INK,()->{issue.dismiss();exportOptions(kind);}),48);open(issue);return;
    }
    Sheet done=sheet("جاهز • "+EXPORT[kind]);LinearLayout b=body(done);
    note(b,filename(uri)+"\n"+(kind<2?snapshot.actor():w+" × "+h)+"    •    "+speed+" fps");
    note(b,verified);
    note(b,"تقدر تشارك الملف أو تفتحو من تطبيق الملفات. فحزمة 3D فك الضغط وركّب الصوت من أول فريم.");
    put(b,btn("مشاركة الملف",MINT,INK,()->{
     Intent share=new Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
     share.setClipData(ClipData.newRawUri("LUMO",uri));
     try{startActivity(Intent.createChooser(share,"مشاركة"));}catch(Exception e){toast("شارك من تطبيق الملفات");}
    }),48);gap(b,8);
    put(b,btn(kind==3?"مشاهدة الفيديو":"فتح الملف",SUB,TXT,()->{
     try{startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri,mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}
     catch(Exception e){toast("افتح الملف من تطبيق الملفات");}
    }),48);open(done);
   });
  });
 }
}
