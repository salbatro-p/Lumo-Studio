precision highp float;
uniform sampler2D atlas;
varying vec3 N;
varying vec3 P;
varying vec2 uv;
varying vec2 mat;
float sat(float v){return clamp(v,0.,1.);}
void main(){
 float k=floor(mat.x+.5);
 vec3 n=normalize(N);
 vec3 l=normalize(vec3(-.54,.84,.84));
 vec3 h=normalize(l+vec3(0.,0.,1.));
 vec3 c=texture2D(atlas,uv).rgb;
 float diffuse=sat(dot(n,l)*.79+.32);
 float rim=pow(sat(1.-n.z),2.);
 float spec=pow(sat(dot(n,h)),29.);
 vec3 cold=vec3(.33,.56,1.);
 vec3 light=vec3(.53,.53,.63)+vec3(.84,.81,.75)*diffuse+vec3(.20,.28,.5)*sat(dot(n,vec3(.75,.24,.1)));
 vec3 shine=vec3(.06)*spec+rim*cold*(.39+.26*n.y);
 float ao=mat.y;
 if(k<3.5){
  c*=vec3(1.18,1.14,1.12);
  if(k==1.)c*=vec3(.5,.34,.32);
  if(k==2.)c=mix(c,vec3(.406,.138,.119),.57);
  if(k==3.)c=mix(c,vec3(.65,.28,.22),.42);
  if(abs(P.x)<.18)ao*=1.-.30*exp(-pow(abs(P.y-1.467)*24.,2.));
  shine+=vec3(.14,.042,.021)*rim+vec3(.085,.055,.03)*spec;
 }else if(k==4.){
  c=c*1.29+vec3(.024,.015,.01);
  shine+=vec3(.14,.102,.075)*pow(sat(dot(n,h)),14.);
 }else if(k==5.){
  c*=vec3(1.13,1.16,1.25);
  shine+=vec3(.025,.034,.06)*diffuse;
 }else if(k>6.5&&k<9.5){
  float sh=pow(sat(dot(n,normalize(vec3(-.18,.27,1.)))),170.);
  if(k==7.) c=vec3(.85,.815,.785);
  if(k==8.) c=vec3(.126,.247,.26)+vec3(.15,.29,.28)*sat(-n.y);
  if(k==9.) c=vec3(.039,.023,.042);
  shine=vec3(.088)*spec+vec3(1.)*smoothstep(.36,.82,sh);
  light=vec3(.57)+vec3(.37)*diffuse;
  ao*=.88;
 }else if(k>9.5){
  c=k==10.?vec3(.945,.896,.83):k==11.?vec3(.542,.15,.154):vec3(.80,.24,.29);
  light=vec3(.73+.19*diffuse);shine=vec3(.028)*spec;
 }
 gl_FragColor=vec4(c*light*ao+shine,1.);
}
