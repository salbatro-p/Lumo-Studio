package ma.lumo.studio;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

/** LM-002. Two generated tones with the same display name, visible only to this test APK. */
public final class TestAudio extends ContentProvider {
 public boolean onCreate(){return true;}
 public String getType(Uri uri){return "audio/mpeg";}
 public Cursor query(Uri uri,String[] projection,String selection,String[] args,String order){
  MatrixCursor c=new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME});
  c.addRow(new Object[]{"lesson.mp3"});return c;
 }
 public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
  String name=uri.getLastPathSegment()+".mp3";
  if(!name.equals("2.mp3")&&!name.equals("3.mp3"))throw new FileNotFoundException();
  File file=new File(getContext().getCacheDir(),name);
  try(FileOutputStream out=new FileOutputStream(file)){
   out.write(Sound.read(getContext().getAssets().open(name),128*1024));
  }catch(IOException e){throw new FileNotFoundException(e.toString());}
  return ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY);
 }
 public Uri insert(Uri uri,ContentValues values){throw new UnsupportedOperationException();}
 public int update(Uri uri,ContentValues values,String where,String[] args){throw new UnsupportedOperationException();}
 public int delete(Uri uri,String where,String[] args){throw new UnsupportedOperationException();}
}
