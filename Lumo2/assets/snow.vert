uniform mat4 face;
uniform mat4 torso;
uniform float smile;
uniform vec4 cam;
attribute vec3 position;
attribute vec3 normal;
attribute vec2 texcoord;
attribute vec3 info;
varying vec3 N;
varying vec3 P;
varying vec2 uv;
varying vec2 mat;
void main(){
  vec3 headPivot=vec3(0.,1.503,.01);
  vec3 bodyPivot=vec3(0.,1.10,.0);
  vec3 v=mix(position,(face*vec4(position-headPivot,1.)).xyz+headPivot,info.z);
  float dist=dot((position.xy-vec2(0.,1.532))*vec2(15.,39.),(position.xy-vec2(0.,1.532))*vec2(15.,39.));
  if(info.x<3.5&&position.z>.11){float f=exp(-dist)*smile;v.x+=.26*f*position.x;v.y+=.027*f*smoothstep(.004,.043,abs(position.x));}
  v=(torso*vec4(v-bodyPivot,1.)).xyz+bodyPivot;
  N=mat3(torso)*mix(normal,mat3(face)*normal,info.z);
  P=position;uv=texcoord;mat=info.xy;
  gl_Position=vec4(v.x*cam.x,(v.y-cam.z)*cam.y,-v.z*1.0,1.);
}
