package ma.lumo.studio;
import android.content.Context;
import android.graphics.Bitmap;
import android.opengl.*;
import static android.opengl.EGL14.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import java.nio.*;

/** Render in an RGBA pbuffer independent of the preview. The ZIP is an edit-ready image sequence. */
final class LayerExport {
 static void wave(OutputStream z,short[] data,int end)throws Exception{
  ByteBuffer b=ByteBuffer.allocate(16384).order(ByteOrder.LITTLE_ENDIAN);
  b.putInt(0x46464952).putInt(36+end*2).putInt(0x45564157).putInt(0x20746d66).putInt(16).putShort((short)1).putShort((short)1);
  b.putInt(Voice.SR).putInt(2*Voice.SR).putShort((short)2).putShort((short)16).putInt(0x61746164).putInt(end*2);
  for(int i=0;i<end;i++){
   if(b.remaining()<2){z.write(b.array(),0,b.position());b.clear();}
   b.putShort(data[i]);
  }
  z.write(b.array(),0,b.position());
 }
 static void render(Context ctx,Scene project,File output,int w,int h,int fps,int length,Movie job,Movie.Progress progress)throws Exception{
  try(Surface surface=new Surface(ctx,w,h)){
   Scene s=new Scene(project);s.theme=4;
   int count=(length*fps+999)/1000;
   try(ZipOutputStream z=new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(output),131072))){
    z.setLevel(0);z.putNextEntry(new ZipEntry("voice.wav"));
    wave(z,s.voice.pcm,ExportCheck.samples(s.voice,length));z.closeEntry();
    z.putNextEntry(new ZipEntry("motion.json"));z.write(project.trim(length).pack(false).put("fps",fps).put("frames",count).put("width",w).put("height",h).toString(2).getBytes("UTF-8"));z.closeEntry();
    z.putNextEntry(new ZipEntry("README.txt"));z.write(("Import frames/00000.png as a PNG sequence with straight alpha at "+fps+" fps. Align voice.wav to frame 0.\n"+(s.snow?"Snow by Blender Studio, https://studio.blender.org/characters/snow/ CC BY 4.0. Mobile adaptation, shaders and animation by LUMO Studio. https://creativecommons.org/licenses/by/4.0/":"LUMO Studio")).getBytes("UTF-8"));z.closeEntry();
    for(int i=0;i<count&&!job.cancel;i++){
     if(ctx.getCacheDir().getUsableSpace()<32L*1024*1024)throw new IOException("storage");
     Bitmap img=surface.frame(s,(int)(1000L*i/fps),i/(float)fps);
     z.putNextEntry(new ZipEntry(String.format(Locale.US,"frames/%05d.png",i)));
     if(!img.compress(Bitmap.CompressFormat.PNG,100,z))throw new IOException("PNG");
     z.closeEntry();progress.update((i+1)*99/count);
    }
   }
  }
 }
 static Bitmap thumbnail(Context ctx,Scene s,int at,int fps,int w,int h)throws Exception{
  try(Surface surface=new Surface(ctx,w,h)){
   int frame=Math.round(at*fps/1000f);
   return surface.frame(s,at,frame/(float)fps).copy(Bitmap.Config.ARGB_8888,false);
  }
 }
 private static final class Surface implements AutoCloseable {
  EGLDisplay display=eglGetDisplay(EGL_DEFAULT_DISPLAY);EGLContext context=EGL_NO_CONTEXT;EGLSurface surface=EGL_NO_SURFACE;
  Bitmap img;
  final int w,h;
  ByteBuffer raw,top;byte[] row;
  final Stage stage=new Stage();
  Surface(Context ctx,int w,int h)throws Exception{
   this.w=w;this.h=h;
   try{
    if(!eglInitialize(display,null,0,null,0))throw new IOException("EGL");
    int[] attrs={EGL_SURFACE_TYPE,EGL_PBUFFER_BIT,EGL_RENDERABLE_TYPE,EGL_OPENGL_ES2_BIT,EGL_RED_SIZE,8,EGL_GREEN_SIZE,8,EGL_BLUE_SIZE,8,EGL_ALPHA_SIZE,8,EGL_DEPTH_SIZE,16,EGL_NONE};
    EGLConfig[] config=new EGLConfig[1];int[] num=new int[1];
    if(!eglChooseConfig(display,attrs,0,config,0,1,num,0)||num[0]==0)throw new IOException("RGBA");
    context=eglCreateContext(display,config[0],EGL_NO_CONTEXT,new int[]{EGL_CONTEXT_CLIENT_VERSION,2,EGL_NONE},0);
    surface=eglCreatePbufferSurface(display,config[0],new int[]{EGL_WIDTH,w,EGL_HEIGHT,h,EGL_NONE},0);
    if(!eglMakeCurrent(display,surface,surface,context))throw new IOException("pbuffer");
    stage.init(ctx.getAssets());
    raw=ByteBuffer.allocateDirect(w*h*4);top=ByteBuffer.allocateDirect(w*h*4);
    row=new byte[w*4];img=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
   }catch(Exception|Error error){close();throw error;}
  }
  Bitmap frame(Scene s,int ms,float seconds)throws Exception{
   stage.render(s,ms,seconds,w,h);
   raw.clear();GLES20.glReadPixels(0,0,w,h,GLES20.GL_RGBA,GLES20.GL_UNSIGNED_BYTE,raw);
   if(GLES20.glGetError()!=GLES20.GL_NO_ERROR)throw new IOException("RGBA read");
   top.clear();
   for(int r=h-1;r>=0;--r){raw.position(r*row.length);raw.get(row);top.put(row);}
   top.flip();img.copyPixelsFromBuffer(top);
   return img;
  }
  public void close(){
   if(img!=null)img.recycle();
   if(display!=EGL_NO_DISPLAY){
    eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
    if(surface!=EGL_NO_SURFACE)eglDestroySurface(display,surface);
    if(context!=EGL_NO_CONTEXT)eglDestroyContext(display,context);
    eglReleaseThread();eglTerminate(display);
   }
  }
 }
}
