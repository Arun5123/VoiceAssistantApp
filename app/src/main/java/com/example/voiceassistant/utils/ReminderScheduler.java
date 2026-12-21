package com.example.voiceassistant.utils;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.util.Log;

import com.example.voiceassistant.receivers.ReminderReceiver;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Map;

/**
 * Schedules spoken reminders with AlarmManager. Reminders are persisted so BootReceiver can
 * re-register them after a reboot (alarms do not survive one).
 */
public class ReminderScheduler {
    private static final String TAG = "ReminderScheduler";
    private static final String PREFS = "Reminders";
    public static final String EXTRA_ID = "reminder_id";
    public static final String EXTRA_TEXT = "reminder_text";


    public static void schedule(Context context, String text, long triggerAtMillis) {
        int id = freeId(System.currentTimeMillis(), prefs(context).getAll().keySet());
        try {
            String json = new JSONObject().put("text", text).put("at", triggerAtMillis).toString();
            prefs(context).edit().putString(String.valueOf(id), json).apply();
        } catch (JSONException e) {
            Log.e(TAG, "Failed to persist reminder", e);
        }
        setAlarm(context, id, text, triggerAtMillis);
        // The home-screen widget shows the next reminder.
        com.example.voiceassistant.features.widget.WidgetUpdater.refresh(context);
    }

    /**
     * An id no stored reminder uses: from the clock, moved on past ids already taken (two reminders
     * set in the same millisecond would otherwise overwrite each other's alarm).
     */
    static int freeId(long nowMillis, java.util.Set<String> taken) {
        int id = (int) (nowMillis & 0x7FFFFFFF);
        while (taken.contains(String.valueOf(id))) id = (id + 1) & 0x7FFFFFFF;
        return id;
    }

    public static void remove(Context context, int id) {
        prefs(context).edit().remove(String.valueOf(id)).apply();
        com.example.voiceassistant.features.widget.WidgetUpdater.refresh(context);
    }

    /** Re-registers stored reminders; ones that were missed while off fire right away. */
    public static void rescheduleAll(Context context) {
        long now = System.currentTimeMillis();
        for (Map.Entry<String, ?> entry : prefs(context).getAll().entrySet()) {
            try {
                JSONObject obj = new JSONObject(String.valueOf(entry.getValue()));
                long at = Math.max(obj.getLong("at"), now + 5000);
                setAlarm(context, Integer.parseInt(entry.getKey()), obj.getString("text"), at);
            } catch (JSONException | NumberFormatException e) {
                Log.e(TAG, "Dropping corrupt reminder " + entry.getKey(), e);
                prefs(context).edit().remove(entry.getKey()).apply();
            }
        }
    }

    private static void setAlarm(Context context, int id, String text, long triggerAtMillis) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        Intent intent = new Intent(context, ReminderReceiver.class)
                .putExtra(EXTRA_ID, id)
                .putExtra(EXTRA_TEXT, text);
        PendingIntent pi = PendingIntent.getBroadcast(context, id, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        boolean exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms();
        if (exact) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi);
        } else {
            // Without the exact-alarm grant the reminder may arrive a few minutes late.
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi);
        }
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
