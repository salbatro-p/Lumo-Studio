package ma.lumo.studio;
import java.util.*;
import static java.lang.Math.*;

/** PCM and acoustic observations are immutable after construction. All times are milliseconds. */
final class Voice {
 static final int SR=44100,HOP=441,MAX=90000;
 static final String[] SHAPES={"REST","A","E","I","O","U","MBP","FV","SZ","TDN","L"};
 // Jaw, aperture width, tooth visibility, rounding, tongue position.
 static final float[][] M={{0,1,0,0,0},{.95f,1,.17f,0,.2f},{.57f,1.09f,.34f,0,.18f},{.29f,1.12f,.43f,0,.04f},{.72f,.64f,.04f,.8f,.11f},{.39f,.48f,0,1,0},{0,.84f,0,0,0},{.15f,.9f,.66f,0,0},{.21f,1,.62f,.06f,0},{.27f,.92f,.38f,0,.45f},{.47f,.93f,.28f,0,1}};
 final short[] pcm;
 final int duration,n;
 final float[] db,env,peak;
 final int[] guess;
 final float base;
 Voice(short[] x){this(x,null);}
 // Saved recordings already have one prediction per hop. Rebuild the waveform
 // and silence gate, without running the six frequency filters again.
 Voice(short[] x,byte[] saved) {
  if(x.length<SR/5||x.length>SR*90)throw new IllegalArgumentException("0.2–90 s");
  pcm=x;duration=(int)(1000L*x.length/SR); n=(x.length+HOP-1)/HOP;
  if(saved!=null&&saved.length!=n)throw new IllegalArgumentException("Invalid prediction count");
  db=new float[n];env=new float[n];peak=new float[n];guess=new int[n];
  float[] e=new float[6],lo=new float[6],k=new float[6];
  for(int a=0;a<6;a++)k[a]=1-(float)exp(-2*PI*new int[]{125,420,900,1600,2950,6600}[a]/SR);
  for(int i=0;i<n;i++){
   Arrays.fill(e,0);float power=0,p=0;int b=i*HOP,end=min(x.length,b+HOP),cross=0;
   for(int j=b;j<end;j++){
    float v=x[j]/32768f,hp=0;power+=v*v;p=max(p,abs(v));
    if(saved!=null)continue;
    if(j>0&&((x[j]^x[j-1])<0))cross++;
    for(int a=0;a<6;a++){float f=lo[a]+=k[a]*(v-lo[a]);float y=f-hp;hp=f;e[a]+=y*y;}
   }
   peak[i]=p;db[i]=10*(float)log10(power/(end-b)+1e-10);
   if(saved!=null){
    if(saved[i]<0||saved[i]>=SHAPES.length)throw new IllegalArgumentException("Invalid prediction");
    guess[i]=saved[i];continue;
   }
   int type;
   if(cross>68 && e[5]>e[2]*1.2f)type=8;
   else if(cross>48&&e[5]>e[3])type=7;
   else if(e[2]>e[1]*.96f&&e[4]<e[2]*.73f)type=1;
   else if(e[4]>e[2]*.85f&&e[4]>e[3])type=3;
   else if(e[1]>e[3]*4&&e[2]>e[4]*4)type=e[1]>e[2]*2?5:4;
   else type=e[3]>e[2]*1.04f?9:2;
   guess[i]=type;
  }
  float[] sorted=db.clone();Arrays.sort(sorted);
  base=min(-22,max(-56,sorted[(int)(.94*n)]-30));
  float top=Math.max(base+9,sorted[(int)(.90*n)]);
  for(int i=0;i<n;i++)env[i]=clamp((db[i]-base+2)/(top-base+2));
 }
 static float clamp(float x){return max(0,min(1,x));}
 int index(int ms){return max(0,min(n-1,ms/10));}
 boolean silent(int i,float gate){
  return db[i]<gate && max(db[max(0,i-1)],db[min(n-1,i+1)])<gate+2;
 }
 static int phon(String c){
  if(c.isEmpty())return 0;
  char t=Character.toLowerCase(c.codePointAt(0)>65535?' ':c.charAt(0));
  if("pbmبمپم".indexOf(t)>=0)return 6;
  if("fvفڤ".indexOf(t)>=0)return 7;
  if("aâáàäãاَأآع".indexOf(t)>=0)return 1;
  if("eéèêë".indexOf(t)>=0)return 2;
  if("iıîyíïيِإى".indexOf(t)>=0)return 3;
  if("oöôóò".indexOf(t)>=0)return 4;
  if("uüûúùwوُ".indexOf(t)>=0)return 5;
  if("sşçczjxسزصشج".indexOf(t)>=0)return 8;
  if("lل".indexOf(t)>=0)return 10;
  if(Character.isLetter(t))return 9;
  return 0;
 }
 // Banded sequence alignment. Each letter can be held for multiple voiced hops.
 // An acoustic match can move a boundary, while the pace prior prevents long drift.
 int[] align(String text,float gate){
  int[] out=empty(n),pos=new int[n],ids=new int[text.length()];
  float[] centers=new float[text.length()];int k=0,spoken=0,total=0;
  for(int j=0;j<text.length();j++){
   int id=phon(text.substring(j,j+1));if(id==0)continue;
   centers[k]=total+weight(id)*.5f;total+=weight(id);ids[k++]=id;
  }
  for(int i=0;i<n;i++)if(!silent(i,gate))pos[spoken++]=i;
  if(k==0||spoken==0)return out;
  if(k>spoken){
   for(int t=0;t<spoken;t++)out[pos[t]]=ids[(int)((t+.5)*k/spoken)];
   return out;
  }
  final int radius=16,width=radius*2+1;
  int[] start=new int[spoken];byte[] jump=new byte[spoken*width];
  float[] prev=new float[k],next=new float[k];int low=0,high=-1,base=0;
  for(int t=0;t<spoken;t++){
   float place=(t+.5f)*total/spoken;
   while(base+1<k&&place>(centers[base]+centers[base+1])*.5f)base++;
   int lo=max(max(0,base-radius),k-spoken+t),hi=min(min(k-1,base+radius),t);
   start[t]=lo;int ix=pos[t],pred=guess[ix];
   for(int j=lo;j<=hi;j++){
    float stay=j>=low&&j<=high?prev[j]:1e7f;
    float step=j-1>=low&&j-1<=high?prev[j-1]:1e7f;
    if(t==0)step=0;
    jump[t*width+j-lo]=(byte)(step<stay?1:0);
    int sym=ids[j];float err=abs(place-centers[j])/5;
    float acoustic=pred==sym?0:pred<=5&&sym<=5?.54f:pred==6||sym==6?1.4f:.86f;
    if(sym==6)acoustic+=env[ix]*.3f;
    next[j]=min(step,stay)+acoustic+.031f*err*err+.08f*err;
   }
   low=lo;high=hi;float[] tmp=prev;prev=next;next=tmp;
  }
  int j=k-1;
  for(int t=spoken-1;t>=0;t--){
   if(j<start[t]||j>=start[t]+width)return empty(n);
   out[pos[t]]=ids[j];j-=jump[t*width+j-start[t]];
  }
  return out;
 }
 static int weight(int p){return p<=5?7:p==6?4:3;}
 static int[] empty(int n){int[] t=new int[n];Arrays.fill(t,-1);return t;}
 static void mark(int[] t,int start,int end,int id){
  int a=max(0,start/10),b=min(t.length,max(a+1,(end+5)/10));if(a<b)Arrays.fill(t,a,b,id);
 }
 static final class Mouth {
  float gap,width,teeth,round,tongue,level;int shape;boolean silence;
  void rest(int s){gap=teeth=round=tongue=level=0;width=s==6?.84f:1;shape=s;}
 }
 void sample(int ms,Scene scene,Mouth m){
  int raw=index(ms);m.silence=ms<0||ms>=duration||silent(raw,scene.gate);
  if(m.silence){m.rest(0);return;}
  int i=index(ms+scene.lead);
  Scene.Cue manual=scene.manualAt(ms);
  int explicit=manual==null?-1:manual.shape;
  int sel=explicit>=0?explicit:(ms+scene.lead<0||ms+scene.lead>=duration||silent(i,scene.gate))?0:shape(i,scene);
  if(sel==0||sel==6){m.rest(sel);return;}
  float sum=0,jaw=0,width=0,teeth=0,round=0,tongue=0,power=0;
  for(int j=-4;j<=4;j++){
   int idx=min(n-1,max(0,i+j)),o=explicit>=0?explicit:silent(idx,scene.gate)?0:shape(idx,scene);
   float w=(5-abs(j))*(j==0?1.5f:1);
   float[] q=M[o];jaw+=w*q[0];width+=w*q[1];teeth+=w*q[2];round+=w*q[3];tongue+=w*q[4];
   power+=env[min(n-1,max(0,raw+j))]*w;sum+=w;
  }
  m.level=power/sum;m.gap=clamp(jaw/sum*(.48f+.62f*m.level)*scene.gain);
  m.teeth=teeth/sum;m.tongue=tongue/sum;m.round=round/sum;m.width=width/sum;m.shape=sel;
 }
 int shape(int i,Scene s){
  if(s.track!=null&&i<s.track.length&&s.track[i]>=0)return s.track[i];
  return guess[i];
 }
}
