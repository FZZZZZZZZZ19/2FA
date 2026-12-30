package app.pulse.totp;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

// Only the completed update can be read. No caller-supplied filesystem paths.
public final class UpdateProvider extends ContentProvider {
    private static final Uri BASE=Uri.parse("content://app.pulse.totp.update");
    static Uri uri(File apk){return Uri.withAppendedPath(BASE,apk.getName());}
    static final String MIME="application/vnd.android.package-archive";
    private File resolve(Uri request){
        File file=UpdateFiles.readable(getContext().getCacheDir(),request.getLastPathSegment());
        return file!=null&&uri(file).equals(request)?file:null;
    }
    @Override public boolean onCreate(){return true;}
    @Override public String getType(Uri uri){return resolve(uri)!=null?MIME:null;}
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode) throws FileNotFoundException {
        File file=resolve(uri);
        if(file==null||!"r".equals(mode))throw new FileNotFoundException();
        return ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String sort){
        File file=resolve(uri);
        if(file==null)return null;
        String[] names=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;
        MatrixCursor result=new MatrixCursor(names);
        MatrixCursor.RowBuilder row=result.newRow();
        for(String col:names){
            if(OpenableColumns.DISPLAY_NAME.equals(col))row.add(file.getName());
            else if(OpenableColumns.SIZE.equals(col))row.add(file.length());
            else row.add(null);
        }
        return result;
    }
    @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
    @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}
