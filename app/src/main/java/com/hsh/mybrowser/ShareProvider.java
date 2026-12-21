package com.hsh.mybrowser;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.List;

/**
 * 캐시 폴더(cacheDir/share/)의 사진 파일을 다른 앱(구글 렌즈)에 읽기 전용으로 내주는 아주 작은 ContentProvider.
 * AndroidX가 없어 FileProvider를 못 쓰므로 직접 만듦. manifest: exported=false + grantUriPermissions=true
 * → 우리가 FLAG_GRANT_READ_URI_PERMISSION으로 보낸 주소만 그 앱이 읽을 수 있음.
 * 주소: content://com.hsh.mybrowser.share/lens.jpg (폴더 없이 이름 하나만, ImageSearch.Pure.isSafeName으로 경로 탈출 막음)
 * ※ manifest가 이름으로 만들므로 public 클래스여야 함.
 */
public class ShareProvider extends ContentProvider {

    static String authority(Context c) {
        return c.getPackageName() + ".share";
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    /** 주소 → 캐시 파일. 이상한 주소면 null */
    private File fileFor(Uri uri) {
        Context c = getContext();
        if (c == null || uri == null) return null;
        List<String> seg = uri.getPathSegments();
        if (seg == null || seg.size() != 1) return null;
        String name = seg.get(0);
        if (!ImageSearch.Pure.isSafeName(name)) return null;
        try {
            File dir = new File(c.getCacheDir(), ImageSearch.DIR).getCanonicalFile();
            File f = new File(dir, name).getCanonicalFile();
            if (!dir.equals(f.getParentFile()) || !f.isFile()) return null;
            return f;
        } catch (IOException e) {
            return null;
        }
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (mode == null || !mode.equals("r")) throw new FileNotFoundException("읽기만 가능");
        File f = fileFor(uri);
        if (f == null) throw new FileNotFoundException("없는 파일");
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public String getType(Uri uri) {
        File f = fileFor(uri);
        return f == null ? null : ImageSearch.Pure.mimeForName(f.getName());
    }

    /** 받는 앱이 파일 이름·크기를 물어볼 때 (OpenableColumns만) */
    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        File f = fileFor(uri);
        if (f == null) return null;
        String[] cols = projection != null ? projection : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor mc = new MatrixCursor(cols, 1);
        Object[] row = new Object[cols.length];
        for (int i = 0; i < cols.length; i++) {
            if (OpenableColumns.DISPLAY_NAME.equals(cols[i])) row[i] = f.getName();
            else if (OpenableColumns.SIZE.equals(cols[i])) row[i] = f.length();
        }
        mc.addRow(row);
        return mc;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
