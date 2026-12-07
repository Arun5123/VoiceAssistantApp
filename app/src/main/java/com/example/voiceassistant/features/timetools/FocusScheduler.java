package com.example.voiceassistant.features.timetools;

import android.Manifest;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.example.voiceassistant.ApplicationClass;
import com.example.voiceassistant.R;
import com.example.voiceassistant.activities.MainActivity;
import com.example.voiceassistant.services.VoiceAssistantService;
import com.example.voiceassistant.utils.ConfigManager;

/**
 * Runs focus sessions with AlarmManager: one alarm per phase change (focus -> break -> focus ...).
 * The plan is saved, so {@link #rescheduleAll} (boot hook) can put the next alarm back after a reboot.
 */
public final class FocusScheduler {
    private FocusScheduler() {}

    private static final String PREFS = "TimeToolsFocus";
    static final String ACTION_PHASE = "com.example.voiceassistant.features.timetools.FOCUS_PHASE";
    static final String ACTION_STOP = "com.example.voiceassistant.features.timetools.FOCUS_STOP";
    private static final int ALARM_REQUEST = 47_010;
    private static final int STOP_REQUEST = 47_012;
    static final int NOTIFICATION_ID = 47_011;

    /** The saved session, or null when none is running (finished sessions are cleared). */
    public static FocusPlan load(Context ctx) {
        SharedPreferences p = prefs(ctx);
        long start = p.getLong("start", 0);
        if (start == 0) return null;
        FocusPlan plan = new FocusPlan(start, p.getInt("focus", FocusPlan.DEFAULT_FOCUS_MIN),
                p.getInt("break", FocusPlan.DEFAULT_BREAK_MIN), p.getInt("rounds", FocusPlan.DEFAULT_ROUNDS));
        if (System.currentTimeMillis() >= plan.endMillis()) {
            clear(ctx);
            return null;
        }
        return plan;
    }

    /** Saves and starts a session. Returns false when only an inexact alarm could be set. */
    public static boolean start(Context ctx, FocusPlan plan) {
        prefs(ctx).edit()
                .putLong("start", plan.startMillis)
                .putInt("focus", plan.focusMin)
                .putInt("break", plan.breakMin)
                .putInt("rounds", plan.rounds)
                .apply();
        boolean exact = scheduleNext(ctx, plan, plan.startMillis);
        notifyPhase(ctx, plan, plan.startMillis, null);
        return exact;
    }

    public static void stop(Context ctx) {
        clear(ctx);
        NotificationManagerCompat.from(ctx).cancel(NOTIFICATION_ID);
    }

    /** Boot / app-start hook: re-registers the next phase alarm of a running session. */
    public static void rescheduleAll(Context ctx) {
        FocusPlan plan = load(ctx);
        if (plan != null) scheduleNext(ctx, plan, System.currentTimeMillis());
    }

    /** Called by {@link FocusReceiver} when a phase ends: announce, notify, set the next alarm. */
    static void onBoundary(Context ctx) {
        SharedPreferences p = prefs(ctx);
        long start = p.getLong("start", 0);
        if (start == 0) return;
        FocusPlan plan = new FocusPlan(start, p.getInt("focus", FocusPlan.DEFAULT_FOCUS_MIN),
                p.getInt("break", FocusPlan.DEFAULT_BREAK_MIN), p.getInt("rounds", FocusPlan.DEFAULT_ROUNDS));
        // A little slack so an alarm that fires a moment early still counts as the new phase.
        long now = System.currentTimeMillis() + 2000;
        Phrase said = plan.announcement(now);
        String text = ConfigManager.isTamilReplies(ctx) ? said.tamil : said.english;
        VoiceAssistantService.announce(text);
        if (plan.phaseAt(now).kind == FocusPlan.PhaseKind.DONE) {
            clear(ctx);
            notifyPhase(ctx, plan, now, text);
            return;
        }
        notifyPhase(ctx, plan, now, text);
        scheduleNext(ctx, plan, now);
    }

    private static boolean scheduleNext(Context ctx, FocusPlan plan, long now) {
        long at = plan.nextBoundary(now);
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null || at < 0) return true;
        PendingIntent pi = PendingIntent.getBroadcast(ctx, ALARM_REQUEST,
                new Intent(ctx, FocusReceiver.class).setAction(ACTION_PHASE),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        boolean exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms();
        if (exact) {
            try {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
                return true;
            } catch (SecurityException e) {
                // The exact-alarm grant was revoked between the check and the call.
            }
        }
        // Without the "Alarms & reminders" grant the change may be announced a few minutes late.
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        return false;
    }

    private static void cancelAlarm(Context ctx) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = PendingIntent.getBroadcast(ctx, ALARM_REQUEST,
                new Intent(ctx, FocusReceiver.class).setAction(ACTION_PHASE),
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
        if (pi != null) {
            am.cancel(pi);
            pi.cancel();
        }
    }

    private static void clear(Context ctx) {
        prefs(ctx).edit().clear().apply();
        cancelAlarm(ctx);
    }

    /** One notification that is updated at each phase, with a Stop button while running. */
    private static void notifyPhase(Context ctx, FocusPlan plan, long now, String spoken) {
        if (!canNotify(ctx)) return;
        FocusPlan.Phase phase = plan.phaseAt(now);
        String title;
        String text;
        if (phase.kind == FocusPlan.PhaseKind.DONE) {
            title = "Focus session complete";
            text = spoken != null ? spoken : "All " + plan.rounds + " rounds done.";
        } else if (phase.kind == FocusPlan.PhaseKind.BREAK) {
            title = "Break after round " + phase.round + " of " + plan.rounds;
            text = "Break until " + SpokenDates.clockEn(java.time.Instant.ofEpochMilli(phase.endsAt)
                    .atZone(java.time.ZoneId.systemDefault()).toLocalTime()) + ".";
        } else {
            title = "Focus: round " + phase.round + " of " + plan.rounds;
            text = "Focus until " + SpokenDates.clockEn(java.time.Instant.ofEpochMilli(phase.endsAt)
                    .atZone(java.time.ZoneId.systemDefault()).toLocalTime()) + ".";
        }
        PendingIntent open = PendingIntent.getActivity(ctx, NOTIFICATION_ID,
                new Intent(ctx, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder b = new NotificationCompat.Builder(ctx,
                phase.kind == FocusPlan.PhaseKind.FOCUS && spoken == null
                        ? ApplicationClass.CHANNEL_ALERTS : ApplicationClass.CHANNEL_REMINDERS)
                .setSmallIcon(R.drawable.ic_mic)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setOnlyAlertOnce(false)
                .setAutoCancel(phase.kind == FocusPlan.PhaseKind.DONE);
        if (phase.kind != FocusPlan.PhaseKind.DONE) {
            PendingIntent stop = PendingIntent.getBroadcast(ctx, STOP_REQUEST,
                    new Intent(ctx, FocusReceiver.class).setAction(ACTION_STOP),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            b.setOngoing(true)
                    .setWhen(phase.endsAt)
                    .setUsesChronometer(true)
                    .setChronometerCountDown(true)
                    .addAction(0, "Stop session", stop);
        }
        try {
            NotificationManagerCompat.from(ctx).notify(NOTIFICATION_ID, b.build());
        } catch (SecurityException ignored) {
            // Permission revoked between the check and the call.
        }
    }

    /** POST_NOTIFICATIONS is a runtime permission only from Android 13; before that check the app switch. */
    static boolean canNotify(Context ctx) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        return NotificationManagerCompat.from(ctx).areNotificationsEnabled();
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
