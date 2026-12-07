package com.example.voiceassistant.features.health;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * Schedules the water, eye-break, bedtime and 00:05 step-snapshot alarms, and the coach's: wind-down
 * (user's time, exact), the 8:35 late-night check, the 6:50 PM step nudge and the 6:30 AM
 * Do-Not-Disturb off. Daily times are staggered away from the other features' 9:00 / 19:00 / 19:30.
 */
public final class HealthAlarms {
    static final String ACTION_WATER = "com.example.voiceassistant.health.WATER";
    static final String ACTION_EYES = "com.example.voiceassistant.health.EYES";
    static final String ACTION_BEDTIME = "com.example.voiceassistant.health.BEDTIME";
    static final String ACTION_STEPS = "com.example.voiceassistant.health.STEPS";
    static final String ACTION_WIND = "com.example.voiceassistant.health.WIND_DOWN";
    static final String ACTION_SLEEP_CHECK = "com.example.voiceassistant.health.SLEEP_CHECK";
    static final String ACTION_STEP_NUDGE = "com.example.voiceassistant.health.STEP_NUDGE";
    static final String ACTION_DND_OFF = "com.example.voiceassistant.health.DND_OFF";

    private static final int RC_WATER = 0x4EA1;
    private static final int RC_EYES = 0x4EA2;
    private static final int RC_BEDTIME = 0x4EA3;
    private static final int RC_STEPS = 0x4EA4;
    private static final int RC_WIND = 0x4EA5;
    private static final int RC_SLEEP_CHECK = 0x4EA6;
    private static final int RC_STEP_NUDGE = 0x4EA7;
    private static final int RC_DND_OFF = 0x4EA8;

    /** The evening step nudge (and Sunday's weekly summary). */
    static final java.time.LocalTime STEP_NUDGE = java.time.LocalTime.of(18, 50);

    private HealthAlarms() {}

    /** Boot / app-start hook: alarms don't survive a reboot or an app update. */
    public static void rescheduleAll(Context context) {
        Context ctx = context.getApplicationContext();
        LocalDateTime now = LocalDateTime.now();
        if (HealthStore.waterRemindersOn(ctx)) scheduleWater(ctx, now); else cancel(ctx, RC_WATER, ACTION_WATER);
        if (HealthStore.eyesUntil(ctx) > System.currentTimeMillis()) scheduleEyes(ctx, now);
        else cancel(ctx, RC_EYES, ACTION_EYES);
        if (HealthStore.bedtimeOn(ctx)) scheduleBedtime(ctx, now); else cancel(ctx, RC_BEDTIME, ACTION_BEDTIME);
        scheduleSteps(ctx, now);
        if (HealthStore.windDownOn(ctx)) scheduleWindDown(ctx, now); else cancel(ctx, RC_WIND, ACTION_WIND);
        scheduleSleepCheck(ctx, now);
        scheduleStepNudge(ctx, now);
        if (HealthStore.dndByJarvis(ctx)) scheduleDndOff(ctx, now);
    }

    static void scheduleWindDown(Context ctx, LocalDateTime from) {
        int[] t = HealthStore.windDown(ctx);
        set(ctx, RC_WIND, ACTION_WIND, millis(HealthSchedule.nextDaily(from, t[0], t[1])));
    }

    static void cancelWindDown(Context ctx) {
        cancel(ctx, RC_WIND, ACTION_WIND);
    }

    /** The 8:35 late-night check, while the coach is on (it stays quiet without Usage access). */
    static void scheduleSleepCheck(Context ctx, LocalDateTime from) {
        if (!HealthStore.sleepCoachOn(ctx)) {
            cancel(ctx, RC_SLEEP_CHECK, ACTION_SLEEP_CHECK);
            return;
        }
        inexact(ctx, RC_SLEEP_CHECK, ACTION_SLEEP_CHECK,
                millis(HealthSchedule.nextDaily(from, SleepCoach.MORNING_CHECK.getHour(), SleepCoach.MORNING_CHECK.getMinute())));
    }

    /** The 6:50 PM step nudge, while there's a goal, nudges are on and the step counter can be read. */
    static void scheduleStepNudge(Context ctx, LocalDateTime from) {
        if (HealthStore.stepGoal(ctx) <= 0 || !HealthStore.stepNudgesOn(ctx) || !StepSensor.hasSensor(ctx) || !StepSensor.hasPermission(ctx)) {
            cancel(ctx, RC_STEP_NUDGE, ACTION_STEP_NUDGE);
            return;
        }
        inexact(ctx, RC_STEP_NUDGE, ACTION_STEP_NUDGE, millis(HealthSchedule.nextDaily(from, STEP_NUDGE.getHour(), STEP_NUDGE.getMinute())));
    }

    static void scheduleDndOff(Context ctx, LocalDateTime from) {
        inexact(ctx, RC_DND_OFF, ACTION_DND_OFF,
                millis(HealthSchedule.nextDaily(from, SleepCoach.DND_OFF.getHour(), SleepCoach.DND_OFF.getMinute())));
    }

    private static void inexact(Context ctx, int code, String action, long at) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(ctx, code, action));
    }

    /** Service-start hook: take a step reading so today's baseline is fresh, and keep the midnight snapshot booked. */
    public static void onServiceStart(Context context) {
        Context ctx = context.getApplicationContext();
        if (StepSensor.hasSensor(ctx) && StepSensor.hasPermission(ctx)) {
            StepSensor.snapshot(ctx, null);
            StepSensor.watch(ctx);
            scheduleSteps(ctx, LocalDateTime.now());
        }
    }

    static void scheduleWater(Context ctx, LocalDateTime from) {
        LocalDateTime next = HealthSchedule.nextWater(from, HealthStore.waterInterval(ctx));
        set(ctx, RC_WATER, ACTION_WATER, millis(next));
    }

    static void cancelWater(Context ctx) {
        cancel(ctx, RC_WATER, ACTION_WATER);
    }

    /** Books the next eye break; returns false (and clears the setting) when the period is over. */
    static boolean scheduleEyes(Context ctx, LocalDateTime from) {
        long until = HealthStore.eyesUntil(ctx);
        LocalDateTime untilTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(until), ZoneId.systemDefault());
        LocalDateTime next = until <= 0 ? null : HealthSchedule.nextEyeBreak(from, HealthStore.eyesInterval(ctx), untilTime);
        if (next == null) {
            HealthStore.setEyes(ctx, 0, HealthStore.eyesInterval(ctx));
            cancel(ctx, RC_EYES, ACTION_EYES);
            return false;
        }
        set(ctx, RC_EYES, ACTION_EYES, millis(next));
        return true;
    }

    static void cancelEyes(Context ctx) {
        HealthStore.setEyes(ctx, 0, HealthStore.eyesInterval(ctx));
        cancel(ctx, RC_EYES, ACTION_EYES);
    }

    static void scheduleBedtime(Context ctx, LocalDateTime from) {
        int[] t = HealthStore.bedtime(ctx);
        set(ctx, RC_BEDTIME, ACTION_BEDTIME, millis(HealthSchedule.nextDaily(from, t[0], t[1])));
    }

    static void cancelBedtime(Context ctx) {
        cancel(ctx, RC_BEDTIME, ACTION_BEDTIME);
    }

    static void scheduleSteps(Context ctx, LocalDateTime from) {
        if (!StepSensor.hasSensor(ctx) || !StepSensor.hasPermission(ctx)) {
            cancel(ctx, RC_STEPS, ACTION_STEPS);
            return;
        }
        LocalDateTime next = HealthSchedule.nextDaily(from, HealthSchedule.STEP_SNAPSHOT.getHour(),
                HealthSchedule.STEP_SNAPSHOT.getMinute());
        // A few minutes late is fine for the day boundary: no exact alarm needed.
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis(next), pending(ctx, RC_STEPS, ACTION_STEPS));
    }

    /** Whether alarms will be on time (Android 12+ needs the "Alarms & reminders" grant for exact alarms). */
    static boolean canExact(Context ctx) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        return am != null && (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms());
    }

    private static void set(Context ctx, int code, String action, long at) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = pending(ctx, code, action);
        try {
            if (canExact(ctx)) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            }
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        }
    }

    private static void cancel(Context ctx, int code, String action) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.cancel(pending(ctx, code, action));
    }

    private static PendingIntent pending(Context ctx, int code, String action) {
        Intent intent = new Intent(ctx, HealthAlarmReceiver.class).setAction(action);
        return PendingIntent.getBroadcast(ctx, code, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static long millis(LocalDateTime t) {
        return t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }
}
