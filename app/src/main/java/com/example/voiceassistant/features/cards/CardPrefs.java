package com.example.voiceassistant.features.cards;

import android.content.Context;
import android.content.SharedPreferences;

/** The one setting of the pop-ups: on (default) or off by voice ("stop showing pop-ups"). */
public final class CardPrefs {
    private static final String FILE = "jarvis_cards";
    private static final String KEY_ON = "popups_on";

    private CardPrefs() {}

    public static boolean enabled(Context c) {
        try {
            return prefs(c).getBoolean(KEY_ON, true);
        } catch (RuntimeException e) {
            return true;
        }
    }

    public static void setEnabled(Context c, boolean on) {
        try {
            prefs(c).edit().putBoolean(KEY_ON, on).apply();
        } catch (RuntimeException ignored) {
        }
    }

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }
}
