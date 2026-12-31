package ma.lumo.studio;

import android.content.res.AssetManager;
import android.opengl.Matrix;
import static android.opengl.GLES20.*;
import java.nio.*;
import java.io.*;
import static java.lang.Math.*;

/** A single deterministic rig for both the preview and the MediaCodec input surface. */
final class Stage {
 static final int HEAD_W=100,HEAD_H=68;
 static final int SKIN=0x80c252,EAR=0x63a34a,SUIT=0x143756,INK=0x0b253a,TRIM=0x38a7ac,EMIT=0x9effdb;
 interface Capture {void take(float[] m,int color,int kind);}
 Capture capture;
 int left,bottom; AssetManager assets; Snow snow;
 final float[] act=new float[Scene.MOVES.length];
 final Voice.Mouth lips=new Voice.Mouth();
 final float[] root=new float[16],face=new float[16],model=new float[16],inverse=new float[16],normal=new float[16],palm=new float[16];
 Mesh ball,head,detail; int sky,program,uModel,uNormal,uColor,uKind,uCam,uLip,uEye,uExp,uFrame;
 FloatBuffer quad;float seconds;
 static float sinf(float a){return (float)sin(a);}
 static FloatBuffer buf(float[] ar){FloatBuffer b=ByteBuffer.allocateDirect(ar.length*4).order(ByteOrder.nativeOrder()).asFloatBuffer();b.put(ar);b.position(0);return b;}
 static String read(AssetManager am,String file){
  try(InputStream in=am.open(file)){ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[8192];int n;while((n=in.read(b))>0)out.write(b,0,n);return out.toString("UTF-8");}catch(IOException e){throw new RuntimeException(e);}
 }
 static int shader(int type,String src){int s=glCreateShader(type);glShaderSource(s,src);glCompileShader(s);int[] result=new int[1];glGetShaderiv(s,GL_COMPILE_STATUS,result,0);if(result[0]==0)throw new IllegalStateException(glGetShaderInfoLog(s));return s;}
 static int link(AssetManager a,String base){
  int p=glCreateProgram(),v=shader(GL_VERTEX_SHADER,read(a,base+".vert")),f=shader(GL_FRAGMENT_SHADER,read(a,base+".frag"));
  glAttachShader(p,v);glAttachShader(p,f);glBindAttribLocation(p,0,"position");glBindAttribLocation(p,1,"normal");glBindAttribLocation(p,2,"texcoord");glBindAttribLocation(p,3,"info");glLinkProgram(p);
  int[] ok=new int[1];glGetProgramiv(p,GL_LINK_STATUS,ok,0);if(ok[0]==0)throw new IllegalStateException(glGetProgramInfoLog(p));glDeleteShader(v);glDeleteShader(f);return p;
 }
 static final class Mesh {
  int vb,ib,count;
  static double bump(double x,double y,double sx,double sy){return exp(-x*x/(sx*sx)-y*y/(sy*sy));}
  static double[] pos(double u,double v,boolean face){
   double x=sin(u)*cos(v),y=sin(v),z=cos(u)*cos(v);
   if(face){
    x*=.932+.09*y-.17*max(0,-y-.35);
    if(z>0){
     double a=abs(x);
     z+=min(1,z*2)*(.15*bump(x,y+.24,.123,.101)+.06*bump(x,y+.12,.109,.216)+.056*bump(a-.5,y+.291,.23,.191)-.064*bump(a-.38,y+.028,.241,.18)+.105*bump(x,y+.55,.49,.34)+.104*bump(x,y+.79,.31,.2));
    }
   }
   return new double[]{x,y,z};
  }
  Mesh(int w,int h,boolean face){
   float[] v=new float[(w+1)*(h+1)*6];short[] indices=new short[w*h*6];int i=0,k=0;
   for(int r=0;r<=h;r++)for(int c=0;c<=w;c++){
    double u=PI*(2.*c/w-1),t=(r/(double)h-.5)*(PI-.0001);
    double[] x=pos(u,t,face),a=pos(u+.00001,t,face),b=pos(u,t+.00001,face);
    for(int j=0;j<3;j++){v[i++]=(float)x[j];a[j]-=x[j];b[j]-=x[j];}
    double nx=a[1]*b[2]-a[2]*b[1],ny=a[2]*b[0]-a[0]*b[2],nz=a[0]*b[1]-a[1]*b[0],l=sqrt(nx*nx+ny*ny+nz*nz);
    v[i++]=(float)(nx/l);v[i++]=(float)(ny/l);v[i++]=(float)(nz/l);
    if(r<h&&c<w){
     int id=r*(w+1)+c;
     for(int off:new int[]{0,1,w+1,1,w+2,w+1})indices[k++]=(short)(id+off);
    }
   }
   int[] names=new int[2];glGenBuffers(2,names,0);vb=names[0];ib=names[1];
   glBindBuffer(GL_ARRAY_BUFFER,vb);glBufferData(GL_ARRAY_BUFFER,v.length*4,buf(v),GL_STATIC_DRAW);
   ShortBuffer sb=ByteBuffer.allocateDirect(k*2).order(ByteOrder.nativeOrder()).asShortBuffer();sb.put(indices);sb.position(0);
   glBindBuffer(GL_ELEMENT_ARRAY_BUFFER,ib);glBufferData(GL_ELEMENT_ARRAY_BUFFER,k*2,sb,GL_STATIC_DRAW);count=k;
  }
  void draw(){
   glBindBuffer(GL_ARRAY_BUFFER,vb);glBindBuffer(GL_ELEMENT_ARRAY_BUFFER,ib);
   glVertexAttribPointer(0,3,GL_FLOAT,false,24,0);glVertexAttribPointer(1,3,GL_FLOAT,false,24,12);
   glDrawElements(GL_TRIANGLES,count,GL_UNSIGNED_SHORT,0);
  }
 }
 void init(AssetManager assets){
  this.assets=assets;snow=null;sky=link(assets,"sky");program=link(assets,"mesh");uFrame=glGetUniformLocation(sky,"frame");
  uModel=loc("model");uNormal=loc("normalM");uColor=loc("color");uKind=loc("kind");uCam=loc("cam");uLip=loc("lip");uEye=loc("gaze");uExp=loc("emotion");
  head=new Mesh(HEAD_W,HEAD_H,true);ball=new Mesh(32,24,false);detail=new Mesh(16,12,false);
  quad=buf(new float[]{-1,-1,1,-1,-1,1,1,1});
 }
 int loc(String s){return glGetUniformLocation(program,s);}
 static void at(float[] dst,float[] from,float x,float y,float z){
  System.arraycopy(from,0,dst,0,16);Matrix.translateM(dst,0,x,y,z);
 }
 static void turn(float[] a,float pitch,float yaw,float roll){
  if(roll!=0)Matrix.rotateM(a,0,roll,0,0,1);
  if(yaw!=0)Matrix.rotateM(a,0,yaw,0,1,0);
  if(pitch!=0)Matrix.rotateM(a,0,pitch,1,0,0);
 }
 void shape(float[] parent,float x,float y,float z,float rx,float ry,float rz,float rzDeg,int color,int kind){
  at(model,parent,x,y,z);turn(model,0,0,rzDeg);Matrix.scaleM(model,0,rx,ry,rz);draw(color,kind,min(rx,ry)<.13f&&kind!=2?detail:ball);
 }
 void draw(int col,int kind,Mesh mesh){
  if(capture!=null){capture.take(model,col,kind);return;}
  Matrix.invertM(inverse,0,model,0);Matrix.transposeM(normal,0,inverse,0);
  glUniformMatrix4fv(uModel,1,false,model,0);glUniformMatrix4fv(uNormal,1,false,normal,0);
  glUniform1f(uKind,kind);glUniform3f(uColor,((col>>16)&255)/255f,((col>>8)&255)/255f,(col&255)/255f);
  mesh.draw();
 }
 void armPiece(float x,float y,float z,float X,float Y,float Z,float radius,int col){
  float a=X-x,b=Y-y,c=Z-z,L=(float)sqrt(a*a+b*b+c*c);
  at(model,root,(X+x)*.5f,(Y+y)*.5f,(Z+z)*.5f);
  if(abs(a)+abs(b)>1e-5f)Matrix.rotateM(model,0,(float)toDegrees(acos(min(1,c/L))),-b,a,0);
  Matrix.scaleM(model,0,radius,radius,L*.5f+radius*.8f);draw(col,0,ball);
 }
 void arm(int side){
  float s=side,t=seconds;
  float wave=s>0?act[0]:0,point=s<0?act[4]:0,think=s>0?act[15]:0;
  float explain=act[3]*(s<0?.98f:.55f),shrug=act[5],welcome=act[14];
  float up=max(max(wave,point),max(think,max(explain,max(shrug,welcome))));
  float wag=sinf(10*t)*wave;
  float X=s*(.67f+.06f*up),Y=-1.108f+.18f*shrug;
  float ex=s*(.92f+.23f*up-.43f*think+.1f*welcome),ey=-2.12f+.77f*up+.3f*wave+.2f*point+.15f*shrug;
  float hx=s*(1.03f+.24f*up+.12f*wag+.14f*welcome-1.06f*think),hy=-2.94f+2.18f*up+.69f*wave+.52f*point+.25f*shrug+.12f*think+.052f*up*sinf(4.8f*t);
  float hz=.39f+.48f*up+.15f*think;
  shape(root,X,Y,0,.307f,.34f,.329f,0,SUIT,0);
  armPiece(X,Y,0,ex,ey,.26f,.213f,SUIT);
  shape(root,ex,ey,.26f,.203f,.202f,.207f,0,INK,0);
  armPiece(ex,ey,.25f,hx,hy,hz,.178f,SUIT);
  float angle=-s*(10*up+wag*23+45*(explain+welcome+shrug)-49*think+162*(1-up));
  at(palm,root,hx,hy,hz);turn(palm,8*up,side*15,angle);
  shape(palm,0,-.05f,0,.176f,.066f,.166f,0,TRIM,0);
  shape(palm,0,.133f,0,.19f,.208f,.123f,0,SKIN,0);
  for(int j=0;j<4;j++){
   float r=j-1.5f;
   float curl=Voice.clamp((j>0?max(point,think):0)+.17f*explain);
   float len=(.142f-(j==3?.046f:j==1?0:.02f))*(1-.52f*curl);
   shape(palm,s*r*(.086f+.012f*wave),.211f+len*.77f-.069f*curl,.014f+.104f*curl,.048f,len,.054f,-s*r*10,SKIN,0);
  }
  shape(palm,-s*(.19f-.07f*point),.13f+.056f*point,.072f+.067f*point,.071f,.141f,.068f,s*(42-83*point),SKIN,0);
 }
 static float blink(float t){float m=(t+.11f)%3.69f;return Voice.clamp(1-abs(m-2.62f)/.111f);}
 void render(Scene scene,int ms,float clock,int width,int height){
  if(width<=0||height<=0)return;
  seconds=clock;float t=seconds,aspect=width/(float)height;
  glViewport(left,bottom,width,height);glClearColor(0,0,0,0);glClear(GL_DEPTH_BUFFER_BIT|GL_COLOR_BUFFER_BIT);
  glDisable(GL_DEPTH_TEST);glDisable(GL_CULL_FACE);glUseProgram(sky);
  glBindBuffer(GL_ARRAY_BUFFER,0);glBindBuffer(GL_ELEMENT_ARRAY_BUFFER,0);glEnableVertexAttribArray(0);glDisableVertexAttribArray(1);
  glVertexAttribPointer(0,2,GL_FLOAT,false,0,quad);glUniform4f(uFrame,t,aspect,scene.theme,0);if(scene.theme!=4)glDrawArrays(GL_TRIANGLE_STRIP,0,4);
  glUseProgram(program);glEnable(GL_DEPTH_TEST);glEnable(GL_CULL_FACE);glEnableVertexAttribArray(1);
  scene.actions(ms,act);scene.voice.sample(ms,scene,lips);
  if(scene.snow){
   if(snow==null)snow=new Snow(assets);
   snow.draw(scene,act,lips,t,aspect);return;
  }
  float unit=Camera.half(false,aspect,scene.zoom);
  glUniform4f(uCam,1/(unit*aspect),1/unit,-Camera.center(false,aspect,scene.zoom),0);
  glUniform4f(uLip,lips.gap,lips.width,lips.teeth,lips.round);
  glUniform4f(uExp,.36f+.62f*act[7],act[10]+.23f*act[13],lips.tongue,0);
  lumo(scene,ms,t);
 }
 void lumo(Scene scene,int ms,float t){
  seconds=t;
  float breath=sinf(t*2.65f),v=scene.natural(ms)?lips.level:0;
  Matrix.setIdentityM(root,0);Matrix.translateM(root,0,.024f*sinf(t*1.36f),.022f*breath-.19f*act[6],0);
  turn(root,act[6]*9,3*sinf(t*1.43f),1.25f*sinf(t*1.51f));
  shape(root,0,-.64f,0,.34f,.53f,.32f,0,EAR,0);
  shape(root,0,-1.99f,0,.92f,1.39f,.486f,0,SUIT,3);
  shape(root,0,-2.75f,-.045f,.745f,.814f,.409f,0,SUIT,0);
  for(int side=-1;side<=1;side+=2){
   float x=side*.458f;
   shape(root,side*.385f,-3.69f,0,.36f,.795f,.358f,side*5,SUIT,0);
   shape(root,x,-4.24f,0,.294f,.31f,.301f,0,INK,0);
   shape(root,x,-4.223f,.23f,.249f,.249f,.113f,0,0x21526c,0);
   shape(root,x,-4.74f,-.04f,.301f,.591f,.295f,0,SUIT,0);
   shape(root,x,-4.96f,0,.312f,.135f,.317f,0,INK,0);
   shape(root,x,-4.939f,0,.315f,.062f,.32f,0,TRIM,0);
   shape(root,x,-5.18f,0,.32f,.282f,.347f,0,INK,0);
   shape(root,1.06f*x,-5.447f,.13f,.395f,.124f,.542f,0,INK,0);
   shape(root,1.06f*x,-5.388f,.13f,.398f,.107f,.541f,0,TRIM,0);
   shape(root,1.06f*x,-5.292f,.15f,.394f,.225f,.541f,0,0x1d4865,0);
   shape(root,x,-5.137f,.367f,.146f,.038f,.048f,0,EMIT,4);
  }
  shape(root,0,-2.89f,0,.762f,.17f,.458f,0,INK,0);shape(root,0,-2.89f,.456f,.132f,.084f,.04f,0,TRIM,0);
  shape(root,0,-.775f,.0f,.477f,.153f,.401f,0,INK,0);
  shape(root,0,-.733f,.0f,.45f,.115f,.38f,0,TRIM,0);
  shape(root,0,-1.51f,.473f,.138f,.138f,.058f,0,INK,0);
  shape(root,0,-1.51f,.534f,.071f,.071f,.016f,0,EMIT,4);
  at(face,root,0,.445f+.025f*breath-.062f*act[1]+.029f*v,0);
  float look=act[12]-act[11];
  turn(face,1.8f*sinf(t*2.31f)+14*act[1]+21*act[6]-5*act[10]+4*act[13]+1.8f*v,4*sinf(t*1.48f)+18*act[2]+22*look,1.8f*sinf(t*1.7f)+5*act[0]-8*act[15]+2*act[9]);
  for(int s=-1;s<=1;s+=2){
   shape(face,s*.908f,-.133f,-.05f,.218f,.35f,.14f,-s*27,SKIN,0);
   shape(face,s*.972f,-.137f,.045f,.104f,.224f,.068f,-s*26,EAR,5);
  }
  at(model,face,0,0,0);Matrix.scaleM(model,0,1,1,.875f);draw(SKIN,1,head);
  for(int s=-1;s<=1;s+=2){
   float eye=max(.03f,1-max(blink(t),max(act[8],s<0?act[9]:0))+.105f*act[10]-.11f*act[7]);
   float dx=.118f*look+.026f*sinf(t*1.5f);
   if(capture==null)glUniform4f(uEye,dx-.036f*s,.115f*act[15]-.023f+.02f*sinf(2*t),t,eye);
   shape(face,s*.379f,-.047f,.748f,.245f,.239f*eye,.133f,0,0x213021,5);
   if(eye>.13f||capture!=null)shape(face,s*.379f+(capture==null?0:dx*.12f),-.053f,.77f,.225f,.218f*eye,eye>.13f?.138f:.02f,0,0,2);
  }
  arm(-1);arm(1);
 }
}
