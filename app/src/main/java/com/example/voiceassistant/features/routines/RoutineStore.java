package com.example.voiceassistant.features.routines;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Recurring reminders, persisted in SharedPreferences "RoutineReminders" (id -> JSON) so they can
 * be re-registered after a reboot. Also holds the hourly-announcement switch.
 */
public final class RoutineStore {
    private static final String TAG = "RoutineStore";
    private static final String PREFS = "RoutineReminders";
    private static final String SETTINGS = "RoutineSettings";
    private static final String KEY_HOURLY = "hourly_announcements";

    private RoutineStore() {}

    public static final class Entry {
        public final int id;
        public final String text;
        /** Tamil wording when the reminder was set in Tamil mode, else "". */
        public final String textTamil;
        public final Recurrence recurrence;
        /** When the alarm is set to ring next. */
        public final long next;

        Entry(int id, String text, String textTamil, Recurrence recurrence, long next) {
            this.id = id;
            this.text = text;
            this.textTamil = textTamil == null ? "" : textTamil;
            this.recurrence = recurrence;
            this.next = next;
        }

        Entry withNext(long n) {
            return new Entry(id, text, textTamil, recurrence, n);
        }
    }

    /** Saves a new reminder and returns it (not yet scheduled). */
    public static Entry add(Context context, String text, String textTamil, Recurrence r, long next) {
        // 7xxxxxxx ids keep clear of the built-in reminders' time-based ids and other notifications.
        int id = 70_000_000 + (int) (System.currentTimeMillis() / 1000 % 9_999_999);
        while (prefs(context).contains(String.valueOf(id))) id++;
        Entry e = new Entry(id, text, textTamil, r, next);
        save(context, e);
        return e;
    }

    public static void save(Context context, Entry e) {
        try {
            String json = new JSONObject()
                    .put("text", e.text)
                    .put("ta", e.textTamil)
                    .put("rec", e.recurrence.encode())
                    .put("next", e.next)
                    .toString();
            prefs(context).edit().putString(String.valueOf(e.id), json).apply();
        } catch (JSONException ex) {
            Log.e(TAG, "Failed to save routine", ex);
        }
        // The home-screen widget shows the next reminder.
        com.example.voiceassistant.features.widget.WidgetUpdater.refresh(context);
    }

    public static Entry get(Context context, int id) {
        String raw = prefs(context).getString(String.valueOf(id), null);
        return raw == null ? null : parse(id, raw);
    }

    public static List<Entry> all(Context context) {
        List<Entry> out = new ArrayList<>();
        for (Map.Entry<String, ?> kv : prefs(context).getAll().entrySet()) {
            try {
                Entry e = parse(Integer.parseInt(kv.getKey()), String.valueOf(kv.getValue()));
                if (e != null) out.add(e);
            } catch (NumberFormatException ignored) {
                // Not one of ours.
            }
        }
        return out;
    }

    public static void remove(Context context, int id) {
        prefs(context).edit().remove(String.valueOf(id)).apply();
        com.example.voiceassistant.features.widget.WidgetUpdater.refresh(context);
    }

    private static Entry parse(int id, String raw) {
        try {
            JSONObject o = new JSONObject(raw);
            Recurrence r = Recurrence.decode(o.optString("rec"));
            if (r == null) return null;
            return new Entry(id, o.optString("text"), o.optString("ta"), r, o.optLong("next"));
        } catch (JSONException e) {
            Log.w(TAG, "Corrupt routine " + id, e);
            return null;
        }
    }

    public static boolean isHourlyOn(Context context) {
        return context.getSharedPreferences(SETTINGS, Context.MODE_PRIVATE).getBoolean(KEY_HOURLY, false);
    }

    public static void setHourlyOn(Context context, boolean on) {
        context.getSharedPreferences(SETTINGS, Context.MODE_PRIVATE).edit().putBoolean(KEY_HOURLY, on).apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
