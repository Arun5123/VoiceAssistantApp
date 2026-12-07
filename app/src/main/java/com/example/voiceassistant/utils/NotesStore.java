package com.example.voiceassistant.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Voice notes ("note down ...", "read my notes"), stored locally on the device. */
public class NotesStore {
    private static final String TAG = "NotesStore";
    private static final String PREFS = "VoiceNotes";
    private static final String KEY = "notes";
    private static final int MAX_NOTES = 200;

    public static synchronized void add(Context context, String text) {
        JSONArray notes = load(context);
        try {
            notes.put(new JSONObject().put("text", text).put("time", System.currentTimeMillis()));
        } catch (JSONException e) {
            Log.e(TAG, "Failed to add note", e);
            return;
        }
        while (notes.length() > MAX_NOTES) notes.remove(0);
        save(context, notes);
    }

    /** Most recent first. */
    public static synchronized List<String> recent(Context context, int limit) {
        JSONArray notes = load(context);
        List<String> result = new ArrayList<>();
        for (int i = notes.length() - 1; i >= 0 && result.size() < limit; i--) {
            JSONObject note = notes.optJSONObject(i);
            if (note != null) result.add(note.optString("text"));
        }
        return result;
    }

    public static synchronized int count(Context context) {
        return load(context).length();
    }

    public static synchronized void clear(Context context) {
        save(context, new JSONArray());
    }

    private static JSONArray load(Context context) {
        String raw = prefs(context).getString(KEY, "[]");
        try {
            return new JSONArray(raw);
        } catch (JSONException e) {
            Log.e(TAG, "Corrupt notes; starting fresh", e);
            return new JSONArray();
        }
    }

    private static void save(Context context, JSONArray notes) {
        prefs(context).edit().putString(KEY, notes.toString()).apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
