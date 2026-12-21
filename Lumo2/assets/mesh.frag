precision highp float;
uniform vec3 color;
uniform float kind;
uniform vec4 lip;
uniform vec4 emotion;
uniform vec4 gaze;
varying vec3 N;
varying vec3 P;
varying vec3 W;
float sat(float x){return clamp(x,0.,1.);}
float line(float x,float w){return 1.-smoothstep(w-.005,w+.005,abs(x));}
float spot(vec2 p,vec2 r){vec2 q=p/r;return exp(-dot(q,q));}
float dot2(vec2 uv,vec2 xy,float r){return 1.-smoothstep(r-.012,r+.012,length(uv-xy));}
void main(){
 vec3 n=normalize(N),c=color;
 vec2 p=P.xy,q=vec2(abs(p.x),p.y);
 vec3 l=normalize(vec3(-.52,.84,.78));
 vec3 h=normalize(l+vec3(0.,0.,1.));
 float spec=pow(max(0.,dot(n,h)),28.);
 float rim=pow(1.-max(n.z,0.),2.);
 vec3 light=vec3(.49,.49,.58)+vec3(.60,.59,.48)*sat(dot(n,l)*.81+.21)+vec3(.08,.14,.31)*sat(dot(n,vec3(.77,.2,.55)));
 vec3 shine=vec3(.115)*spec+rim*(mix(vec3(.30,.73,.80),vec3(.59,.40,.97),.5+.5*n.x))*(.67+.24*n.y);
 float ao=1.;
 if(kind==1. && P.z>.08){
  ao-=.32*spot(q-vec2(.381,-.055),vec2(.345,.24));
  ao-=.28*spot(q-vec2(.0,-.325),vec2(.124,.055));
  c=mix(c,vec3(.95,.62,.35),.30*spot(q-vec2(.535,-.295),vec2(.224,.105)));
  float freck=dot2(q,vec2(.51,-.277),.015)+dot2(q,vec2(.59,-.26),.011)+dot2(q,vec2(.565,-.311),.01);
  c+=vec3(.33,.26,.22)*freck;
  // Delicate paired brow arches track the expression independently of blinking.
  float b=(q.x-.395)/.226;
  float bc=.252+.064*(1.-b*b)+.075*emotion.y-.032*b+.014*sin(gaze.z*2.+p.x);
  float brow=(1.-smoothstep(.013,.028+max(0.,.012*(1.-abs(b))),abs(q.y-bc)))*(1.-smoothstep(.82,1.06,abs(b)));
  c=mix(c,vec3(.08,.225,.138),brow);
  float glow=spot(q-vec2(.22,.61),vec2(.19,.14));c+=vec3(.04,.05,.01)*glow;
  // Signed distance lip contour on the curved mesh with a raised corner smile.
  float w=.307*lip.y*(1.+.10*emotion.x),t=p.x/w;
  float gap=lip.x;
  float center=-.508+(.057+.034*emotion.x-.052*lip.w)*min(t*t,1.);
  float y=p.y-center;
  float taper=pow(max(1.-t*t,0.),.70);
  float upper=(.012+.045*gap+.019*lip.w*gap)*taper;
  float lower=(.012+.133*gap)*taper;
  float border=max(max(y-upper,-y-lower),(abs(t)-1.)*.16);
  float groove=1.-smoothstep(-.003,.025,border);
  c=mix(c,vec3(.095,.231,.088),groove*.69);
  c+=vec3(.125,.121,.063)*line(y+lower+.032,.011)*taper;
  vec3 inner=vec3(.106,.035,.077)+vec3(.14,.038,.035)*sat(-y*6.);
  float teethEdge=upper-(.016+lip.z*.082)*smoothstep(.05,.28,gap)*(1.-.34*t*t);
  float ivory=smoothstep(teethEdge-.005,teethEdge+.005,y)*(1.-smoothstep(.66,.91,abs(t)));
  float tongue=1.-smoothstep(-.005,.005,y+lower-(.054+.047*emotion.z)*taper*sat(gap*1.55));
  inner=mix(inner,vec3(.92,.33,.43),tongue);
  inner=mix(inner,vec3(.99,.952,.829),ivory);
  float mouth=1.-smoothstep(-.006,.004,border);
  c=mix(c,inner,mouth);
  shine*=1.-mouth;
  ao-=.19*spot(vec2(q.x-w,p.y-center),vec2(.047,.037));
  // tiny dimples below the nose
  c=mix(c,vec3(.10,.235,.11),.55*spot(q-vec2(.067,-.302),vec2(.035,.021)));
 } else if(kind==2.){
  vec2 uv=vec2(p.x,p.y*gaze.w)-gaze.xy;
  float r=length(uv);
  vec3 iris=mix(vec3(1.,.24,.103),vec3(.60,.043,.084),smoothstep(-.75,.52,uv.y));
  iris+=vec3(.22,.102,.046)*pow(sat(-uv.y*1.46),3.);
  iris+=vec3(.04,.025,.015)*sin(atan(uv.y,uv.x)*42.)*smoothstep(.42,.75,r);
  iris=mix(iris,vec3(.196,.019,.047),smoothstep(.82,.97,r));
  iris=mix(iris,vec3(.055,.022,.069),1.-smoothstep(.485,.526,r));
  iris+=vec3(.15,.13,.19)*spot(uv-vec2(-.08,.34),vec2(.63,.34));
  iris=mix(iris,vec3(1.,1.,.96),dot2(uv,vec2(-.213,.34),.152));
  iris+=.80*dot2(uv,vec2(.135,.153),.066)+.55*dot2(uv,vec2(.38,-.51),.051);
  gl_FragColor=vec4(iris*(.75+.25*sat(n.z*1.5))+.2*shine,1.);return;
 } else if(kind==3.){
  float v=p.y*.98-abs(p.x)*.63;
  float seam=line(v-.398,.021)+line(v-.52,.012);
  c+=vec3(.08,.21,.27)*seam;
  c+=vec3(.045,.068,.103)*smoothstep(-.5,.64,v);
  ao=1.-.38*spot(p-vec2(.0,.84),vec2(.7,.25));
 } else if(kind==4.){
  gl_FragColor=vec4(color*(.94+.12*n.z),1.);return;
 } else if(kind==5.){
  c*=.7+.3*n.z;shine*=.4;
 }
 gl_FragColor=vec4(c*light*ao+shine,1.);
}
