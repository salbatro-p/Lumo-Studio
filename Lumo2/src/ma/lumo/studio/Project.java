package ma.lumo.studio;

/** LM-002. A published scene is copy-on-write. Recording IDs never depend on a filename. */
final class Project {
 static final long DEMO=-1, NEW=0;
 final long id,recording;
 final String title;
 final Scene scene;
 final int position,ratio;
 final boolean exact;

 Project(long id,long recording,String title,Scene scene,int position,int ratio,boolean exact){
  this.id=id;this.recording=recording;this.scene=scene;
  String clean=title.replaceAll("[\\p{Cntrl}\\u2028\\u2029]"," ").trim();
  this.title=clean.isEmpty()?"درس":shorten(clean,64);
  this.position=Math.max(0,Math.min(position,scene.voice.duration));
  this.ratio=ratio>=0&&ratio<3?ratio:0;
  this.exact=exact;
 }
 static String shorten(String s,int count){
  return s.codePointCount(0,s.length())<=count?s:s.substring(0,s.offsetByCodePoints(0,count)).trim();
 }
 Project duplicate(){
  Scene copy=new Scene(scene);
  if(scene.track!=null)copy.track=scene.track.clone();
  return new Project(NEW,recording,shorten(title,56)+" · نسخة",copy,position,ratio,exact);
 }
 static Project imported(Voice voice,String name,Project template){
  Scene fresh=new Scene(voice,name);
  if(template==null)return new Project(NEW,NEW,name,fresh,0,0,false);
  Scene source=template.scene;
  fresh.snow=source.snow;fresh.theme=source.theme;fresh.zoom=source.zoom;fresh.auto=source.auto;
  // Timing, manual mouth shapes and sound calibration belong to the old voice.
  for(Scene.Cue c:source.trim(voice.duration).cues)if(c.move>=0)fresh.cues.add(c);
  return new Project(NEW,NEW,name,fresh,0,template.ratio,template.exact);
 }
}
