package ma.lumo.studio;
import java.nio.*;
import java.io.*;
import java.util.*;
import android.content.res.AssetManager;
import android.opengl.Matrix;
import android.opengl.GLUtils;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import static android.opengl.GLES20.*;
import static java.lang.Math.*;

/** Blender Studio / Snow, CC BY 4.0. Baked 3D mesh deltas from the original facial and FK controllers. */
final class Snow {
 static final int STRIDE=44;
 static final class Shape {
  final int[] id;final float[] delta;
  Shape(ByteBuffer b,int n){
   float[] step=new float[6];for(int i=0;i<6;i++)step[i]=b.getFloat();
   id=new int[n];delta=new float[n*6];
   for(int i=0;i<n;i++)id[i]=11*b.getInt();
   for(int i=0;i<n*6;i++)delta[i]=b.getShort()*step[i%6];
  }
 }
 final Map<String,Shape> shapes=new LinkedHashMap<>();
 final int[] vertices,counts;
 final float[] base,working,head=new float[16],body=new float[16];
 final FloatBuffer buffer;
 final int prog,vbo,ibo,tex,uFace,uTorso,uCam,uSmile;
 ByteBuffer elem;
 Map<String,Float> weights;
 Snow(AssetManager am){this(read(am),am);}
 static byte[] read(AssetManager am){
  try{return Sound.read(am.open("snow.bin"),16000000);}catch(IOException e){throw new IllegalStateException(e);}
 }
 Snow(byte[] data,AssetManager am){
  try{
   ByteBuffer b=ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
   if(b.getInt()!=52)throw new IOException("Snow rig");
   int n=b.getInt(),size=b.getInt(),parts=b.getInt(),poses=b.getInt();
   vertices=new int[parts];counts=new int[parts];
   for(int i=0;i<parts;i++){vertices[i]=b.getInt();counts[i]=b.getInt();}
   base=new float[11*n];b.asFloatBuffer().get(base);b.position(b.position()+base.length*4);
   working=am==null?null:base.clone();buffer=am==null?null:ByteBuffer.allocateDirect(base.length*4).order(ByteOrder.nativeOrder()).asFloatBuffer();
   elem=ByteBuffer.allocateDirect(size*2).order(ByteOrder.LITTLE_ENDIAN);elem.put(b.array(),b.position(),size*2);elem.rewind();b.position(b.position()+size*2);
   for(int i=0;i<poses;i++){
    byte[] name=new byte[b.getInt()];int num=b.getInt();b.get(name);
    shapes.put(new String(name,"UTF-8"),new Shape(b,num));
   }
   if(am==null){weights=new HashMap<>();prog=vbo=ibo=tex=uFace=uTorso=uCam=uSmile=0;return;}
   prog=Stage.link(am,"snow");uFace=glGetUniformLocation(prog,"face");uTorso=glGetUniformLocation(prog,"torso");
   uCam=glGetUniformLocation(prog,"cam");uSmile=glGetUniformLocation(prog,"smile");
   int[] names=new int[2];glGenBuffers(2,names,0);vbo=names[0];ibo=names[1];
   glBindBuffer(GL_ELEMENT_ARRAY_BUFFER,ibo);glBufferData(GL_ELEMENT_ARRAY_BUFFER,size*2,elem,GL_STATIC_DRAW);elem=null;
   glGenTextures(1,names,0);tex=names[0];glBindTexture(GL_TEXTURE_2D,tex);
   Bitmap img;try(InputStream in=am.open("snow.jpg")){img=BitmapFactory.decodeStream(in);}
   GLUtils.texImage2D(GL_TEXTURE_2D,0,img,0);img.recycle();glGenerateMipmap(GL_TEXTURE_2D);
   glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR_MIPMAP_LINEAR);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
   glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
  }catch(IOException e){throw new IllegalStateException(e);}
 }
 void mix(String name,float value){
  if(value<=.0002f)return;
  if(weights!=null){weights.put(name,value);return;}
  Shape pose=shapes.get(name);int index=0;
  for(int target:pose.id)for(int d=0;d<6;d++)working[target+d]+=value*pose.delta[index++];
 }
 void arms(float[] act,float t){
  int[] ids={0,3,4,5,14,15};String[] names={"Wave","Show","Point","Shrug","Welcome","Think"};
  int j=0;for(int i=1;i<ids.length;i++)if(act[ids[i]]>act[ids[j]])j=i;
  float power=act[ids[j]];
  if(power<.01f)return;
  float pos=min(1,power*1.13f)*4;int index=(int)pos;
  float frac=pos-index;
  for(int frame=1;frame<=4;frame++){
   float w=frame==index?1-frac:frame==index+1?frac:0;
   if(w<=.0001f)continue;
   if(j==0&&frame==4){
    float swing=(float)sin(t*10);
    mix("Swing0",max(0,-swing)*w);mix("Swing1",max(0,swing)*w);w*=1-abs(swing);
   }
   mix(names[j]+frame,w);
  }
 }
 void draw(Scene s,float[] a,Voice.Mouth m,float t,float aspect){
  animate(s,a,m,t);
  gpu(s,a,m,t,aspect);
 }
 void animate(Scene s,float[] a,Voice.Mouth m,float t){
  if(weights==null)System.arraycopy(base,0,working,0,base.length);else weights.clear();
  float blink=max(Stage.blink(t),a[8]);
  mix("Closed",blink);mix("Wink",a[9]*(1-blink));
  mix("Relaxed",(.25f+.25f*a[7])*(1-blink)*(1-a[10])*(1-a[9]));
  mix("Scared",(.62f*a[10]+.1f*abs(a[13]))*(1-blink));
  mix("Cocky",.4f*a[15]*(1-blink));
  float gap=m.gap;
  if(m.shape==6)mix("Compressed",.36f);
  if(gap>0){
   float roundness=min(1,m.round*1.23f);
   float fv=m.shape==7?.82f:0;
   float wide=min(1,max(0,(m.width-.965f)*3.4f)+m.teeth*.28f)*(1-fv)*(1-roundness);
   float open=min(.96f,gap)*(1-fv)*(1-roundness)*(1-wide*.48f);
   mix("Ff",fv);mix("Teethsmile",wide);
   mix("Opensmile",open*(.75f+.25f*a[7]));mix("Openfrown",open*(.25f-.25f*a[7]));
   mix("Oo",roundness*min(.95f,max(0,(gap-.25f)*1.65f)));
   mix("Uu",roundness*min(.94f,max(0,1.24f-gap*1.67f)));
  }
  arms(a,t);
  Matrix.setIdentityM(head,0);Matrix.setIdentityM(body,0);
  float level=s.natural((int)(1000*t))?m.level:0;
  Stage.turn(head,2*Stage.sinf(1.78f*t)+15*a[1]+13*a[6]-5*a[10]+4*a[13]+level*2,3.7f*Stage.sinf(1.6f*t)+18*a[2]+30*(a[12]-a[11]),1.9f*Stage.sinf(t*2)+4*a[0]-8*a[15]+4*a[9]);
  Matrix.translateM(body,0,.006f*Stage.sinf(t*1.4f),.004f*Stage.sinf(t*2.7f)-.049f*a[6]+.024f*a[5],0);
  Stage.turn(body,15*a[6],3*Stage.sinf(t*1.46f),1.1f*Stage.sinf(t*1.38f));
 }
 void gpu(Scene s,float[] a,Voice.Mouth m,float t,float aspect){
  glUseProgram(prog);
  glUniformMatrix4fv(uFace,1,false,head,0);glUniformMatrix4fv(uTorso,1,false,body,0);
  float unit=Camera.half(true,aspect,s.zoom);
  glUniform4f(uCam,1/(unit*aspect),1/unit,Camera.center(true,aspect,s.zoom),0);
  glUniform1f(uSmile,(.36f+.60f*a[7])*(1-m.round*.68f));
  glActiveTexture(GL_TEXTURE0);glBindTexture(GL_TEXTURE_2D,tex);
  glBindBuffer(GL_ARRAY_BUFFER,vbo);glBindBuffer(GL_ELEMENT_ARRAY_BUFFER,ibo);
  buffer.position(0);buffer.put(working);buffer.position(0);glBufferData(GL_ARRAY_BUFFER,working.length*4,buffer,GL_STREAM_DRAW);
  glEnableVertexAttribArray(2);glEnableVertexAttribArray(3);
  int first=0,off=0;
  for(int i=0;i<vertices.length;i++){
   glVertexAttribPointer(0,3,GL_FLOAT,false,STRIDE,first);
   glVertexAttribPointer(1,3,GL_FLOAT,false,STRIDE,first+12);
   glVertexAttribPointer(2,2,GL_FLOAT,false,STRIDE,first+24);
   glVertexAttribPointer(3,3,GL_FLOAT,false,STRIDE,first+32);
   glDrawElements(GL_TRIANGLES,counts[i],GL_UNSIGNED_SHORT,off);
   first+=vertices[i]*STRIDE;off+=counts[i]*2;
  }
  glDisableVertexAttribArray(2);glDisableVertexAttribArray(3);
 }
}
