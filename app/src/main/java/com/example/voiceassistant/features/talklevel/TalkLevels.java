package com.example.voiceassistant.features.talklevel;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.util.Log;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * The saved talk level (quiet, normal, chatty) and the two Android-facing helpers the speaking code uses. Read with
 * {@link #get}; the policy itself is {@link TalkLevel}. Never throws: any failure means NORMAL (today's behaviour).
 */
public final class TalkLevels {
    private static final String TAG = "TalkLevels";
    private static final String PREFS = "talklevel";
    private static final String K_LEVEL = "level";
    private static final AtomicInteger TURN = new AtomicInteger();

    private TalkLevels() {}

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static TalkLevel get(Context c) {
        try {
            if (c == null) return TalkLevel.NORMAL;
            return TalkLevel.fromKey(prefs(c).getString(K_LEVEL, TalkLevel.NORMAL.key));
        } catch (RuntimeException e) {
            return TalkLevel.NORMAL;
        }
    }

    public static void set(Context c, TalkLevel level) {
        try {
            prefs(c).edit().putString(K_LEVEL, (level == null ? TalkLevel.NORMAL : level).key).apply();
        } catch (RuntimeException e) {
            Log.w(TAG, "talk level not saved: " + e.getMessage());
        }
    }

    /** The follow-up after a reply at the saved level ({@code normalPick}: the normal rotation's choice). */
    public static String followUp(Context c, String normalPick, boolean tamil) {
        return get(c).followUp(normalPick, tamil, TURN.getAndIncrement());
    }

    /** Quiet speaks a little softer: adds the TTS volume to {@code params}. Normal and chatty leave the bundle untouched. */
    public static void addVolume(Context c, Bundle params) {
        try {
            TalkLevel l = get(c);
            if (params != null && l.changesVolume()) params.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, l.volume);
        } catch (RuntimeException e) {
            Log.w(TAG, "volume not set: " + e.getMessage());
        }
    }
}
