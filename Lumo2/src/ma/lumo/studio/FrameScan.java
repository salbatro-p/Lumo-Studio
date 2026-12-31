package ma.lumo.studio;

import android.content.res.AssetManager;
import java.util.*;
import static java.lang.Math.*;

/**
 * LM-005. Orthographic bounds at exactly the frame times used by both raster exporters.
 * Use the renderer's transforms off the GL thread, never a fixed neutral pose.
 */
final class FrameScan {
 static final float SAFE=.05f;
 static final class Bounds {
  float left=Float.POSITIVE_INFINITY,right=Float.NEGATIVE_INFINITY;
  float bottom=Float.POSITIVE_INFINITY,top=Float.NEGATIVE_INFINITY;
  void add(float l,float r,float b,float t){
   left=min(left,l);right=max(right,r);bottom=min(bottom,b);top=max(top,t);
  }
  void include(Bounds other){add(other.left,other.right,other.bottom,other.top);}
  float margin(float half,float center,float aspect){
   return .5f-.5f*max(max(-left,right)/aspect,max(center-bottom,top-center))/half;
  }
  float margin(boolean snow,float aspect,float zoom){
   return margin(Camera.half(snow,aspect,zoom),Camera.center(snow,aspect,zoom),aspect);
  }
  // The norm of each row of the model transform gives the exact projected
  // radius of the enclosing ellipsoid for LUMO's body and limbs.
  void ellipsoid(float[] m){
   float dx=extent(m,0),dy=extent(m,1);
   add(m[12]-dx,m[12]+dx,m[13]-dy,m[13]+dy);
  }
  private static float extent(float[] m,int i){
   return (float)sqrt(m[i]*m[i]+m[i+4]*m[i+4]+m[i+8]*m[i+8]);
  }
  void lumoFace(float[] m,Voice.Mouth lips){
   float[] points=Head.points;
   for(int j=0;j<points.length;j+=5){
    float x=points[j],y=points[j+1]-points[j+3]*lips.gap,z=points[j+2]+points[j+4]*lips.round;
    float u=m[0]*x+m[4]*y+m[8]*z+m[12],v=m[1]*x+m[5]*y+m[9]*z+m[13];
    add(u,u,v,v);
   }
  }
 }
 // Share mesh coordinates with Stage and apply the jaw displacement of mesh.vert.
 private static final class Head {
  static final float[] points=new float[(Stage.HEAD_W+1)*(Stage.HEAD_H+1)*5];
  static float smooth(float edge,float end,float value){
   float x=Voice.clamp((value-edge)/(end-edge));return x*x*(3-2*x);
  }
  static {
   int index=0;
   for(int r=0;r<=Stage.HEAD_H;r++)for(int c=0;c<=Stage.HEAD_W;c++){
    double[] p=Stage.Mesh.pos(PI*(2.*c/Stage.HEAD_W-1),(r/(double)Stage.HEAD_H-.5)*(PI-.0001),true);
    float jaw=smooth(.18f,.93f,-(float)p[1]);
    for(double q:p)points[index++]=(float)q;
    points[index++]=.068f*jaw;points[index++]=.046f*jaw*smooth(.1f,.8f,(float)p[2]);
   }
  }
 }
 static final class Result {
  final int count,at,unsafe;
  final float margin,suggested;
  final boolean full;
  Result(Bounds[] poses,Bounds[] body,boolean snow,boolean full,int fps,float aspect,float zoom){
   count=poses.length;this.full=full;
   Bounds union=new Bounds();
   int worst=0,warnings=0;float low=Float.POSITIVE_INFINITY;
   for(int i=0;i<count;i++){
    float value=poses[i].margin(snow,aspect,zoom);
    if(!Float.isFinite(value))throw new IllegalStateException("Invalid pose bounds");
    if(value<low){worst=i;low=value;}
    if(value<SAFE)warnings++;
    union.include(poses[i]);
   }
   margin=low;at=1000*worst/fps;unsafe=warnings;
   float proposal=zoom;
   if(warnings>0){
    proposal=0;
    for(int step=(int)floor(zoom*100);step>=30;step--){
     float z=step*.01f;
     // A repair crossing into full-body mode must protect the limbs as well.
     if(!full&&step==50)for(Bounds pose:body)union.include(pose);
     if(union.margin(snow,aspect,z)>=SAFE){proposal=z;break;}
    }
   }
   suggested=proposal;
  }
 }
 final Bounds[] body,head;
 final boolean snow;
 final int fps;
 FrameScan(AssetManager assets,Scene scene,int fps,int length,Movie job,Movie.Progress progress){
  this.fps=fps;snow=scene.snow;
  int n=(length*fps+999)/1000;
  body=new Bounds[n];head=new Bounds[n];
  Stage stage=new Stage();
  SnowBounds rig=snow?new SnowBounds(new Snow(Snow.read(assets),null)):null;
  int prev=-1;
  for(int i=0;i<n;i++){
   if(job.cancel)throw new java.util.concurrent.CancellationException();
   int at=(int)(1000L*i/fps);
   float t=i/(float)fps;
   scene.actions(at,stage.act);scene.voice.sample(at,scene,stage.lips);
   Bounds all=body[i]=new Bounds(),face=head[i]=new Bounds();
   if(snow){
    rig.pose(scene,stage.act,stage.lips,t,all,face);
   }else{
    stage.capture=(matrix,color,kind)->{
     if(kind==1){face.lumoFace(matrix,stage.lips);all.include(face);}
     else all.ellipsoid(matrix);
    };
    stage.lumo(scene,at,t);
   }
   int percent=(i+1)*100/n;if(percent!=prev){progress.update(percent);prev=percent;}
  }
 }
 Result check(float aspect,float zoom){
  boolean full=zoom<=.5f;
  return new Result(full?body:head,body,snow,full,fps,aspect,zoom);
 }

