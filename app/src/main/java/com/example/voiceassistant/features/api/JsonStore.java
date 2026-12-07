package com.example.voiceassistant.features.api;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * A feature's own small store (SharedPreferences "feature_<name>", included in backups). Values
 * are JSON so lists and records need no schema. Thread-safe enough for voice-command use.
 */
public final class JsonStore {
    /** Where a value that no longer parses is kept, instead of being silently replaced by an empty list (A01). */
    public static final String CORRUPT_PREFIX = "__corrupt__";

    private final SharedPreferences prefs;

    private JsonStore(SharedPreferences prefs) {
        this.prefs = prefs;
    }

    public static JsonStore of(Context context, String feature) {
        return new JsonStore(context.getApplicationContext().getSharedPreferences("feature_" + feature, Context.MODE_PRIVATE));
    }

    public synchronized JSONArray array(String key) {
        String raw = prefs.getString(key, "[]");
        try {
            return new JSONArray(raw);
        } catch (JSONException e) {
            keepCorrupt(key, raw);
            return new JSONArray();
        }
    }

    public synchronized JSONObject object(String key) {
        String raw = prefs.getString(key, "{}");
        try {
            return new JSONObject(raw);
        } catch (JSONException e) {
            keepCorrupt(key, raw);
            return new JSONObject();
        }
    }

    /**
     * A value that failed to parse is copied aside before the empty result goes back, so the bad text can be
     * inspected or repaired later. The first copy wins: a second read of the same key does not overwrite it.
     */
    private void keepCorrupt(String key, String raw) {
        String backup = CORRUPT_PREFIX + key;
        if (raw == null || raw.trim().isEmpty() || prefs.contains(backup)) return;
        prefs.edit().putString(backup, raw).apply();
    }

    public synchronized void put(String key, JSONArray value) {
        prefs.edit().putString(key, value.toString()).apply();
    }

    public synchronized void put(String key, JSONObject value) {
        prefs.edit().putString(key, value.toString()).apply();
    }

    public String string(String key, String fallback) {
        return prefs.getString(key, fallback);
    }

    public void put(String key, String value) {
        prefs.edit().putString(key, value).apply();
    }

    public boolean flag(String key, boolean fallback) {
        return prefs.getBoolean(key, fallback);
    }

    public void put(String key, boolean value) {
        prefs.edit().putBoolean(key, value).apply();
    }

    public long number(String key, long fallback) {
        return prefs.getLong(key, fallback);
    }

    public void put(String key, long value) {
        prefs.edit().putLong(key, value).apply();
    }
}
