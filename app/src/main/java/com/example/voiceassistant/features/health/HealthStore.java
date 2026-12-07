package com.example.voiceassistant.features.health;

import android.content.Context;
import android.content.SharedPreferences;

import java.time.LocalDate;

/** Health settings and daily counters (SharedPreferences "feature_health"). */
final class HealthStore {
    private static final String PREFS = "feature_health";

    private HealthStore() {}

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ---- water ----

    static int waterToday(Context ctx) {
        SharedPreferences p = prefs(ctx);
        return p.getLong("water_day", -1) == LocalDate.now().toEpochDay() ? p.getInt("water_glasses", 0) : 0;
    }

    static int addWater(Context ctx, int glasses) {
        int total = Math.max(0, waterToday(ctx) + glasses);
        prefs(ctx).edit().putLong("water_day", LocalDate.now().toEpochDay()).putInt("water_glasses", total).apply();
        // The home-screen widget shows today's water.
        com.example.voiceassistant.features.widget.WidgetUpdater.refresh(ctx);
        return total;
    }

    static boolean waterRemindersOn(Context ctx) {
        return prefs(ctx).getBoolean("water_on", false);
    }

    static int waterInterval(Context ctx) {
        return prefs(ctx).getInt("water_interval", HealthCommands.WATER_DEFAULT_MINUTES);
    }

    static void setWaterReminders(Context ctx, boolean on, int intervalMinutes) {
        SharedPreferences.Editor e = prefs(ctx).edit().putBoolean("water_on", on);
        if (on) e.putInt("water_interval", intervalMinutes);
        e.apply();
    }

    // ---- eye breaks ----

    /** Wall-clock millis until which eye breaks run; 0 = off. */
    static long eyesUntil(Context ctx) {
        return prefs(ctx).getLong("eyes_until", 0);
    }

    static int eyesInterval(Context ctx) {
        return prefs(ctx).getInt("eyes_interval", HealthCommands.EYES_DEFAULT_MINUTES);
    }

    static void setEyes(Context ctx, long untilMillis, int intervalMinutes) {
        prefs(ctx).edit().putLong("eyes_until", untilMillis).putInt("eyes_interval", intervalMinutes).apply();
    }

    // ---- bedtime ----

    static boolean bedtimeOn(Context ctx) {
        return prefs(ctx).getBoolean("bed_on", false);
    }

    static int[] bedtime(Context ctx) {
        SharedPreferences p = prefs(ctx);
        return new int[]{p.getInt("bed_h", 23), p.getInt("bed_m", 0)};
    }

    static void setBedtime(Context ctx, boolean on, int hour, int minute) {
        SharedPreferences.Editor e = prefs(ctx).edit().putBoolean("bed_on", on);
        if (on) e.putInt("bed_h", hour).putInt("bed_m", minute);
        e.apply();
    }

    /** Whether the user ever gave a bedtime (reminder or "my bedtime is 11"). */
    static boolean hasBedtime(Context ctx) {
        return prefs(ctx).contains("bed_h");
    }

    /** The bedtime the sleep coach measures against: the user's, else 11:30 PM. */
    static int[] coachBedtime(Context ctx) {
        return hasBedtime(ctx) ? bedtime(ctx) : new int[]{SleepMath.DEFAULT_BED_HOUR, SleepMath.DEFAULT_BED_MINUTE};
    }

    /** "My bedtime is 11": the time only; the bedtime reminder stays on or off as it was. */
    static void setBedtimeTime(Context ctx, int hour, int minute) {
        prefs(ctx).edit().putInt("bed_h", hour).putInt("bed_m", minute).apply();
    }

    // ---- wind-down and the sleep coach ----

    static boolean windDownOn(Context ctx) {
        return prefs(ctx).getBoolean("wind_on", false);
    }

    static int[] windDown(Context ctx) {
        SharedPreferences p = prefs(ctx);
        int[] bed = coachBedtime(ctx);
        int[] dflt = SleepMath.windDownFor(bed[0], bed[1]);
        return new int[]{p.getInt("wind_h", dflt[0]), p.getInt("wind_m", dflt[1])};
    }

    static void setWindDown(Context ctx, boolean on, int hour, int minute) {
        SharedPreferences.Editor e = prefs(ctx).edit().putBoolean("wind_on", on);
        if (on) e.putInt("wind_h", hour).putInt("wind_m", minute);
        e.apply();
    }

    /** The morning late-night check (on unless the user turned it off). */
    static boolean sleepCoachOn(Context ctx) {
        return prefs(ctx).getBoolean("coach_on", true);
    }

