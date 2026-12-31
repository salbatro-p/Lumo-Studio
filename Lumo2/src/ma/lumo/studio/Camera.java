package ma.lumo.studio;
import static java.lang.Math.*;
/** Match face and head-to-toe framing on actors with different metric proportions. */
final class Camera {
 static float base(boolean snow,float ratio){return snow?max(.443f,.464f/ratio):max(1.72f,1.78f/ratio);}
 static float half(boolean snow,float ratio,float zoom){
  float near=base(snow,ratio);
  if(zoom>=1)return near/zoom;
  // LM-005. Leave the outer 5% clear through bows, shrugs and hand sweeps.
  float full=snow?max(1.135f,.665f/ratio):max(4.23f,2.20f/ratio);
  if(zoom<=.5f)return full*.5f/zoom;
  return near+(full-near)*2*(1-zoom);
 }
 static float center(boolean snow,float ratio,float zoom){
  float target=snow?.928f:-2.03f;
  if(zoom<=.5f)return target;
  float unit=base(snow,ratio)/max(1f,zoom);
  float near=snow?max(target,1.904f-unit):max(target,min(.46f,(1.75f-unit)*.73f));
  return target+(near-target)*min(1,2*zoom-1);
 }
}
