package com.example.voiceassistant.features.routines;

import android.Manifest;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;

import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.example.voiceassistant.receivers.ReminderReceiver;
import com.example.voiceassistant.utils.ReminderScheduler;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

/**
 * Registers recurring reminders and hourly announcements with AlarmManager (alarms are one-shot:
 * the receiver books the next ring when one fires), and cancels both kinds of reminder.
 * <p>
 * These are the user's own reminders, so they always run on the real clock ({@link System#currentTimeMillis()}),
 * never on the debug QA fake clock: a ring time worked out from a fake "now" would be saved in the routine and every
 * real ring until the fake day would be skipped (batch 12 review).
 */
public final class RoutineScheduler {
    private static final String TAG = "RoutineScheduler";
    static final String ACTION_FIRE = "com.example.voiceassistant.features.routines.FIRE";
    static final String ACTION_SNOOZE = "com.example.voiceassistant.features.routines.SNOOZE";
    static final String ACTION_SNOOZED = "com.example.voiceassistant.features.routines.SNOOZED";
    static final String ACTION_HOURLY = "com.example.voiceassistant.features.routines.HOURLY";
    static final String EXTRA_ID = "routine_id";
    static final String EXTRA_TEXT = "routine_text";
    static final String EXTRA_TEXT_TA = "routine_text_ta";
    private static final int HOURLY_REQUEST = 69_999_001;
    static final long SNOOZE_MS = 10 * 60_000L;

    private RoutineScheduler() {}

    /** Boot / app-start hook: re-registers every recurring reminder and the hourly chime. */
    public static void rescheduleAll(Context context) {
        long now = System.currentTimeMillis();
        TimeZone tz = TimeZone.getDefault();
        for (RoutineStore.Entry e : RoutineStore.all(context)) {
            long next = nextOnRestart(e.recurrence, e.next, now, tz);
            if (next <= 0) continue;
            RoutineStore.Entry updated = e.withNext(next);
            RoutineStore.save(context, updated);
            setAlarm(context, pending(context, ACTION_FIRE, e.id), next);
        }
        scheduleHourly(context);
    }

    /**
     * The ring to book on boot or app start for a routine whose saved next ring is {@code stored}. A saved time that
     * lies beyond the routine's real next ring (left behind by an older debug build's fake clock) is pulled back, so no
     * real ring is skipped.
     */
    static long nextOnRestart(Recurrence r, long stored, long now, TimeZone tz) {
        if (stored <= now) return r.nextAfter(stored, now, tz);
        long fresh = r.first(now, tz);
        return fresh > now && fresh < stored ? fresh : stored;
    }

    /** Saves and schedules a new recurring reminder; returns its first ring time. */
    public static long add(Context context, String text, String textTamil, Recurrence r) {
        long first = r.first(System.currentTimeMillis(), TimeZone.getDefault());
        RoutineStore.Entry e = RoutineStore.add(context, text, textTamil, r, first);
        setAlarm(context, pending(context, ACTION_FIRE, e.id), first);
        return first;
    }

    /** Called after a ring: books the following one. */
    static void scheduleNext(Context context, int id) {
        RoutineStore.Entry e = RoutineStore.get(context, id);
        if (e == null) return;
        long now = System.currentTimeMillis();
        long next = e.recurrence.nextAfter(Math.min(e.next, now), now + 1000, TimeZone.getDefault());
        if (next <= 0) return;
        RoutineStore.save(context, e.withNext(next));
        setAlarm(context, pending(context, ACTION_FIRE, id), next);
    }

    static void snooze(Context context, int id, String text, String textTamil) {
        Intent i = new Intent(context, RoutineReceiver.class).setAction(ACTION_SNOOZED)
                .putExtra(EXTRA_ID, id).putExtra(EXTRA_TEXT, text).putExtra(EXTRA_TEXT_TA, textTamil);
        PendingIntent pi = PendingIntent.getBroadcast(context, id, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        setAlarm(context, pi, System.currentTimeMillis() + SNOOZE_MS); // a delay: always real time
    }

    public static void cancelRoutine(Context context, int id) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        for (String action : new String[]{ACTION_FIRE, ACTION_SNOOZED}) {
            PendingIntent pi = existing(context, action, id);
            if (pi != null) {
                if (am != null) am.cancel(pi);
                pi.cancel();
            }
        }
        RoutineStore.remove(context, id);
        NotificationManagerCompat.from(context).cancel(id);
    }

    /** Cancels a built-in one-time reminder (prefs "Reminders"). */
    public static void cancelOneTime(Context context, int id) {
        PendingIntent pi = PendingIntent.getBroadcast(context, id, new Intent(context, ReminderReceiver.class),
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
        if (pi != null) {
            AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            if (am != null) am.cancel(pi);
            pi.cancel();
        }
        ReminderScheduler.remove(context, id);
    }

    /** Built-in one-time reminders: id -> {text, at}. */
    public static List<long[]> oneTimeIds(Context context, List<String> textsOut) {
        List<long[]> out = new ArrayList<>();
        for (Map.Entry<String, ?> kv : context.getSharedPreferences("Reminders", Context.MODE_PRIVATE)
                .getAll().entrySet()) {
            try {
                JSONObject o = new JSONObject(String.valueOf(kv.getValue()));
                out.add(new long[]{Integer.parseInt(kv.getKey()), o.getLong("at")});
                textsOut.add(o.optString("text"));
            } catch (Exception e) {
                Log.w(TAG, "Skipping unreadable reminder " + kv.getKey());
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ hourly announcements

    public static void setHourly(Context context, boolean on) {
        RoutineStore.setHourlyOn(context, on);
        scheduleHourly(context);
    }

    static void scheduleHourly(Context context) {
        PendingIntent pi = pending(context, ACTION_HOURLY, HOURLY_REQUEST);
        if (!RoutineStore.isHourlyOn(context)) {
            AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            if (am != null) am.cancel(pi);
            pi.cancel();
            return;
        }
        long next = ReminderCommands.nextAnnouncement(System.currentTimeMillis(), TimeZone.getDefault());
        if (next > 0) setAlarm(context, pi, next);
    }

    // ------------------------------------------------------------------ alarms

    public static boolean canScheduleExact(Context context) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        return am != null && (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms());
    }

    /** The "Alarms & reminders" special-access screen for this app. */
    public static Intent exactAlarmSettings(Context context) {
        Intent i = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                ? new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + context.getPackageName()))
                : new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.getPackageName()));
        return i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    /** Whether reminder notifications can be shown (runtime permission on Android 13+). */
    public static boolean canNotify(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled();
    }

    /** This app's notification settings screen (API 26+, our minSdk). */
    public static Intent notificationSettings(Context context) {
        return new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.getPackageName())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    private static void setAlarm(Context context, PendingIntent pi, long at) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        try {
            if (canScheduleExact(context)) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            } else {
                // Without the exact-alarm grant the reminder may arrive a few minutes late.
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            }
        } catch (SecurityException e) {
            Log.w(TAG, "Exact alarm refused, using inexact", e);
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        }
    }

    private static Intent intent(Context context, String action, int id) {
        return new Intent(context, RoutineReceiver.class).setAction(action).putExtra(EXTRA_ID, id);
    }

    static PendingIntent pending(Context context, String action, int id) {
        return PendingIntent.getBroadcast(context, id, intent(context, action, id),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent existing(Context context, String action, int id) {
        return PendingIntent.getBroadcast(context, id, intent(context, action, id),
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
    }
}
