package ma.lumo.studio;

import android.content.*;
import android.database.*;
import android.database.sqlite.*;
import java.io.IOException;
import java.nio.*;
import java.util.*;
import org.json.JSONObject;

/** LM-002. One writer off the UI thread. The editor switches only after a complete commit. */
final class ProjectStore extends SQLiteOpenHelper {
 private final Context context;
 // A 90 s recording exceeds CursorWindow. Each row holds at most 128 KiB.
 private static final int SAMPLES=65536;

 ProjectStore(Context context){
  // Android's default corruption handler can delete a database. Keep it for recovery.
  super(context.getApplicationContext(),"projects.db",null,1,db->{
   throw new SQLiteDatabaseCorruptException("Project library needs recovery");
  });
  this.context=context.getApplicationContext();
 }
 @Override public void onConfigure(SQLiteDatabase db){db.setForeignKeyConstraintsEnabled(true);}
 @Override public void onCreate(SQLiteDatabase db){
  db.execSQL("CREATE TABLE recordings(id INTEGER PRIMARY KEY,samples INTEGER NOT NULL,guesses BLOB NOT NULL)");
  db.execSQL("CREATE TABLE parts(recording INTEGER NOT NULL REFERENCES recordings(id),seq INTEGER NOT NULL,pcm BLOB NOT NULL,PRIMARY KEY(recording,seq))");
  db.execSQL("CREATE TABLE projects(id INTEGER PRIMARY KEY,title TEXT NOT NULL,recording INTEGER REFERENCES recordings(id),"+
   "scene TEXT NOT NULL,at_ms INTEGER NOT NULL,duration INTEGER NOT NULL,ratio INTEGER NOT NULL,exact INTEGER NOT NULL,"+
   "snow INTEGER NOT NULL,updated INTEGER NOT NULL)");
  db.execSQL("CREATE TABLE selection(slot INTEGER PRIMARY KEY CHECK(slot=1),project INTEGER NOT NULL REFERENCES projects(id))");
 }
 @Override public void onUpgrade(SQLiteDatabase db,int from,int to){throw new IllegalStateException("Unknown project version");}

