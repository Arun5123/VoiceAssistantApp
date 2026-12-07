package com.example.voiceassistant.features.music;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashMap;
import java.util.Map;

/** The user's mood tags, kept in this app's own preferences (never sent anywhere). */
public final class MusicTagStore {
    private static final String PREFS = "jarvis_music";
    private static final String KEY = "tags";

    private MusicTagStore() {}

    /** Song key to mood. Empty when nothing is tagged or the preferences can't be read. */
    public static Map<String, String> load(Context ctx) {
        if (ctx == null) return new HashMap<>();
        try {
            SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            return MusicTagCodec.decode(p.getString(KEY, ""));
        } catch (RuntimeException e) {
            return new HashMap<>();
        }
    }

    /** Tags a song with a mood. False when the mood is unknown or the save fails. */
    public static boolean save(Context ctx, String key, String mood) {
        if (ctx == null || key == null || !MusicMoods.ALL.contains(mood)) return false;
        try {
            Map<String, String> tags = load(ctx);
            tags.put(key, mood);
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putString(KEY, MusicTagCodec.encode(tags)).apply();
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
