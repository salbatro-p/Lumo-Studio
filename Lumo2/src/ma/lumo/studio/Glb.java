package ma.lumo.studio;
import android.opengl.Matrix;
import java.io.*;
import java.nio.*;
import java.util.*;
import org.json.*;
import static java.lang.Math.*;

/** Self-contained, Y-up glTF 2.0 file. No lights, camera, backdrop or external dependencies. */
final class Glb {
 final JSONArray views=new JSONArray(),acc=new JSONArray(),nodes=new JSONArray(),meshes=new JSONArray(),materials=new JSONArray(),samplers=new JSONArray(),channels=new JSONArray(),roots=new JSONArray();
 final JSONObject doc;
 final RandomAccessFile bin;
 final Scene scene;
 final int count,clock;
 final Movie task;
 final Movie.Progress progress;
 final float[] time,act=new float[16];
 final Voice.Mouth mouth=new Voice.Mouth();
 static JSONObject obj(Object... pairs)throws JSONException{
  JSONObject o=new JSONObject();for(int i=0;i<pairs.length;i+=2)o.put((String)pairs[i],pairs[i+1]);return o;
 }
 static JSONArray list(Object... values){
  JSONArray a=new JSONArray();for(Object v:values)a.put(v);return a;
 }
 static int push(JSONArray a,Object v){int ix=a.length();a.put(v);return ix;}
 static ByteBuffer buf(int len){return ByteBuffer.allocate(len).order(ByteOrder.LITTLE_ENDIAN);}
 static byte[] bytes(float[] data){ByteBuffer b=buf(data.length*4);b.asFloatBuffer().put(data);return b.array();}
 static int pad(int len){return (4-(len&3))&3;}
 int blob(byte[] bytes)throws Exception{
  int off=(int)bin.getFilePointer();bin.write(bytes);bin.write(new byte[pad(bytes.length)]);
  return push(views,obj("buffer",0,"byteOffset",off,"byteLength",bytes.length));
 }
 int acc(int view,int component,int n,String shape)throws Exception{
  return push(acc,obj("bufferView",view,"componentType",component,"count",n,"type",shape));
 }
 static void interval(JSONObject a,float[] x,int stride,boolean zero)throws Exception{
  JSONArray lo=new JSONArray(),hi=new JSONArray();
  for(int i=0;i<stride;i++){
   float l=zero?0:x[i],h=l;
   for(int j=i;j<x.length;j+=stride){l=min(l,x[j]);h=max(h,x[j]);}
   lo.put((double)l);hi.put((double)h);
  }
  a.put("min",lo).put("max",hi);
 }
 int f(float[] x,int stride,boolean bounds)throws Exception{
  int id=acc(blob(bytes(x)),5126,x.length/stride,stride==16?"MAT4":stride==1?"SCALAR":"VEC"+stride);
  if(bounds)interval(acc.getJSONObject(id),x,stride,false);
  return id;
 }
 int sparse(int n,int idx,float[] x,boolean bounds)throws Exception{
  JSONObject a=obj("count",n,"componentType",5126,"type","VEC3",
   "sparse",obj("count",x.length/3,"indices",obj("bufferView",idx,"componentType",5125),"values",obj("bufferView",blob(bytes(x)))));
  if(bounds)interval(a,x,3,true);
  return push(acc,a);
 }
 Glb(RandomAccessFile b,Scene s,int fps,int duration,Movie control,Movie.Progress cb)throws Exception{
  scene=s;bin=b;task=control;progress=cb;
  String credit=s.snow?"Snow by Blender Studio, https://studio.blender.org/characters/snow/ CC BY 4.0 https://creativecommons.org/licenses/by/4.0/ . Mobile adaptation and animation in LUMO Studio.":"LUMO Studio";
  doc=obj("asset",obj("version","2.0","generator","LUMO Studio 2","copyright",credit),"scene",0,"scenes",list(obj("name",s.actor(),"nodes",roots)),
   "nodes",nodes,"meshes",meshes,"bufferViews",views,"accessors",acc,"materials",materials,
   "animations",list(obj("name",s.actor()+" Performance","samplers",samplers,"channels",channels)));
  count=(fps*duration+999)/1000+1;time=new float[count];
  for(int i=0;i<count;i++)time[i]=min(i/(float)fps,duration/1000f);
  clock=f(time,1,true);
  doc.put("extras",obj("frameRate",fps,"durationMs",duration));
 }
 void sample(int i)throws IOException{
  if(task.cancel)throw new InterruptedIOException();
  int ms=(int)(time[i]*1000+.0001f);scene.actions(ms,act);scene.voice.sample(ms,scene,mouth);
  if(i%10==0)progress.update(15+65*i/count);
 }
 void channel(int node,String path,float[] data,int stride)throws Exception{
  int id=push(samplers,obj("input",clock,"output",f(data,stride,false),"interpolation","LINEAR"));
  channels.put(obj("sampler",id,"target",obj("node",node,"path",path)));
 }
 void trs(int node,String path,float[] x,int stride)throws Exception{
  JSONArray initial=new JSONArray();
  for(int j=0;j<stride;j++)initial.put((double)x[j]);
  nodes.getJSONObject(node).put(path,initial);
  for(int i=stride;i<x.length;i++)if(abs(x[i]-x[i%stride])>.000001f){channel(node,path,x,stride);break;}
 }
 static float len(float[] a,int j){return (float)sqrt(a[j]*a[j]+a[j+1]*a[j+1]+a[j+2]*a[j+2]);}
 static void rotation(float[] m,float[] out,int k,float a,float b,float c){
  float xx=m[0]/a,xy=m[4]/b,xz=m[8]/c,yx=m[1]/a,yy=m[5]/b,yz=m[9]/c,zx=m[2]/a,zy=m[6]/b,zz=m[10]/c;
  float x,y,z,w,t=xx+yy+zz;
  if(t>0){float u=2*(float)sqrt(1+t);w=u/4;x=(zy-yz)/u;y=(xz-zx)/u;z=(yx-xy)/u;}
  else if(xx>yy&&xx>zz){float u=2*(float)sqrt(1+xx-yy-zz);x=u/4;w=(zy-yz)/u;y=(xy+yx)/u;z=(xz+zx)/u;}
  else if(yy>zz){float u=2*(float)sqrt(1+yy-xx-zz);y=u/4;w=(xz-zx)/u;x=(xy+yx)/u;z=(yz+zy)/u;}
  else{float u=2*(float)sqrt(1+zz-xx-yy);z=u/4;w=(yx-xy)/u;x=(xz+zx)/u;y=(yz+zy)/u;}
  float r=1/(float)sqrt(x*x+y*y+z*z+w*w);
  if(k>=4&&x*out[k-4]+y*out[k-3]+z*out[k-2]+w*out[k-1]<0)r=-r;
  out[k]=x*r;out[k+1]=y*r;out[k+2]=z*r;out[k+3]=w*r;
 }
 static float lin(int rgb,int shift){return (float)pow(((rgb>>shift)&255)/255f,2.2);}
 static void color(float[] data,int i,int rgb,float ao){
  for(int j=0;j<3;j++)data[3*i+j]=min(1,lin(rgb,16-8*j)*ao);
 }
 static int eyeColor(int k){return new int[]{0xd7cfbf,0x327275,0x0e0915,0xf2e5d0,0x8d2830,0xd24650}[k-7];}
 void snow(byte[] rig,byte[] jpg)throws Exception{
  Snow p=new Snow(rig,null);
  int n=p.base.length/11;
  float[] pos=new float[n*3],norm=new float[n*3],uv=new float[n*2],col=new float[n*3],weight=new float[n*4];
  byte[] joints=new byte[n*4];
  for(int j=0;j<n;j++){
   int t=j*11;System.arraycopy(p.base,t,pos,j*3,3);System.arraycopy(p.base,t+3,norm,j*3,3);
   int kind=(int)p.base[t+8];float ao=min(1,p.base[t+9]);
   float l=len(norm,j*3);if(l>0)for(int k=0;k<3;k++)norm[j*3+k]/=l;else norm[j*3+1]=1;
   uv[2*j]=p.base[t+6];uv[2*j+1]=p.base[t+7];
   if(kind>=7)color(col,j,eyeColor(kind),ao);
   else color(col,j,kind==1?0x824f49:kind==2?0xb3695f:kind==3?0xce7968:0xffffff,ao);
   if(p.base[t+10]>0)joints[4*j+1]=1;weight[4*j+1]=p.base[t+10];weight[4*j]=1-weight[j*4+1];
  }
  JSONObject attrs=obj("POSITION",f(pos,3,true),"NORMAL",f(norm,3,false),"TEXCOORD_0",f(uv,2,false),"COLOR_0",f(col,3,false),
    "JOINTS_0",acc(blob(joints),5121,n,"VEC4"),"WEIGHTS_0",f(weight,4,false));
  doc.put("images",list(obj("bufferView",blob(jpg),"mimeType","image/jpeg"))).put("textures",list(obj("source",0)));
  JSONArray primitives=new JSONArray(),targets=new JSONArray(),names=new JSONArray(),defaults=new JSONArray();
  for(int group=0;group<2;group++){
   JSONObject paint=obj("roughnessFactor",group==0?.66:.35,"metallicFactor",0);
   if(group==0)paint.put("baseColorTexture",obj("index",0));
   materials.put(obj("name",group==0?"Snow atlas":"Eyes and mouth","pbrMetallicRoughness",paint,"doubleSided",true));
   int first=0,index=0;ByteBuffer ib=buf(p.elem.capacity()*2);
   for(int j=0;j<p.vertices.length;j++){
    if((j>=3&&j<=8)==(group==1))
     for(int k=0;k<p.counts[j];k++)ib.putInt(first+(p.elem.getShort(2*(index+k))&65535));
    first+=p.vertices[j];index+=p.counts[j];
   }
   int ix=acc(blob(Arrays.copyOf(ib.array(),ib.position())),5125,ib.position()/4,"SCALAR");
   JSONObject selected=attrs;
   if(group==1){selected=new JSONObject(attrs.toString());selected.remove("TEXCOORD_0");}
   primitives.put(obj("attributes",selected,"indices",ix,"material",group,"targets",targets));
  }
  for(Map.Entry<String,Snow.Shape> entry:p.shapes.entrySet()){
   if(task.cancel)throw new InterruptedIOException();
   Snow.Shape a=entry.getValue();int count=a.id.length;
   ByteBuffer ix=buf(count*4);float[] xyz=new float[count*3],normal=new float[count*3];
   for(int j=0;j<count;j++){
    ix.putInt(a.id[j]/11);System.arraycopy(a.delta,6*j,xyz,j*3,3);System.arraycopy(a.delta,j*6+3,normal,j*3,3);
   }
   int idx=blob(ix.array());
   targets.put(obj("POSITION",sparse(n,idx,xyz,true),"NORMAL",sparse(n,idx,normal,false)));names.put(entry.getKey());defaults.put(0);
  }
  // A separate smile target preserves the curved mouth corners in the portable rig.
  float[] smile=new float[n*3];
  for(int j=0;j<n;j++){
   int a=j*11;if(p.base[a+8]>3||pos[j*3+2]<=.11f)continue;
   float x=pos[j*3],y=pos[j*3+1]-1.532f,z=Voice.clamp((abs(x)-.004f)/.039f),q=(float)exp(-225*x*x-1521*y*y);
   smile[3*j]=.26f*q*x;smile[3*j+1]=.027f*q*z*z*(3-2*z);
  }
  targets.put(obj("POSITION",f(smile,3,true)));names.put("Smile");defaults.put(0);
  meshes.put(obj("name","Snow","primitives",primitives,"weights",defaults,"extras",obj("targetNames",names)));
  nodes.put(obj("name","Snow","mesh",0,"skin",0));
  nodes.put(obj("name","Torso","children",list(2)));
  nodes.put(obj("name","Head","translation",list(0,.403,.01)));
  roots.put(0);roots.put(1);
  float[] ibm=new float[32];Matrix.setIdentityM(ibm,0);Matrix.setIdentityM(ibm,16);
  ibm[13]=-1.10f;ibm[29]=-1.503f;ibm[30]=-.01f;
  doc.put("skins",list(obj("joints",list(1,2),"inverseBindMatrices",f(ibm,16,false),"skeleton",1)));
  float[] track=new float[count*names.length()],tr=new float[count*3],rb=new float[count*4],rh=new float[count*4];
  for(int i=0;i<count;i++){
   sample(i);p.animate(scene,act,mouth,time[i]);int j=i*names.length();
   for(String key:p.shapes.keySet()){Float v=p.weights.get(key);track[j++]=v==null?0:v;}
   track[j]=(.36f+.6f*act[7])*(1-mouth.round*.68f);
   for(int c=0;c<3;c++)tr[i*3+c]=p.body[12+c]+(c==1?1.1f:0);
   rotation(p.body,rb,i*4,1,1,1);rotation(p.head,rh,i*4,1,1,1);
  }
  channel(0,"weights",track,1);trs(1,"translation",tr,3);trs(1,"rotation",rb,4);trs(2,"rotation",rh,4);
 }
 // Native procedural LUMO. The same drawing calls drive animated mesh nodes.
 class Piece {
  final float[] pos=new float[count*3],rot=new float[count*4],size=new float[count*3];
  final int rgb,kind;
  Piece(int color,int surface){rgb=color;kind=surface;}
  void at(int i,float[] model){
   int k=i*3;System.arraycopy(model,12,pos,k,3);
   float x=size[k]=len(model,0),y=size[k+1]=len(model,4),z=size[k+2]=len(model,8);
   rotation(model,rot,4*i,x,y,z);
  }
  void commit(int parent,int geo,String name)throws Exception{
   int node=push(nodes,obj("name",name,"mesh",geo));nodes.getJSONObject(parent).getJSONArray("children").put(node);
   trs(node,"translation",pos,3);trs(node,"rotation",rot,4);trs(node,"scale",size,3);
  }
 }
 int objectMesh(String name,float[] x,float[] normal,float[] color,ByteBuffer indices,int paint,JSONArray targets,JSONArray names)throws Exception{
  JSONObject attrs=obj("POSITION",f(x,3,true),"NORMAL",f(normal,3,false),"COLOR_0",f(color,3,false));
  JSONObject pr=obj("attributes",attrs,"indices",acc(blob(indices.array()),5123,indices.capacity()/2,"SCALAR"),"material",paint);
  JSONObject mesh=obj("name",name,"primitives",list(pr));
  if(targets!=null){
   pr.put("targets",targets);JSONArray weights=new JSONArray();for(int i=0;i<names.length();i++)weights.put(0);
   mesh.put("weights",weights).put("extras",obj("targetNames",names));
  }
  return push(meshes,mesh);
 }
 int solid(int rgb,int kind)throws Exception{
  boolean face=kind==1,eye=kind==2;
  int w=face?142:eye?90:kind==3?52:24,h=face?114:eye?72:kind==3?50:16;
  float[] pos=new float[(w+1)*(h+1)*3],norm=new float[pos.length],col=new float[pos.length];
  ByteBuffer indices=buf(w*h*12);
  for(int r=0;r<=h;r++)for(int c=0;c<=w;c++){
   int id=r*(w+1)+c;
   double u=PI*(2.*c/w-1),t=(r/(double)h-.5)*(PI-.0001);
   double[] v=Stage.Mesh.pos(u,t,face),a=Stage.Mesh.pos(u+.00001,t,face),b=Stage.Mesh.pos(u,t+.00001,face);
   for(int j=0;j<3;j++){pos[id*3+j]=(float)v[j];a[j]-=v[j];b[j]-=v[j];}
   double nx=a[1]*b[2]-a[2]*b[1],ny=a[2]*b[0]-a[0]*b[2],nz=a[0]*b[1]-a[1]*b[0],l=sqrt(nx*nx+ny*ny+nz*nz);
   norm[id*3]=(float)(nx/l);norm[id*3+1]=(float)(ny/l);norm[id*3+2]=(float)(nz/l);
   double x=v[0],y=v[1],q=abs(x),z=v[2];
   int color=rgb;
   if(eye){
    double radius=hypot(x,y);
    color=z<0||radius>.91?0x48132c:radius<.51?0x170c23:y<-.3?0xff4b26:0xd82739;
    if(z>0&&(hypot(x+.213,y-.34)<.146||hypot(x-.135,y-.153)<.068||hypot(x-.38,y+.51)<.05))color=0xfffdf1;
   }
   if(face&&z>.05){
    double arm=(q-.395)/.226;
    if(abs(arm)<1&&abs(y-.252-.064*(1-arm*arm)+.032*arm)<.031)color=0x163e28;
    if(hypot(q-.067,(y+.302)*1.5)<.025)color=0x4d7e39;
    if(hypot(q-.51,y+.277)<.014||hypot(q-.59,y+.26)<.014||hypot(q-.565,y+.311)<.015)color=0xe5d675;
   }
   if(kind==3&&z>0&&min(abs(y*.98-q*.63-.398),abs(y*.98-q*.63-.52))<.026)color=0x43829e;
   color(col,id,color,1);
   if(r<h&&c<w)for(int d:new int[]{0,1,w+1,1,w+2,w+1})indices.putShort((short)(id+d));
  }
  return objectMesh(face?"Head":eye?"Iris":"Part",pos,norm,col,indices,eye?1:0,null,null);
 }
 static final int SEG=44;
 // Three curved ribbons follow the local cheek surface. Their boundaries share the same vertices.
 static float[] contour(float open,float width,float round,float teeth,float tongue,float smile){
  float[] pos=new float[(SEG+1)*6*3];
  for(int r=0;r<3;r++)for(int c=0;c<=SEG;c++){
   float u=2f*c/SEG-1,taper=(float)pow(max(0,1-u*u),.70);
   float x=.307f*width*1.045f*u;
   float line=-.508f+(.069f+.021f*smile-.052f*round)*u*u;
   float top=line+(.012f+.045f*open)*taper,low=line-(.012f+.133f*open)*taper;
   float[] y={low,low+tongue*.075f*taper,top-teeth*.07f*taper,top};
   for(int k=0;k<2;k++){
    int id=((r*(SEG+1)+c)*2+k)*3;float h=y[r+k];
    double lat=asin(h),lon=asin(x/((.932+.44*h)*cos(lat)));
    pos[id]=x;pos[id+1]=h;pos[id+2]=(float)Stage.Mesh.pos(lon,lat,true)[2]+.019f;
   }
  }
  return pos;
 }
 int lips()throws Exception{
  float[] rest=contour(0,1,0,0,0,0),normal=new float[rest.length],col=new float[rest.length];ByteBuffer ib=buf(3*SEG*12);
  for(int r=0;r<3;r++)for(int c=0;c<=SEG;c++){
   int ix=(r*(SEG+1)+c)*2;
   for(int j=ix;j<ix+2;j++){color(col,j,r==0?0xef627c:r==1?0x240916:0xfff1db,1);normal[j*3+2]=1;}
   if(c<SEG)for(int d:new int[]{0,2,1,2,3,1})ib.putShort((short)(ix+d));
  }
  JSONArray targets=new JSONArray();
  for(float[] q:new float[][]{contour(1,1,0,0,0,0),contour(0,1.19f,0,0,0,0),contour(0,.48f,0,0,0,0),contour(0,1,1,0,0,0),contour(0,1,0,1,0,0),contour(0,1,0,0,1,0),contour(0,1,0,0,0,1)}){
   for(int j=0;j<rest.length;j++)q[j]-=rest[j];
   targets.put(obj("POSITION",f(q,3,true)));
  }
  return objectMesh("Speech",rest,normal,col,ib,0,targets,list("Jaw","Wide","Narrow","Round","Teeth","Tongue","Smile"));
 }
 void lumo()throws Exception{
  materials.put(obj("name","Suit and skin","doubleSided",true,"pbrMetallicRoughness",obj("metallicFactor",0,"roughnessFactor",.58)));
  materials.put(obj("name","Iris","pbrMetallicRoughness",obj("metallicFactor",0,"roughnessFactor",.23)));
  roots.put(push(nodes,obj("name","LUMO","children",new JSONArray(),"scale",list(.25,.25,.25),"translation",list(0,1.397,0))));
  ArrayList<Piece> parts=new ArrayList<>();Stage stage=new Stage();int[] tick={0,0};
  stage.capture=(m,rgb,kind)->{
   int j=tick[1]++;if(tick[0]==0)parts.add(new Piece(rgb,kind));
   parts.get(j).at(tick[0],m);
  };
  float[] mouthTrack=new float[count*7];
  for(int i=0;i<count;i++){
   sample(i);tick[0]=i;tick[1]=0;
   System.arraycopy(act,0,stage.act,0,16);scene.voice.sample((int)(time[i]*1000+.0001f),scene,stage.lips);
   stage.lumo(scene,(int)(time[i]*1000+.0001f),time[i]);
   if(tick[1]!=parts.size())throw new IOException("topology changed");
   int k=i*7;
   mouthTrack[k]=mouth.gap;mouthTrack[k+1]=max(0,mouth.width-1)/.19f;
   mouthTrack[k+2]=max(0,1-mouth.width)/.52f;mouthTrack[k+3]=mouth.round;
   mouthTrack[k+4]=min(mouth.gap*.98f,(.13f+mouth.teeth)*min(1,mouth.gap*3));
   mouthTrack[k+5]=min(mouth.gap, (.64f+.45f*mouth.tongue)*min(1,mouth.gap*1.4f));
   mouthTrack[k+6]=act[7];
  }
  HashMap<String,Integer> map=new HashMap<>();
  for(int i=0;i<parts.size();i++){
   if(task.cancel)throw new InterruptedIOException();
   Piece a=parts.get(i);String key=a.rgb+"-"+a.kind;
   if(!map.containsKey(key))map.put(key,solid(a.rgb,a.kind));
   a.commit(0,map.get(key),a.kind==1?"Head":a.kind==2?"Iris "+i:"Part "+i);
   if(a.kind==1){int ix=nodes.length();a.commit(0,lips(),"Lips");channel(ix,"weights",mouthTrack,1);}
  }
 }
 void target(int index,int mode)throws JSONException{
  JSONObject a=acc.getJSONObject(index);
  if(a.has("bufferView"))views.getJSONObject(a.getInt("bufferView")).put("target",mode);
 }
 void gpuAttributes(JSONObject attrs)throws JSONException{
  Iterator<String> keys=attrs.keys();
  while(keys.hasNext())target(attrs.getInt(keys.next()),34962);
 }
 void labelBuffers()throws JSONException{
  for(int i=0;i<meshes.length();i++){
   JSONArray primitives=meshes.getJSONObject(i).getJSONArray("primitives");
   for(int p=0;p<primitives.length();p++){
    JSONObject pr=primitives.getJSONObject(p);gpuAttributes(pr.getJSONObject("attributes"));target(pr.getInt("indices"),34963);
    if(pr.has("targets")){
     JSONArray ts=pr.getJSONArray("targets");
     for(int j=0;j<ts.length();j++)gpuAttributes(ts.getJSONObject(j));
    }
   }
  }
 }
 static void write(File out,File scratch,Scene s,int fps,int length,Movie job,Movie.Progress progress,byte[] rig,byte[] tex)throws Exception{
  File tmp=File.createTempFile("gltf",".bin",scratch);
  try(RandomAccessFile data=new RandomAccessFile(tmp,"rw")){
   Glb g=new Glb(data,s,fps,length,job,progress);
   if(s.snow)g.snow(rig,tex);else g.lumo();
   g.labelBuffers();progress.update(90);
   int n=(int)data.length();g.doc.put("buffers",list(obj("byteLength",n)));
   byte[] json=g.doc.toString().getBytes("UTF-8");int len=json.length+pad(json.length);
   try(OutputStream file=new BufferedOutputStream(new FileOutputStream(out),65536)){
    file.write(buf(20).putInt(0x46546c67).putInt(2).putInt(28+len+n).putInt(len).putInt(0x4e4f534a).array());
    file.write(json);for(int i=json.length;i<len;i++)file.write(32);
    file.write(buf(8).putInt(n).putInt(0x004e4942).array());
    data.seek(0);byte[] temp=new byte[65536];for(int z;(z=data.read(temp))>0;)file.write(temp,0,z);
   }
  }finally{tmp.delete();}
  progress.update(99);
 }
}
