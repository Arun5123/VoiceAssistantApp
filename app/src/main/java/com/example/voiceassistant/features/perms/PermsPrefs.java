package com.example.voiceassistant.features.perms;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.Set;

/** What the owner chose in the Permissions centre, kept on the phone. Every read and write is guarded. */
public final class PermsPrefs {
    private static final String PREFS = "perms_prefs";
    private static final String CHOSEN = "chosen", DONT_ASK = "dont_ask", LAST_SHOWN = "last_shown", FIRST_DONE = "first_done";

    private PermsPrefs() {}

    private static SharedPreferences p(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static Set<String> chosen(Context c) {
        return set(c, CHOSEN);
    }

    public static Set<String> dontAsk(Context c) {
        return set(c, DONT_ASK);
    }

    private static Set<String> set(Context c, String key) {
        try {
            Set<String> s = p(c).getStringSet(key, null);
            return s == null ? new HashSet<String>() : new HashSet<>(s);
        } catch (RuntimeException e) {
            return new HashSet<>();
        }
    }

    /** Remember what the owner ticked (chosen) and what they left unticked while it was off (don't ask again). */
    public static void saveChoice(Context c, Set<String> chosen, Set<String> dontAsk) {
        try {
            p(c).edit().putStringSet(CHOSEN, new HashSet<>(chosen)).putStringSet(DONT_ASK, new HashSet<>(dontAsk)).apply();
        } catch (RuntimeException e) {
            // Not saved; the centre simply asks again next time.
        }
    }

    public static boolean firstRunDone(Context c) {
        try {
            return p(c).getBoolean(FIRST_DONE, false);
        } catch (RuntimeException e) {
            return true;
        }
    }

    public static long lastShown(Context c) {
        try {
            return p(c).getLong(LAST_SHOWN, 0L);
        } catch (RuntimeException e) {
            return 0L;
        }
    }

    public static void markShown(Context c) {
        try {
            p(c).edit().putBoolean(FIRST_DONE, true).putLong(LAST_SHOWN, System.currentTimeMillis()).apply();
        } catch (RuntimeException e) {
            // Ignored: the worst case is one extra prompt.
        }
    }
}
