package ma.lumo.studio;

/** LM-001. One play attempt, in mono PCM frames and elapsed realtime milliseconds. */
final class PlaybackClock {
 enum Step { PLAYING, FINISHED, STALLED }

 private final int start,end;
 private final long startedAt;
 private int origin,lastFrame;
 private long lastAdvance;

 PlaybackClock(int start,int end,int origin,long now){
  this.start=lastFrame=start;
  this.end=end;
  this.origin=origin;
  startedAt=lastAdvance=now;
 }

 int positionMs(){return (int)(lastFrame*1000L/Voice.SR);}

 Step update(int counter,long now){
  // Some static tracks count frames from play(), others include the seek offset.
  if(counter<origin)origin=0;
  int frame=Math.min(end,start+Math.max(0,counter-origin));
  if(frame>lastFrame){lastFrame=frame;lastAdvance=now;}
  boolean clockDone=now-startedAt>=(long)(end-start)*1000/Voice.SR;
  // A short clip (or the tail after a seek) starts inside the end tolerance.
  // Elapsed time alone must never turn an unstarted track into a success.
  boolean nearEnd=lastFrame>start&&lastFrame>=end-Voice.SR/5;
  boolean resetAtEnd=nearEnd&&frame<lastFrame;
  boolean parked=nearEnd&&clockDone&&now-lastAdvance>220;
  if((frame>start&&frame>=end-2)||resetAtEnd||parked)return Step.FINISHED;
  return now-lastAdvance>1500?Step.STALLED:Step.PLAYING;
 }
}
