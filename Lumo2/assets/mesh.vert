uniform mat4 model;
uniform mat4 normalM;
uniform vec4 cam;
uniform vec4 lip;
uniform float kind;
attribute vec3 position;
attribute vec3 normal;
varying vec3 N;
varying vec3 P;
varying vec3 W;
void main(){
 P=position;
 vec3 v=P;
 if (kind==1.) {
  float jaw=smoothstep(.18,.93,-v.y);
  v.y-=jaw*lip.x*.068;
  v.z+=smoothstep(.1,.8,v.z)*lip.w*.046*jaw;
 }
 W=(model*vec4(v,1.)).xyz;
 N=(normalM*vec4(normal,0.)).xyz;
 gl_Position=vec4(W.x*cam.x,(W.y+cam.z)*cam.y,-.2*W.z,1.);
}