 Project start()throws Exception{
  SQLiteDatabase db=getWritableDatabase();
  try(Cursor c=db.rawQuery("SELECT project FROM selection",null)){
   if(c.moveToFirst())return open(c.getLong(0));
  }
  SharedPreferences prefs=context.getSharedPreferences("lumo",0);
  String json=prefs.getString("active",null);
  JSONObject old=json==null?null:new JSONObject(json);
  Scene s=old==null?Sound.demo(context):Sound.legacy(context,old);
  long recording=old==null||"demo".equals(old.getString("key"))?Project.DEMO:Project.NEW;
  return new Project(Project.NEW,recording,s.name,s,0,prefs.getInt("ratio",0),prefs.getBoolean("match",false));
 }
 private static long insertVoice(SQLiteDatabase db,Voice voice){
  ContentValues row=new ContentValues();
  byte[] guesses=new byte[voice.n];
  for(int i=0;i<guesses.length;i++)guesses[i]=(byte)voice.guess[i];
  row.put("samples",voice.pcm.length);row.put("guesses",guesses);
  long recording=db.insertOrThrow("recordings",null,row);
  row.clear();row.put("recording",recording);
  for(int offset=0;offset<voice.pcm.length;offset+=SAMPLES){
   int n=Math.min(SAMPLES,voice.pcm.length-offset);
   ByteBuffer part=ByteBuffer.allocate(2*n).order(ByteOrder.LITTLE_ENDIAN);
   part.asShortBuffer().put(voice.pcm,offset,n);
   row.put("seq",offset/SAMPLES);row.put("pcm",part.array());
   db.insertOrThrow("parts",null,row);
  }
  return recording;
 }
 private Voice readVoice(long id)throws Exception{
  if(id==Project.DEMO)return Sound.demo(context).voice;
  SQLiteDatabase db=getReadableDatabase();
  String[] key={Long.toString(id)};
  int length;byte[] guesses;
  try(Cursor c=db.rawQuery("SELECT samples,guesses FROM recordings WHERE id=?",key)){
   if(!c.moveToFirst())throw new IOException("Missing recording");
   length=c.getInt(0);guesses=c.getBlob(1);
  }
  if(length<Voice.SR/5||length>Voice.SR*90)throw new IOException("Invalid recording size");
  short[] pcm=new short[length];int offset=0;
  try(Cursor c=db.rawQuery("SELECT seq,pcm FROM parts WHERE recording=? ORDER BY seq",key)){
   while(c.moveToNext()){
    byte[] part=c.getBlob(1);
    int n=Math.min(SAMPLES,length-offset);
    if(n<=0||part.length!=n*2||c.getInt(0)!=offset/SAMPLES)throw new IOException("Invalid audio part");
    ByteBuffer.wrap(part).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(pcm,offset,n);
    offset+=n;
   }
  }
  if(offset!=length)throw new IOException("Incomplete recording");
  Voice voice=new Voice(pcm);
  if(guesses.length!=voice.n)throw new IOException("Invalid prediction count");
  for(int i=0;i<voice.n;i++){
   if(guesses[i]<0||guesses[i]>=Voice.SHAPES.length)throw new IOException("Invalid prediction");
   voice.guess[i]=guesses[i];
  }
  return voice;
 }
 Project open(long id)throws Exception{
  String sql="SELECT title,recording,scene,at_ms,ratio,exact,duration FROM projects WHERE id=?";
  try(Cursor c=getReadableDatabase().rawQuery(sql,new String[]{Long.toString(id)})){
   if(!c.moveToFirst())throw new IOException("Missing project");
   long recording=c.isNull(1)?Project.DEMO:c.getLong(1);
   JSONObject json=new JSONObject(c.getString(2));
   Scene scene=new Scene(readVoice(recording),json.getString("name"));
   if(scene.voice.duration!=c.getInt(6))throw new IOException("Recording length mismatch");
   scene.restore(json);
   return new Project(id,recording,c.getString(0),scene,c.getInt(3),c.getInt(4),c.getInt(5)!=0);
  }
 }
 private static ContentValues metadata(Project p)throws Exception{
  ContentValues row=new ContentValues();
  row.put("title",p.title);row.put("scene",p.scene.pack(true).toString());
  row.put("at_ms",p.position);row.put("duration",p.scene.voice.duration);
  row.put("ratio",p.ratio);row.put("exact",p.exact);row.put("snow",p.scene.snow);
  row.put("updated",System.currentTimeMillis());return row;
 }
 void save(Project p)throws Exception{
  int count=getWritableDatabase().update("projects",metadata(p),"id=?",new String[]{Long.toString(p.id)});
  if(count!=1)throw new IOException("Project no longer available");
 }
 private static String availableTitle(SQLiteDatabase db,String title){
  String candidate=title;
  for(int i=2;DatabaseUtils.longForQuery(db,"SELECT count(*) FROM projects WHERE title=?",new String[]{candidate})!=0;i++){
   String suffix=" ("+i+")";
   candidate=Project.shorten(title,64-suffix.length())+suffix;
  }
  return candidate;
 }
 Project activate(Project p)throws Exception{
  SQLiteDatabase db=getWritableDatabase();
  db.beginTransaction();
  // SQLITE_FULL can roll back automatically. Preserve the original exception if
  // Android also throws while ending an already rolled-back transaction.
  try(AutoCloseable end=db::endTransaction){
   if(p.id==Project.NEW){
    long recording=p.recording==Project.NEW?insertVoice(db,p.scene.voice):p.recording;
    ContentValues row=metadata(p);
    String title=availableTitle(db,p.title);
    row.put("title",title);
    if(recording!=Project.DEMO)row.put("recording",recording);
    long id=db.insertOrThrow("projects",null,row);
    p=new Project(id,recording,title,p.scene,p.position,p.ratio,p.exact);
   }
   db.execSQL("INSERT OR REPLACE INTO selection(slot,project) VALUES(1,?)",new Object[]{p.id});
   db.setTransactionSuccessful();
   return p;
  }
 }
 static final class Entry {
  final long id;final String title;final int position,duration;final boolean snow;
  Entry(Cursor c){
   id=c.getLong(0);title=c.getString(1);position=c.getInt(2);duration=c.getInt(3);snow=c.getInt(4)!=0;
  }
 }
 List<Entry> list(){
  List<Entry> items=new ArrayList<>();
  String sql="SELECT id,title,at_ms,duration,snow FROM projects ORDER BY id=(SELECT project FROM selection) DESC,updated DESC,id DESC";
  try(Cursor c=getReadableDatabase().rawQuery(sql,null)){while(c.moveToNext())items.add(new Entry(c));}
  return items;
 }
}
