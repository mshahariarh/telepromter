package com.gdstudio.teleprompter;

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

/** Lets other apps (WhatsApp, Telegram, Drive…) read the PDF we share. Read-only, cache/share folder only. */
public class ShareProvider extends ContentProvider {

    static final String AUTH = "com.gdstudio.teleprompter.share";

    static File dir(Context c) {
        File d = new File(c.getCacheDir(), "share");
        d.mkdirs();
        return d;
    }

    static Uri uri(File f) {
        return Uri.parse("content://" + AUTH + "/" + Uri.encode(f.getName()));
    }

    private File file(Uri u) {
        String name = u.getLastPathSegment();
        if (name == null || name.contains("/") || name.contains("..")) return null;
        File f = new File(dir(getContext()), name);
        return f.exists() ? f : null;
    }

    @Override
    public boolean onCreate() { return true; }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
        File f = file(uri);
        if (f == null) return null;
        if (projection == null) projection = new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        java.util.List<String> cols = new java.util.ArrayList<>();
        java.util.List<Object> vals = new java.util.ArrayList<>();
        for (String p : projection) {
            if (OpenableColumns.DISPLAY_NAME.equals(p)) { cols.add(p); vals.add(f.getName()); }
            else if (OpenableColumns.SIZE.equals(p)) { cols.add(p); vals.add(f.length()); }
        }
        MatrixCursor mc = new MatrixCursor(cols.toArray(new String[0]), 1);
        mc.addRow(vals.toArray());
        return mc;
    }

    @Override
    public String getType(Uri uri) {
        String n = uri.getLastPathSegment();
        if (n != null && n.endsWith(".pdf")) return "application/pdf";
        if (n != null && n.endsWith(".txt")) return "text/plain";
        return "application/octet-stream";
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        File f = file(uri);
        if (f == null) throw new FileNotFoundException(uri.toString());
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Uri insert(Uri uri, ContentValues v) { return null; }

    @Override
    public int delete(Uri uri, String s, String[] a) { return 0; }

    @Override
    public int update(Uri uri, ContentValues v, String s, String[] a) { return 0; }
}
