package com.example.voiceassistant.features.sheets;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;

/**
 * Saves the .xlsx files to Downloads/Jarvis/ through MediaStore (no storage permission) and overwrites the one of the same name.
 * Before Android 10 the file goes to the app's own Documents folder instead. Never throws.
 */
public final class SheetsFiles {
    private SheetsFiles() {}

    private static final String TAG = "SheetsFiles";
    public static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    public static final String FOLDER = "Download/Jarvis/";

    public static final class Saved {
        public final boolean ok;
        /** Content uri (Android 10+), else null. */
        public final Uri uri;
        /** Where it is, in words: "Downloads/Jarvis/Jarvis-Money.xlsx". */
        public final String where;

        Saved(boolean ok, Uri uri, String where) {
            this.ok = ok;
            this.uri = uri;
            this.where = where;
        }
    }

    public static Saved save(Context ctx, String name, byte[] bytes) {
        if (bytes == null || bytes.length == 0) return new Saved(false, null, "");
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return saveMediaStore(ctx, name, bytes);
            File dir = new File(ctx.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS), "Jarvis");
            if (!dir.exists() && !dir.mkdirs()) return new Saved(false, null, "");
            File f = new File(dir, name);
            try (FileOutputStream out = new FileOutputStream(f)) {
                out.write(bytes);
            }
            return new Saved(true, null, f.getAbsolutePath());
        } catch (java.io.IOException | RuntimeException e) {
            Log.w(TAG, "Couldn't save " + name + ": " + e.getMessage());
            return new Saved(false, null, "");
        }
    }

    @androidx.annotation.RequiresApi(android.os.Build.VERSION_CODES.Q)
    private static Saved saveMediaStore(Context ctx, String name, byte[] bytes) {
        try {
            ContentResolver cr = ctx.getContentResolver();
            Uri existing = find(cr, name);
            Uri target = existing;
            if (target == null) {
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                v.put(MediaStore.MediaColumns.MIME_TYPE, XLSX);
                v.put(MediaStore.MediaColumns.RELATIVE_PATH, FOLDER);
                target = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            }
            if (target == null) return new Saved(false, null, "");
            try (OutputStream out = cr.openOutputStream(target, "wt")) {
                if (out == null) return new Saved(false, null, "");
                out.write(bytes);
            }
            return new Saved(true, target, "Downloads/Jarvis/" + name);
        } catch (java.io.IOException | RuntimeException e) {
            Log.w(TAG, "Couldn't save " + name + ": " + e.getMessage());
            return new Saved(false, null, "");
        }
    }

    @androidx.annotation.RequiresApi(android.os.Build.VERSION_CODES.Q)
    private static Uri find(ContentResolver cr, String name) {
        try (Cursor c = cr.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI, new String[]{MediaStore.MediaColumns._ID},
                MediaStore.MediaColumns.DISPLAY_NAME + "=? AND " + MediaStore.MediaColumns.RELATIVE_PATH + "=?",
                new String[]{name, FOLDER}, null)) {
            if (c != null && c.moveToFirst()) {
                return android.content.ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, c.getLong(0));
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Lookup failed: " + e.getMessage());
        }
        return null;
    }

    /** A chooser to send the saved file to another app, or null when there is no uri (before Android 10). */
    public static Intent shareIntent(Saved s, String title) {
        if (s == null || !s.ok || s.uri == null) return null;
        Intent send = new Intent(Intent.ACTION_SEND).setType(XLSX).putExtra(Intent.EXTRA_STREAM, s.uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        return Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }
}
