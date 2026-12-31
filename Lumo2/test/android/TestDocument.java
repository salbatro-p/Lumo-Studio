package ma.lumo.studio;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.*;
import android.os.storage.StorageManager;
import android.provider.OpenableColumns;
import android.system.*;
import java.io.*;

/** Private QA provider. Exercise a real content URI, including short and unreadable saves. */
public final class TestDocument extends ContentProvider {
 static final String BASE="content://ma.lumo.studio.quality.documents/";
 static volatile boolean spaceExhausted;
 public boolean onCreate(){return true;}
 public String getType(Uri uri){return "application/octet-stream";}
 public Cursor query(Uri uri,String[] projection,String selection,String[] args,String order){
  MatrixCursor c=new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME});
  c.addRow(new Object[]{uri.getLastPathSegment()});return c;
 }
 public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
  String name=uri.getLastPathSegment();
  if(name==null||!name.matches("[a-zA-Z0-9-]+[.](glb|mp4|zip|txt)"))throw new FileNotFoundException();
  File file=new File(getContext().getExternalFilesDir("Evidence"),name);
  if(name.startsWith("full")&&mode.contains("w")){
   // Fail a real write after the first 4 KiB without filling or modifying device storage.
   spaceExhausted=false;
   try{
    return getContext().getSystemService(StorageManager.class).openProxyFileDescriptor(
     ParcelFileDescriptor.MODE_WRITE_ONLY,new ProxyFileDescriptorCallback(){
      public long onGetSize(){return 4096;}
      public int onWrite(long offset,int size,byte[] data)throws ErrnoException{
       if(offset<4096)return Math.min(size,4096-(int)offset);
       spaceExhausted=true;throw new ErrnoException("write",OsConstants.ENOSPC);
      }
      public void onRelease(){}
     },new Handler(Looper.getMainLooper()));
   }catch(IOException e){throw new FileNotFoundException(e.toString());}
  }
  if("r".equals(mode)){
   if(name.startsWith("unreadable"))throw new FileNotFoundException("Readback denied");
   if(name.startsWith("short"))try(RandomAccessFile f=new RandomAccessFile(file,"rw")){
    f.setLength(16);
   }catch(IOException e){throw new FileNotFoundException();}
   return ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY);
  }
  return ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_CREATE|ParcelFileDescriptor.MODE_WRITE_ONLY|ParcelFileDescriptor.MODE_TRUNCATE);
 }
 public Uri insert(Uri uri,ContentValues values){throw new UnsupportedOperationException();}
 public int update(Uri uri,ContentValues values,String where,String[] args){throw new UnsupportedOperationException();}
 public int delete(Uri uri,String where,String[] args){throw new UnsupportedOperationException();}
}
