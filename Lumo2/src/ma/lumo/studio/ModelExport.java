package ma.lumo.studio;
import android.content.Context;
import java.io.*;
import java.util.zip.*;

final class ModelExport {
 static void render(Context ctx,Scene scene,File out,boolean pack,int fps,int length,Movie job,Movie.Progress cb)throws Exception{
  File model=pack?File.createTempFile("performance",".glb",ctx.getCacheDir()):out;
  try{
   Glb.write(model,ctx.getCacheDir(),scene,fps,length,job,x->cb.update(pack?x*9/10:x),
     scene.snow?Snow.read(ctx.getAssets()):null,scene.snow?Sound.read(ctx.getAssets().open("snow.jpg"),4000000):null);
   if(!pack||job.cancel)return;
   try(ZipOutputStream z=new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(out),65536))){
    z.setLevel(1);
    z.putNextEntry(new ZipEntry(scene.actor()+".glb"));
    try(InputStream input=new FileInputStream(model)){
     byte[] data=new byte[65536];for(int i;(i=input.read(data))>0;){if(job.cancel)return;z.write(data,0,i);}
    }
    z.closeEntry();cb.update(94);
    z.putNextEntry(new ZipEntry("voice.wav"));
    LayerExport.wave(z,scene.voice.pcm,(int)Math.min(scene.voice.pcm.length,(long)length*Voice.SR/1000));z.closeEntry();
    z.putNextEntry(new ZipEntry("motion.json"));z.write(scene.trim(length).pack(false).put("fps",fps).toString(2).getBytes("UTF-8"));z.closeEntry();
    z.putNextEntry(new ZipEntry("README.txt"));
    z.write(("Set your timeline to "+fps+" fps. Import "+scene.actor()+".glb and align voice.wav to the first frame of its animation. The model has no camera or background. Use an importer that supports morph targets, skinning and animation. motion.json is for LUMO Studio.\n"+(scene.snow?"Snow by Blender Studio https://studio.blender.org/characters/snow/ • CC BY 4.0 https://creativecommons.org/licenses/by/4.0/ • Mobile adaptation and animation in LUMO Studio.":"LUMO Studio")).getBytes("UTF-8"));z.closeEntry();
   }
  }finally{if(pack)model.delete();}
 }
}
