precision highp float;
varying vec2 uv;
uniform vec4 frame;
float star(vec2 p){
 vec2 c=floor(p);
 float hash=fract(sin(dot(c,vec2(12.9898,78.233)))*765.123);
 vec2 t=fract(p)-.2-.6*vec2(fract(hash*382.3),fract(hash*52.4));
 return smoothstep(.68,.99,hash)*(.57+.33*sin(hash*37.+frame.x))*exp(-dot(t,t)*1050.);
}
void main(){
 vec2 p=vec2(uv.x*frame.y,uv.y);
 if(frame.z>2.5){gl_FragColor=vec4(.90,.0,1.,1.);return;}
 if(frame.z>1.5){gl_FragColor=vec4(.0,1.,.0,1.);return;}
 vec3 a=vec3(.058,.068,.171),b=vec3(.135,.26,.353),c=vec3(.31,.239,.54);
 if(frame.z>.5){a=vec3(.17,.095,.223);b=vec3(.285,.216,.47);c=vec3(.74,.376,.28);}
 vec3 sky=a+b*exp(-length(p+vec2(.55,-.54))*1.3)+c*exp(-length(p-vec2(.64,.07))*1.6);
 float d=length(p-vec2(.0,.19));
 sky+=.06*exp(-d*d*2.);
 vec2 u=vec2(.938*p.x+.346*p.y,-.346*p.x+.938*p.y);
 float ring=length(vec2(u.x*.47,u.y*1.12));
 sky+=vec3(.04,.055,.095)*(1.-smoothstep(.0003,.004,abs(ring-.503)));
 sky+=vec3(.021,.029,.046)*(1.-smoothstep(.0003,.003,abs(ring-.55)));
 sky+=star(p*5.7)+.5*star(p*11.2);
 sky+=vec3(.21,.165,.076)*exp(-length(p-vec2(-.96,.50))*14.);
 gl_FragColor=vec4(sky,1.);
}
