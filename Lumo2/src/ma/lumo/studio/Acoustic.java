package ma.lumo.studio;
import java.io.*;
import java.util.Arrays;
import static java.lang.Math.*;

/** Language-agnostic acoustic classifier. No dictionary or transcript is read.
 *  16 kHz -> 25 ms Hann, 10 ms hop -> mel log-power plus relative loudness
 *  -> 4 temporal convolution layers with 21 frames of context -> 10 speech shapes.
 *  Closure on silence is always enforced downstream by Voice.sample.
 */
final class Acoustic {
 static final int N=512,B=26,D=B+1,H=160;
 
 final float[] win=new float[400],cosine=new float[256],sine=new float[256];
 final int[] reverse=new int[N],band=new int[257];
 final float[] weight=new float[257];
 final Layer[] model=new Layer[5];
 static class Layer {
  float[] coef,bias,out;
  Layer(DataInputStream data,int n,int m)throws IOException{
   coef=new float[n*m];bias=new float[m];out=new float[m];
   for(int j=0;j<coef.length;j++)coef[j]=data.readFloat();
   for(int j=0;j<m;j++)bias[j]=data.readFloat();
  }
  float[] run(float[] x,boolean relu){
   int k=0;
   for(int i=0;i<out.length;i++){
    float y=bias[i];for(int j=0;j<x.length;j++)y+=x[j]*coef[k++];
    out[i]=relu?max(0,y):y;
   }
   return out;
  }
 }
 Acoustic(InputStream stream)throws IOException{
  try(DataInputStream data=new DataInputStream(new BufferedInputStream(stream,65536))){
   if(data.readInt()!=0x4c554d32)throw new IOException("acoustic weights");
   for(int j=0;j<4;j++)model[j]=new Layer(data,(j==0?D:64)*3,64);model[4]=new Layer(data,64,10);
  }
  for(int i=0;i<400;i++)win[i]=(float)(.5-.5*cos(2*PI*i/399));
  for(int i=0;i<N;i++)reverse[i]=Integer.reverse(i)>>>23;
  for(int i=0;i<256;i++){cosine[i]=(float)cos(2*PI*i/N);sine[i]=(float)-sin(2*PI*i/N);}
  float[] edge=new float[B+2];
  for(int i=0;i<edge.length;i++)edge[i]=(float)(760*pow(8100./760,i/(double)(B+1))-700);
  for(int j=0;j<=256;j++){
   float hz=j*16000f/N;int k=0;while(k<=B&&edge[k+1]<hz)k++;
   band[j]=k-1;
   weight[j]=k>B?0:Voice.clamp((hz-edge[k])/(edge[k+1]-edge[k]));
  }
 }
 void fft(float[] x,float[] y){
  for(int hop=1;hop<512;hop*=2){
   int step=256/hop;
   for(int first=0;first<N;first+=hop*2){
    for(int j=0;j<hop;j++){
     int i=first+j,k=i+hop;float u=cosine[j*step],v=sine[j*step];
     float re=u*x[k]-v*y[k],im=u*y[k]+v*x[k];
     x[k]=x[i]-re;y[k]=y[i]-im;x[i]+=re;y[i]+=im;
    }
   }
  }
 }
 void analyze(Voice v){
  int n=v.n;short[] pcm=v.pcm;
  float[] sig=new float[n*H+400];
  for(int j=0;j<n*H;j++){
   int offset=(int)(j*441L/160);if(offset+1>=pcm.length)break;
   float t=(j*441%160)/160f;
   sig[j+120]=(pcm[offset]+(pcm[offset+1]-pcm[offset])*t)/32768f;
  }
  float[] re=new float[N],im=new float[N],energy=new float[n];
  float[][] feature=new float[n][D];
  for(int h=0;h<n;h++){
   Arrays.fill(re,0);Arrays.fill(im,0);
   for(int i=0;i<400;i++)re[reverse[i]]=sig[h*H+i]*win[i];
   fft(re,im);float[] row=feature[h];
   for(int j=0;j<=256;j++){
    float power=re[j]*re[j]+im[j]*im[j];int k=band[j];
    if(k>=0&&k<B)row[k]+=(1-weight[j])*power;
    if(k+1<B)row[k+1]+=weight[j]*power;
   }
   float sum=0;for(int i=0;i<B;i++)sum+=row[i];
   energy[h]=(float)log(max(1e-12f,sum));
  }
  float[] sorted=energy.clone();Arrays.sort(sorted);
  float ref=sorted[(int)((n-1)*.92)],floor=(float)exp(ref)*1e-7f;
  float[] avg=new float[B];int count=0;
  for(int h=0;h<n;h++){
   float[] f=feature[h];float total=0;
   for(int j=0;j<B;j++){f[j]=(float)log(f[j]+floor);total+=f[j];}
   f[B]=max(-2.3f,min(1,(energy[h]-ref)/5));boolean clear=f[B]>-.85f;
   for(int j=0;j<B;j++){f[j]-=total/B;if(clear)avg[j]+=f[j];}
   if(clear)count++;
  }
  for(int h=0;h<n;h++)for(int j=0;j<B;j++)feature[h][j]=(feature[h][j]-.72f*avg[j]/max(1,count))/3;
  float[][] state=feature;
  for(int layer=0;layer<4;layer++){
   int stride=layer+1,channels=state[0].length;
   float[] input=new float[channels*3];float[][] dest=new float[n][64];
   for(int h=0;h<n;h++){
    for(int j=-1;j<=1;j++){
     int k=h+j*stride;
     if(k<0||k>=n)Arrays.fill(input,(j+1)*channels,(j+2)*channels,0);
     else System.arraycopy(state[k],0,input,(j+1)*channels,channels);
    }
    System.arraycopy(model[layer].run(input,true),0,dest[h],0,64);
   }
   state=dest;
  }
  float[] cost=new float[10],next=new float[10];
  // Viterbi path discourages one-frame changes, especially spurious closures.
  byte[][] previous=new byte[n][10];
  for(int h=0;h<n;h++){

   float[] logits=model[4].run(state[h],false);
   int best=0;for(int j=1;j<10;j++)if(cost[j]>cost[best])best=j;
   boolean quiet=v.db[h]<v.base-5;
   for(int j=0;j<10;j++){
    float penalty=quiet?0:(j==5?2.1f:1.8f);
    boolean change=cost[best]-penalty>cost[j];
    previous[h][j]=(byte)(change?best:j);
    float logit=logits[j]-(j==5?.25f:0);
    next[j]=(change?-penalty:cost[j]-cost[best])+(quiet?0:logit);
   }
   float[] swap=cost;cost=next;next=swap;
  }
  int best=0;for(int j=1;j<10;j++)if(cost[j]>cost[best])best=j;
  for(int h=n-1;h>=0;h--){if(v.db[h]>=v.base-5)v.guess[h]=best+1;best=previous[h][best];}
 }
}
