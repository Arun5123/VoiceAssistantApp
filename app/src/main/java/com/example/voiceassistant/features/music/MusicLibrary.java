package com.example.voiceassistant.features.music;

import android.Manifest;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.util.Log;

import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The phone's songs from MediaStore.Audio, kept in memory. Scanning runs on a background thread;
 * readers always get the last finished snapshot (empty until the first scan ends or without permission).
 */
public final class MusicLibrary {
    private static final String TAG = "MusicLibrary";
    private static final long MAX_AGE_MS = 10 * 60 * 1000L;

    private static volatile List<MusicTrack> snapshot = Collections.emptyList();
    private static volatile long loadedAt;
    private static volatile boolean loading;

    private MusicLibrary() {}

    /** The songs as of the last finished scan. Never null. */
    public static List<MusicTrack> snapshot() {
        return snapshot;
    }

    /** Whether Jarvis may read the phone's audio files (READ_MEDIA_AUDIO, or READ_EXTERNAL_STORAGE below Android 13). */
    public static boolean hasPermission(Context ctx) {
        if (ctx == null) return false;
        try {
            String p = Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_AUDIO
                    : Manifest.permission.READ_EXTERNAL_STORAGE;
            return ContextCompat.checkSelfPermission(ctx, p) == android.content.pm.PackageManager.PERMISSION_GRANTED;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Starts a scan when the snapshot is missing or old. Cheap to call often; main thread safe. */
    public static void warm(Context ctx) {
        if (ctx == null || loading || !hasPermission(ctx)) return;
        if (loadedAt != 0 && System.currentTimeMillis() - loadedAt < MAX_AGE_MS) return;
        Context app = ctx.getApplicationContext();
        loading = true;
        new Thread(() -> {
            try {
                snapshot = scan(app);
            } catch (RuntimeException e) {
                Log.w(TAG, "Song scan failed", e);
            } finally {
                loadedAt = System.currentTimeMillis();
                loading = false;
            }
        }, "music-index").start();
    }

    /** True until the first scan after start has finished (and Jarvis may read songs): a request now would see no songs. */
    public static boolean firstScanPending(Context ctx) {
        return loadedAt == 0 && hasPermission(ctx);
    }

    /** Starts the first scan if needed and runs {@code then} on the main thread once it ended (at most ~6 s). */
    public static void afterFirstScan(Context ctx, Runnable then) {
        warm(ctx);
        android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
        new Thread(() -> {
            try {
                long until = System.currentTimeMillis() + 6000;
                while (loadedAt == 0 && System.currentTimeMillis() < until) Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            main.post(then);
        }, "music-wait").start();
    }

    private static List<MusicTrack> scan(Context ctx) {
        List<MusicTrack> out = new ArrayList<>();
        ContentResolver cr = ctx.getContentResolver();
        Map<Long, String> genres = genres(cr);
        String folderColumn = Build.VERSION.SDK_INT >= 29 ? MediaStore.Audio.Media.RELATIVE_PATH : "_data";
        String[] cols = {
                MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.DURATION, folderColumn};
        try (Cursor c = cr.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cols,
                MediaStore.Audio.Media.IS_MUSIC + " != 0", null, null)) {
            if (c == null) return out;
            while (c.moveToNext()) {
                long id = c.getLong(0);
                Uri uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id);
                MusicTrack t = new MusicTrack(id, uri.toString(), c.getString(1), c.getString(2), c.getString(3),
                        genres.get(id), c.getString(5), c.getLong(4));
                if (t.isSong()) out.add(t);
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Could not read the song list", e);
        }
        return out;
    }

    /** Audio id to genre name, from MediaStore's genre tables. The first genre a song is in wins. */
    private static Map<Long, String> genres(ContentResolver cr) {
        Map<Long, String> out = new HashMap<>();
        try (Cursor g = cr.query(MediaStore.Audio.Genres.EXTERNAL_CONTENT_URI,
                new String[]{MediaStore.Audio.Genres._ID, MediaStore.Audio.Genres.NAME}, null, null, null)) {
            if (g == null) return out;
            while (g.moveToNext()) {
                long gid = g.getLong(0);
                String name = g.getString(1);
                if (name == null || name.trim().isEmpty()) continue;
                Uri members = MediaStore.Audio.Genres.Members.getContentUri("external", gid);
                try (Cursor m = cr.query(members, new String[]{MediaStore.Audio.Genres.Members.AUDIO_ID},
                        null, null, null)) {
                    if (m == null) continue;
                    while (m.moveToNext()) {
                        long audioId = m.getLong(0);
                        if (!out.containsKey(audioId)) out.put(audioId, name);
                    }
                }
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Could not read genres", e);
        }
        return out;
    }
}
