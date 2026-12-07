package com.example.voiceassistant.features.phonehealth;

import android.app.ActivityOptions;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.Log;

import com.example.voiceassistant.features.api.JsonStore;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Files Jarvis moved to Android's bin (MediaStore trash, Android 11+). Every move, restore and
 * permanent delete goes through Android's own confirmation dialog, and only after the user's yes in
 * the conversation. Remembers what was binned (30 days) so "restore the files you cleaned" and
 * "empty the cleanup bin" work later.
 */
final class FileBin {
    private static final String TAG = "FileBin";
    private static final String KEY = "bin";
    static final long KEEP_MS = 30L * AppPicks.DAY;

    private FileBin() {}

    static final class Entry {
        final String uri;
        final String name;
        final long size;
        final long at;

        Entry(String uri, String name, long size, long at) {
            this.uri = uri;
            this.name = name;
            this.size = size;
            this.at = at;
        }
    }

    /** Asks Android to move the files to the bin; false on Android 10 and older or when it can't ask. */
    static boolean moveToBin(Context ctx, List<MediaFile> files) {
        if (Build.VERSION.SDK_INT < 30 || files.isEmpty()) return false;
        List<Uri> uris = new ArrayList<>();
        for (MediaFile f : files) uris.add(Uri.parse(f.uri));
        try {
            if (!launch(ctx, MediaStore.createTrashRequest(ctx.getContentResolver(), uris, true))) return false;
        } catch (RuntimeException e) {
            Log.w(TAG, "trash request", e);
            return false;
        }
        JsonStore store = JsonStore.of(ctx, "phonehealth");
        JSONArray arr = prune(store.array(KEY), System.currentTimeMillis());
        long now = System.currentTimeMillis();
        try {
            for (MediaFile f : files) {
                arr.put(new JSONObject().put("uri", f.uri).put("name", f.name).put("size", f.size).put("at", now));
            }
        } catch (org.json.JSONException ignored) {
            // keep what fit
        }
        store.put(KEY, arr);
        return true;
    }

    /** What is (probably) still in the bin, newest first. */
    static List<Entry> binned(Context ctx) {
        JSONArray arr = prune(JsonStore.of(ctx, "phonehealth").array(KEY), System.currentTimeMillis());
        List<Entry> out = new ArrayList<>();
        for (int i = arr.length() - 1; i >= 0; i--) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            out.add(new Entry(o.optString("uri"), o.optString("name"), o.optLong("size"), o.optLong("at")));
        }
        return out;
    }

    /** Asks Android to bring the binned files back. */
    static boolean restore(Context ctx, List<Entry> entries) {
        if (Build.VERSION.SDK_INT < 30 || entries.isEmpty()) return false;
        try {
            boolean ok = launch(ctx, MediaStore.createTrashRequest(ctx.getContentResolver(), uris(entries), false));
            if (ok) forget(ctx);
            return ok;
        } catch (RuntimeException e) {
            Log.w(TAG, "restore request", e);
            return false;
        }
    }

    /** Asks Android to delete the binned files for good (its dialog is the last check). */
    static boolean deleteForGood(Context ctx, List<Entry> entries) {
        if (Build.VERSION.SDK_INT < 30 || entries.isEmpty()) return false;
        try {
            boolean ok = launch(ctx, MediaStore.createDeleteRequest(ctx.getContentResolver(), uris(entries)));
            if (ok) forget(ctx);
            return ok;
        } catch (RuntimeException e) {
            Log.w(TAG, "delete request", e);
            return false;
        }
    }

    private static void forget(Context ctx) {
        JsonStore.of(ctx, "phonehealth").put(KEY, new JSONArray());
    }

    private static List<Uri> uris(List<Entry> entries) {
        List<Uri> out = new ArrayList<>();
        for (Entry e : entries) out.add(Uri.parse(e.uri));
        return out;
    }

    private static JSONArray prune(JSONArray arr, long now) {
        JSONArray out = new JSONArray();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o != null && now - o.optLong("at") < KEEP_MS) out.put(o);
        }
        return out;
    }

    /** Shows Android's confirmation dialog from the background service. */
    private static boolean launch(Context ctx, PendingIntent pi) {
        if (pi == null) return false;
        try {
            Bundle opts = null;
            if (Build.VERSION.SDK_INT >= 34) {
                opts = ActivityOptions.makeBasic()
                        .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                        .toBundle();
            }
            ctx.startIntentSender(pi.getIntentSender(), null, Intent.FLAG_ACTIVITY_NEW_TASK, Intent.FLAG_ACTIVITY_NEW_TASK, 0, opts);
            return true;
        } catch (Exception e) {
            Log.w(TAG, "startIntentSender", e);
            try {
                pi.send();
                return true;
            } catch (PendingIntent.CanceledException ce) {
                return false;
            }
        }
    }
}
