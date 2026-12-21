from pathlib import Path
import shutil
src=Path("Lumo2"); copy=Path("snow/replay")
copy.mkdir(exist_ok=True)
for name in ['build.sh','assets','src','res','AndroidManifest.xml']:
 a=src/name;b=copy/name
 if a.is_dir():shutil.copytree(a,b,dirs_exist_ok=True)
 else:shutil.copy2(a,b)
p=copy/'src/ma/lumo/studio/Main.java'
s=p.read_text().replace("if(initial)handle(getIntent());",'''if(initial){
   releaseTrack();
   Voice shortVoice=new Voice(Arrays.copyOfRange(scene.voice.pcm,4410,4410+44100*2));
   scene=new Scene(shortVoice,"QA");sound=Sound.make(shortVoice);show(0);
   gl.postDelayed(this::verifyReplay,700);
  }''')
s=s.rstrip()[:-1]+'''
 int runNo=0;
 void verifyReplay(){
  if(runNo>=6){Log.i("RepeatQA","ALL FINISHED");return;}
  scene.snow=runNo%2==0;
  if(runNo==4){jump(880);}
  if(runNo==5){jump(scene.voice.duration);}
  Log.i("RepeatQA","start run "+runNo+" "+scene.actor()+" cursor "+ms);
  play.performClick();
  gl.postDelayed(new Runnable(){
   int ticks=0,high=0;boolean paused=false;
   public void run(){
    if(++ticks>80){Log.e("RepeatQA","HANG "+runNo);return;}
    if(playing||resetting){
     high=Math.max(high,lastFrame);
     if(runNo==3&&playing&&!paused&&ms>=250&&ms<1700){
      paused=true;play.performClick();Log.i("RepeatQA","paused at "+ms);
      gl.postDelayed(()->{play.performClick();gl.postDelayed(this,120);},300);return;
     }
     gl.postDelayed(this,100);return;
    }
    Log.i("RepeatQA","end run "+runNo+" cursor "+ms+" last "+lastFrame+" high "+high+" fresh "+(sound==null)+" recovered "+recovered);
    if(ms!=scene.voice.duration||lastFrame<65000||sound!=null){Log.e("RepeatQA","FAILED "+runNo);return;}
    runNo++;gl.postDelayed(Main.this::verifyReplay,250);
   }
  },100);
 }
}
'''
p.write_text(s)
