package app.pulse.totp;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

// Only the completed update can be read. No caller-supplied filesystem paths.
public final class UpdateProvider extends ContentProvider {
    static final Uri URI=Uri.parse("content://app.pulse.totp.update/Pulse2FA.apk");
    static final String MIME="application/vnd.android.package-archive";
    static File apk(Context context){return new File(context.getCacheDir(),"update.apk");}
    @Override public boolean onCreate(){return true;}
    @Override public String getType(Uri uri){return URI.equals(uri)?MIME:null;}
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode) throws FileNotFoundException {
        if(!URI.equals(uri)||!"r".equals(mode))throw new FileNotFoundException();
        return ParcelFileDescriptor.open(apk(getContext()),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String sort){
        if(!URI.equals(uri))return null;
        String[] names=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;
        MatrixCursor result=new MatrixCursor(names);
        MatrixCursor.RowBuilder row=result.newRow();
        for(String col:names){
            if(OpenableColumns.DISPLAY_NAME.equals(col))row.add("Pulse2FA.apk");
            else if(OpenableColumns.SIZE.equals(col))row.add(apk(getContext()).length());
            else row.add(null);
        }
        return result;
    }
    @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
    @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}
