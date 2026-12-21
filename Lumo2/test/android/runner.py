from pathlib import Path
import shutil
src=Path('Lumo2');copy=Path('snow/phone')
copy.mkdir(exist_ok=True)
for name in ['build.sh','assets','src','res','AndroidManifest.xml']:
 a=src/name;b=copy/name
 if a.is_dir():shutil.copytree(a,b,dirs_exist_ok=True)
 else:shutil.copy2(a,b)
p=copy/'src/ma/lumo/studio'
f=p/'Main.java'
s=f.read_text().replace('if(initial)handle(getIntent());','''if(initial)work.execute(()->{try{
       Log.i("Proof","started");
       Voice v=Sound.analyze(this,java.util.Arrays.copyOf(Sound.fromBytes(Sound.read(getAssets().open("burak.pcm"),44100*180)),44100*8));
       File dir=new File(getExternalFilesDir(null),"Models");dir.mkdirs();
       for(String who:new String[]{"Snow","LUMO"}){
        Scene target=new Director(new Scene(v,"Burak"),0,who+" | full | 0.1 wave 1.75 | 0.26 smile 1.34 | 2.03 nod | 3.4 explain | 5.68 wink | 6.75 point").scene;
        ModelExport.render(this,target,new File(dir,who+"-3D.zip"),true,30,8000,new Movie(),i->{if(i%20==0)Log.i("Proof","progress "+who+" "+i);});
        Log.i("Proof","DONE "+who);
       }
       Log.i("Proof","FINISH");
     }catch(Throwable e){Log.e("Proof","export",e);}});
     ''')
f.write_text(s)