    static void setSleepCoach(Context ctx, boolean on) {
        prefs(ctx).edit().putBoolean("coach_on", on).apply();
    }

    /** Epoch day the late-night line was last said (morning check or the morning brief), so it's said once. */
    static long sleepReportedDay(Context ctx) {
        return prefs(ctx).getLong("coach_said", -1);
    }

    static void setSleepReportedDay(Context ctx, long day) {
        prefs(ctx).edit().putLong("coach_said", day).apply();
    }

    /** True while Do Not Disturb is on because the wind-down reminder turned it on (turned off in the morning). */
    static boolean dndByJarvis(Context ctx) {
        return prefs(ctx).getBoolean("wind_dnd", false);
    }

    static void setDndByJarvis(Context ctx, boolean on) {
        prefs(ctx).edit().putBoolean("wind_dnd", on).apply();
    }

    // ---- step goal ----

    /** Daily step goal, 0 when none. */
    static int stepGoal(Context ctx) {
        return prefs(ctx).getInt("step_goal", 0);
    }

    static void setStepGoal(Context ctx, int goal) {
        prefs(ctx).edit().putInt("step_goal", goal).apply();
    }

    /** The evening walk nudge (on with a goal unless turned off). */
    static boolean stepNudgesOn(Context ctx) {
        return prefs(ctx).getBoolean("step_nudge", true);
    }

    static void setStepNudges(Context ctx, boolean on) {
        prefs(ctx).edit().putBoolean("step_nudge", on).apply();
    }

    private static final int HISTORY_DAYS = 21;

    /** Steps per day {epoch day -> steps} for the last three weeks. */
    static synchronized java.util.Map<Long, Long> stepHistory(Context ctx) {
        java.util.Map<Long, Long> out = new java.util.HashMap<>();
        try {
            org.json.JSONObject o = new org.json.JSONObject(prefs(ctx).getString("st_hist", "{}"));
            for (java.util.Iterator<String> it = o.keys(); it.hasNext(); ) {
                String k = it.next();
                out.put(Long.parseLong(k), o.optLong(k));
            }
        } catch (org.json.JSONException | NumberFormatException e) {
            // start afresh
        }
        return out;
    }

    /** Remembers a day's count (today's running count or a finished day). */
    static synchronized void recordStepDay(Context ctx, long day, long steps) {
        if (day < 0 || steps < 0) return;
        java.util.Map<Long, Long> h = stepHistory(ctx);
        Long old = h.get(day);
        if (old != null && old > steps && day < LocalDate.now().toEpochDay()) return; // keep the fuller count of a past day
        h.put(day, steps);
        org.json.JSONObject o = new org.json.JSONObject();
        try {
            for (java.util.Map.Entry<Long, Long> e : h.entrySet()) {
                if (e.getKey() > day - HISTORY_DAYS) o.put(String.valueOf(e.getKey()), (long) e.getValue());
            }
        } catch (org.json.JSONException e) {
            return;
        }
        prefs(ctx).edit().putString("st_hist", o.toString()).apply();
    }

    // ---- BMI ----

    /** Last height used for BMI, so "my BMI, I'm 72 kg" works next time; NaN when unknown. */
    static double heightCm(Context ctx) {
        float h = prefs(ctx).getFloat("height_cm", Float.NaN);
        return Double.isNaN(h) ? Double.NaN : h;
    }

    static void setHeightCm(Context ctx, double cm) {
        prefs(ctx).edit().putFloat("height_cm", (float) cm).apply();
    }

    // ---- steps ----

    static synchronized StepLedger ledger(Context ctx) {
        SharedPreferences p = prefs(ctx);
        StepLedger l = new StepLedger();
        l.day = p.getLong("st_day", -1);
        l.base = p.getLong("st_base", 0);
        l.carried = p.getLong("st_carried", 0);
        l.last = p.getLong("st_last", -1);
        l.startMinute = p.getInt("st_start", 0);
        l.prevDay = p.getLong("st_prev_day", -1);
        l.prevTotal = p.getLong("st_prev_total", -1);
        return l;
    }

    static synchronized void saveLedger(Context ctx, StepLedger l) {
        prefs(ctx).edit()
                .putLong("st_day", l.day).putLong("st_base", l.base).putLong("st_carried", l.carried)
                .putLong("st_last", l.last).putInt("st_start", l.startMinute)
                .putLong("st_prev_day", l.prevDay).putLong("st_prev_total", l.prevTotal)
                .apply();
    }
}
