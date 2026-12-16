package ru.dharma.calendar;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

/** Exposes only the public bundled PUSH tone at an upgrade-stable content URI. */
public final class NotificationSoundProvider extends ContentProvider {
    static Uri uri(Context context){return Uri.parse("content://"+context.getPackageName()+".notification-sound/chime.wav");}
    private boolean valid(Uri requested){return uri(getContext()).equals(requested);}
    @Override public boolean onCreate(){return true;}
    private synchronized File tone()throws IOException{
        File file=new File(getContext().getFilesDir(),"push-chime-v1.wav");
        if(!file.isFile()||file.length()==0){
            File temp=new File(file.getPath()+".tmp");
            try(InputStream in=getContext().getResources().openRawResource(R.raw.notification_chime);FileOutputStream out=new FileOutputStream(temp)){
                byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);
            }
            if(!temp.renameTo(file)){temp.delete();throw new IOException("Cannot prepare notification tone");}
        }
        return file;
    }
    @Override public ParcelFileDescriptor openFile(Uri requested,String mode)throws FileNotFoundException{
        if(!valid(requested)||!"r".equals(mode))throw new FileNotFoundException("Read-only notification tone");
        try{return ParcelFileDescriptor.open(tone(),ParcelFileDescriptor.MODE_READ_ONLY);}catch(IOException error){throw new FileNotFoundException(error.getMessage());}
    }
    @Override public String getType(Uri requested){return valid(requested)?"audio/wav":null;}
    @Override public Cursor query(Uri requested,String[] projection,String selection,String[] args,String sort){
        if(!valid(requested))return null;
        String[] columns=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;MatrixCursor cursor=new MatrixCursor(columns);Object[] values=new Object[columns.length];
        try{for(int n=0;n<columns.length;n++)values[n]=OpenableColumns.DISPLAY_NAME.equals(columns[n])?"chime.wav":OpenableColumns.SIZE.equals(columns[n])?tone().length():null;cursor.addRow(values);}catch(IOException unavailable){return cursor;}
        return cursor;
    }
    @Override public Uri insert(Uri uri,ContentValues values){throw new UnsupportedOperationException("Read only");}
    @Override public int update(Uri uri,ContentValues values,String selection,String[] args){throw new UnsupportedOperationException("Read only");}
    @Override public int delete(Uri uri,String selection,String[] args){throw new UnsupportedOperationException("Read only");}
}
