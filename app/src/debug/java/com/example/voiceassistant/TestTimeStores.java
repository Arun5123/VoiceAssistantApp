package com.example.voiceassistant;

import android.content.SharedPreferences;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Debug builds only. The "already done today" markers and next-ring times that scheduler ticks save while a QA fake
 * time is set would carry the fake date into the real days ahead (a tick of the 9:20 brief on a fake Monday saved
 * "Monday done", and the real Monday brief never came). DebugQa takes a {@link #snapshot} of exactly these keys when a
 * fake time starts and {@link #restore}s them when it ends (clear or expiry). Only these keys are touched, so the
 * user's own data in the same stores (watchlist, tasks, price alerts) is never rolled back.
 * Pure over the {@link SharedPreferences} interface, so the JVM tests can use an in-memory one.
 */
public final class TestTimeStores {
    private TestTimeStores() {}

    /** SharedPreferences file -> the keys a scheduler tick writes from its "now". */
    public static final Map<String, String[]> MARKERS = new LinkedHashMap<>();

    static {
        MARKERS.put("feature_trader", new String[]{"brief_open_day", "brief_close_day"});
        MARKERS.put("feature_morning", new String[]{"last_day"});
        MARKERS.put("Greetings", new String[]{"last_auto_day"});
        MARKERS.put("feature_friend", new String[]{"history", "stretch_since", "stretch_checked", "events"});
        MARKERS.put("feature_devkit", new String[]{"events", "morning_next", "breaks_next", "breaks_idx", "oncall_start_done", "oncall_end_done"});
        MARKERS.put("feature_invest", new String[]{"dividend_announced", "dividend_soon", "dividend_events", "disclaimer_day"});
    }

    /** Marks a key that did not exist (restore removes it). */
    private static final Object ABSENT = new Object();

    /** The current values of {@code keys} (absent ones remembered as absent). */
    public static Map<String, Object> snapshot(SharedPreferences prefs, String... keys) {
        Map<String, ?> all = prefs.getAll();
        Map<String, Object> out = new HashMap<>();
        for (String k : keys) {
            Object v = all.get(k);
            out.put(k, v == null ? ABSENT : v instanceof Set ? new java.util.HashSet<>((Set<?>) v) : v);
        }
        return out;
    }

    /** Puts every key of {@code snap} back as it was (synchronously, so a rebook right after reads the old values). */
    @SuppressWarnings("unchecked")
    public static void restore(SharedPreferences prefs, Map<String, Object> snap) {
        SharedPreferences.Editor e = prefs.edit();
        for (Map.Entry<String, Object> kv : snap.entrySet()) {
            String k = kv.getKey();
            Object v = kv.getValue();
            if (v == ABSENT) e.remove(k);
            else if (v instanceof String) e.putString(k, (String) v);
            else if (v instanceof Long) e.putLong(k, (Long) v);
            else if (v instanceof Integer) e.putInt(k, (Integer) v);
            else if (v instanceof Boolean) e.putBoolean(k, (Boolean) v);
            else if (v instanceof Float) e.putFloat(k, (Float) v);
            else if (v instanceof Set) e.putStringSet(k, (Set<String>) v);
        }
        e.commit();
    }
}
