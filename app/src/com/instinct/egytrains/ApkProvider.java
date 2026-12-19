package com.instinct.egytrains;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * Hands the downloaded update APK to the system installer. One read-only file, cache/update.apk,
 * never exported; the installer gets a one-shot read grant with the intent.
 */
public class ApkProvider extends ContentProvider {
    static final String AUTH = "com.instinct.egytrains.apk";

    static Uri uri() {
        return Uri.parse("content://" + AUTH + "/update.apk");
    }

    static File file(Context c) {
        return new File(c.getCacheDir(), "update.apk");
    }

    @Override public boolean onCreate() { return true; }

    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }

    @Override public String getType(Uri u) { return "application/vnd.android.package-archive"; }

    @Override public Uri insert(Uri u, ContentValues v) { return null; }

    @Override public int delete(Uri u, String s, String[] a) { return 0; }

    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }

    @Override public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException {
        return ParcelFileDescriptor.open(file(getContext()), ParcelFileDescriptor.MODE_READ_ONLY);
    }
}
