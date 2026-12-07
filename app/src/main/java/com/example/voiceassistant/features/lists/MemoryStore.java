package com.example.voiceassistant.features.lists;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Persists remembered facts (key "memory" in "feature_lists"). Keeps a cached copy so
 * {@link MemoryFeature#matches} can tell whether "what is my locker number" is something it knows
 * without a Context; the cache is filled by the app-start hook and on every load/save.
 */
public final class MemoryStore {
    private static final String KEY = "memory";
    private static volatile MemoryBook cache;

    private MemoryStore() {}

    /** Everything the user asked Jarvis to remember, as written (for personal search). */
    public static java.util.List<String> facts(Context context) {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (MemoryBook.Fact f : load(context).all()) out.add(f.text);
        return out;
    }

    static synchronized MemoryBook load(Context context) {
        MemoryBook book = new MemoryBook();
        try {
            JSONArray arr = new JSONArray(ListsStore.prefs(context).getString(KEY, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null) book.all().add(new MemoryBook.Fact(o.optString("t"), o.optLong("at")));
            }
        } catch (Exception ignored) {
            // Corrupt data: start empty rather than crash.
        }
        cache = book;
        return book;
    }

    static synchronized void save(Context context, MemoryBook book) {
        JSONArray arr = new JSONArray();
        try {
            for (MemoryBook.Fact f : book.all()) arr.put(new JSONObject().put("t", f.text).put("at", f.at));
        } catch (Exception ignored) {
            return;
        }
        ListsStore.prefs(context).edit().putString(KEY, arr.toString()).apply();
        cache = book;
    }

    /** The cached facts, or null before the first load. */
    static MemoryBook cached() {
        return cache;
    }
}
