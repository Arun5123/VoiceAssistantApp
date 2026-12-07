package com.example.voiceassistant.features.meds;

import android.content.Context;
import android.content.Intent;

import com.example.voiceassistant.features.api.Jarvis;

/**
 * Alarms of the medicine tracker. Each dose has its own daily alarm (request code
 * {@link #DAILY} + id) and at most one pending follow-up ({@link #FOLLOW_UP} + id): the re-ask 15
 * minutes later, then the "not marked as taken" notification. {@link #rescheduleAll} runs on boot
 * and app start.
 */
public final class MedsAlarms {
    private MedsAlarms() {}

    static final int DAILY = 0x4D10000;
    static final int FOLLOW_UP = 0x4D20000;
    static final int NOTIFICATION = 0x4D30000;
    /** The daily running-low check of the tablet counts, and its notification. */
    static final int STOCK = 0x4D40000;
    static final int STOCK_NOTIFICATION = 0x4D38000;
    static final int STOCK_HOUR = 11, STOCK_MINUTE = 15;

    static final String EXTRA_ID = "meds_id";
    static final String EXTRA_DAY = "meds_day";
    static final String EXTRA_STEP = "meds_step";
    static final int STEP_ASK = 0;
    static final int STEP_REASK = 1;
    static final int STEP_NOTIFY = 2;
    static final int STEP_STOCK = 3;

    /** Books every dose's next daily question (boot, app start). */
    public static void rescheduleAll(Context context) {
        MedsBook book = new MedsStore(context).load();
        for (Dose d : book.doses) schedule(context, d);
        if (!new RefillStore(context).load().entries.isEmpty()) scheduleStock(context, System.currentTimeMillis());
    }

    /** The next 11:15 running-low check (only while some tablets are being counted). */
    static void scheduleStock(Context context, long from) {
        Jarvis.scheduleAt(context, MedsReceiver.class, STOCK, MedsTime.nextAt(from, STOCK_HOUR, STOCK_MINUTE),
                new Intent().putExtra(EXTRA_STEP, STEP_STOCK));
    }

    /**
     * The dose's next daily question (same as Jarvis.scheduleDaily, but carrying the dose id). From
     * now, so an app start at 7:59:30 still keeps today's 8:00 question.
     */
    static void schedule(Context context, Dose d) {
        schedule(context, d, System.currentTimeMillis());
    }

    /** The question after {@code from} (the receiver passes a minute past the alarm, i.e. tomorrow's). */
    static void schedule(Context context, Dose d, long from) {
        long at = MedsTime.nextAt(from, d.hour, d.minute);
        Jarvis.scheduleAt(context, MedsReceiver.class, DAILY + d.id, at, extras(d, 0, STEP_ASK));
    }

    static void followUp(Context context, Dose d, int day, int step, long at) {
        Jarvis.scheduleAt(context, MedsReceiver.class, FOLLOW_UP + d.id, at, extras(d, day, step));
    }

    static void cancelFollowUp(Context context, Dose d) {
        Jarvis.cancel(context, MedsReceiver.class, FOLLOW_UP + d.id);
    }

    static void cancel(Context context, Dose d) {
        Jarvis.cancel(context, MedsReceiver.class, DAILY + d.id);
        cancelFollowUp(context, d);
    }

    private static Intent extras(Dose d, int day, int step) {
        return new Intent().putExtra(EXTRA_ID, d.id).putExtra(EXTRA_DAY, day).putExtra(EXTRA_STEP, step);
    }
}
