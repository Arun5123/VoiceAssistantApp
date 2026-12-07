package com.example.voiceassistant.features.listenviz;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.VibrationEffect;
import android.os.Vibrator;

/** Optional short tick when listening starts. Off by default; switch in prefs "listenviz" key "haptic". */
public final class ListenHaptics {
    private static final String PREFS = "listenviz";
    private static final String KEY = "haptic";

    private ListenHaptics() {}

    public static boolean isOn(Context c) {
        try {
            return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false);
        } catch (RuntimeException e) {
            return false;
        }
    }

    public static void setOn(Context c, boolean on) {
        try {
            SharedPreferences.Editor e = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
            e.putBoolean(KEY, on).apply();
        } catch (RuntimeException ignored) {
        }
    }

    public static void tick(Context c) {
        try {
            if (!isOn(c)) return;
            Vibrator v = (Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null && v.hasVibrator()) v.vibrate(VibrationEffect.createOneShot(25, 80));
        } catch (RuntimeException ignored) {
        }
    }
}