 /**
  * Snow has 62,982 vertices. Partition the baked mesh once. Each cell encloses
  * its vertices and all weighted morph displacements, including unchanged vertices.
  * Project the support of each box at both extremes of its skin weights. The
  * shader is affine at each weight, so both extremes enclose the complete blend.
  */
 private static final class SnowBounds {
  final Snow rig;
  final Cell[] cells;
  final Map<String,Delta[]> deltas=new HashMap<>();
  SnowBounds(Snow rig){
   this.rig=rig;
   Map<Integer,Cell> bins=new HashMap<>();
   Cell[] owners=new Cell[rig.base.length/11];
   for(int k=0;k<rig.base.length;k+=11){
    float x=rig.base[k],y=rig.base[k+1],z=rig.base[k+2],weight=rig.base[k+10];
    int key=((int)floor((x+1)*8)*64+(int)floor((y+1)*16))*32+(int)floor((z+1)*8);
    key=key*3+(weight==0?0:weight==1?1:2);
    Cell cell=bins.get(key);
    if(cell==null){cell=new Cell();bins.put(key,cell);}
    cell.add(x,y,z);cell.w0=min(cell.w0,weight);cell.w1=max(cell.w1,weight);
    cell.skin|=rig.base[k+8]<3.5f;
    owners[k/11]=cell;
   }
   cells=bins.values().toArray(new Cell[0]);
   for(Map.Entry<String,Snow.Shape> entry:rig.shapes.entrySet()){
    Snow.Shape shape=entry.getValue();Map<Cell,Delta> byCell=new HashMap<>();
    for(int j=0;j<shape.id.length;j++){
     Cell cell=owners[shape.id[j]/11];Delta d=byCell.get(cell);
     if(d==null){d=new Delta(cell);byCell.put(cell,d);}
     d.add(shape.delta[j*6],shape.delta[j*6+1],shape.delta[j*6+2]);
    }
    deltas.put(entry.getKey(),byCell.values().toArray(new Delta[0]));
   }
  }
  void pose(Scene s,float[] act,Voice.Mouth lips,float t,Bounds all,Bounds face){
   rig.animate(s,act,lips,t);
   for(Cell cell:cells)cell.reset();
   for(Map.Entry<String,Float> mix:rig.weights.entrySet()){
    float weight=mix.getValue();for(Delta d:deltas.get(mix.getKey()))d.apply(weight);
   }
   for(Cell cell:cells)cell.project(rig.head,rig.body,all,face);
  }
 }
 private static class Box {
  float x0,y0,z0,x1,y1,z1;
  void add(float x,float y,float z){
   x0=min(x0,x);x1=max(x1,x);y0=min(y0,y);y1=max(y1,y);z0=min(z0,z);z1=max(z1,z);
  }
 }
 private static final class Delta extends Box {
  final Cell cell;
  Delta(Cell cell){this.cell=cell;}
  void apply(float weight){
   cell.dx0+=weight*x0;cell.dx1+=weight*x1;
   cell.dy0+=weight*y0;cell.dy1+=weight*y1;
   cell.dz0+=weight*z0;cell.dz1+=weight*z1;
  }
 }
 private static final class Cell extends Box {
  float w0=1,w1,dx0,dx1,dy0,dy1,dz0,dz1;
  boolean skin;
  Cell(){x0=y0=z0=Float.POSITIVE_INFINITY;x1=y1=z1=Float.NEGATIVE_INFINITY;}
  void reset(){dx0=dx1=dy0=dy1=dz0=dz1=0;}
  void project(float[] h,float[] b,Bounds all,Bounds face){
   // The mouth smile offset is bounded by 0.26*max(x*exp(-225*x*x)) and 0.027.
   boolean smile=skin&&z1+dz1>.11f&&y0+dy0<1.70f&&y1+dy1>1.36f;
   float smileX=smile?.0075f:0,smileY=smile?.027f:0;
   float x=(x0+dx0+x1+dx1)*.5f,y=(y0+dy0+y1+dy1)*.5f,z=(z0+dz0+z1+dz1)*.5f;
   float rx=(x1+dx1-x0-dx0)*.5f,ry=(y1+dy1-y0-dy0)*.5f,rz=(z1+dz1-z0-dz0)*.5f;
   for(int row=0;row<2;row++){
    float a=b[row],c=b[row+4],d=b[row+8];
    float u=a*h[0]+c*h[1]+d*h[2]-a,v=a*h[4]+c*h[5]+d*h[6]-c,q=a*h[8]+c*h[9]+d*h[10]-d;
    float off=b[row+12]+(row==1?1.1f:0)-c*1.1f;
    float lower=Float.POSITIVE_INFINITY,upper=Float.NEGATIVE_INFINITY;
    for(int j=0;j<(w0==w1?1:2);j++){
     float w=j==0?w0:w1;
     float mx=a+w*u,my=c+w*v,mz=d+w*q;
     float origin=off-w*(v*1.503f+q*.01f);
     float mid=mx*x+my*y+mz*z+origin;
     float radius=abs(mx)*rx+abs(my)*ry+abs(mz)*rz+abs(a)*smileX+abs(c)*smileY+.00001f;
     lower=min(lower,mid-radius);upper=max(upper,mid+radius);
    }
    include(all,row,lower,upper);
    if(w1>0&&y1>=1.39f)include(face,row,lower,upper);
   }
  }
  static void include(Bounds bounds,int row,float l,float r){
   if(row==0){bounds.left=min(bounds.left,l);bounds.right=max(bounds.right,r);}
   else{bounds.bottom=min(bounds.bottom,l);bounds.top=max(bounds.top,r);}
  }
 }
}
