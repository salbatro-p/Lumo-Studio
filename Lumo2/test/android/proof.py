from pathlib import Path
import shutil
src=Path('Lumo2');copy=Path('snow/smoke')
copy.mkdir(exist_ok=True)
for name in ['build.sh','assets','src','res','AndroidManifest.xml']:
 a=src/name;b=copy/name
 if a.is_dir():shutil.copytree(a,b,dirs_exist_ok=True)
 else:shutil.copy2(a,b)
p=copy/'src/ma/lumo/studio'
for name in ['ar','en','tr','fr','es']:
 shutil.copy2('lab/'+name+'.mp3',copy/'assets'/(name+'.mp3'))
p=copy/'src/ma/lumo/studio'
f=p/'Sound.java'
s=f.read_text().replace('uri!=null&&"content".equals(uri.getScheme())','uri!=null&&("content".equals(uri.getScheme())||"file".equals(uri.getScheme()))')
f.write_text(s)
f=p/'Main.java'
s=f.read_text().replace('if(initial)handle(getIntent());','''if(initial)work.execute(()->{try{
       Log.i("Proof","started");
       Voice inputVoice=Sound.analyze(this,java.util.Arrays.copyOf(Sound.fromBytes(Sound.read(getAssets().open("burak.pcm"),44100*180)),44100*8));
       File dir=new File(getExternalFilesDir(null),"QA");dir.mkdirs();
       for(boolean sn:new boolean[]{false,true}){
        String who=sn?"Snow":"LUMO";Scene sa=new Scene(inputVoice,who);sa.snow=sn;sa.zoom=.50f;sa.theme=sn?2:3;
        for(int j=0;j<16;j++)sa.add(new Scene.Cue(j*200,200,j,-1,1));
        for(int[] wh:new int[][]{{180,320},{240,240},{320,180}}){
         LayerExport.render(this,sa,new File(dir,who+wh[0]+".zip"),wh[0],wh[1],10,3200,new Movie(),i->{});
         Log.i("Proof","alpha "+who+wh[0]);
        }
        sa.cues.clear();sa.add(new Scene.Cue(0,1400,0,-1,1));sa.add(new Scene.Cue(220,1100,7,-1,1));
        new Movie().render(this,sa,new File(dir,who+".mp4"),720,1280,24,1500,i->{});
        if(sn){
         Scene face=new Director(new Scene(inputVoice,"Burak"),0,"Snow | 0.1 wave 1.75 | 0.26 smile 1.34 | 2.03 nod | 3.4 explain | 5.68 wink | 6.75 point").scene;
         new Movie().render(this,face,new File(dir,"Snow-Auto.mp4"),720,720,30,8000,i->{if(i%20==0)Log.i("Proof","face "+i);});
        }
        Log.i("Proof","MP4 "+who);
       }
       Scene layers=new Director(new Scene(inputVoice,"Burak"),0,"Snow | full | 0 wave | 0.3 smile | 2 nod").scene;
       LayerExport.render(this,layers,new File(dir,"Snow-Layers.zip"),720,1280,24,3000,new Movie(),i->{if(i%10==0)Log.i("Proof","layers "+i);});
       for(String name:new String[]{"ar","en","tr","fr","es"})try{
       File f=new File(getCacheDir(),name+".mp3");
       try(FileOutputStream out=new FileOutputStream(f)){out.write(Sound.read(getAssets().open(name+".mp3"),1000000));}
       long at=System.currentTimeMillis();
       Voice v=Sound.decode(this,Uri.fromFile(f));Scene demo=new Scene(inputVoice,name);
       Voice.Mouth mouth=new Voice.Mouth();int talking=0,rest=0;
       StringBuilder track=new StringBuilder();
       for(int time=0;time<v.duration;time+=10){
        v.sample(time,demo,mouth);track.append("·AEIOUMFSTL".charAt(mouth.shape));
        if(mouth.gap>0)talking++;else rest++;
       }
       Log.i("Proof",name+" milliseconds "+v.duration+" open "+talking+" rest "+rest+" cost "+(System.currentTimeMillis()-at));
       try(FileOutputStream out=new FileOutputStream(new File(getExternalFilesDir(null),name+".txt"))){out.write(track.toString().getBytes("UTF-8"));}
       }catch(Throwable e){Log.e("Proof","err",e);}
       Log.i("Proof","DONE");
     }catch(Throwable e){Log.e("Proof","export",e);}});''')
f.write_text(s)
