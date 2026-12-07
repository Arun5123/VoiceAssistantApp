package com.example.voiceassistant.features.family;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.api.JsonStore;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The evening check: at 6 PM, when the user hasn't talked to someone on the check-in list for as
 * long as they asked (call log, plus sent messages for "check in with"), Jarvis says so (when idle)
 * and offers to call or send a warm message. One nudge per person per day; busy at 6 it tries
 * again every hour until 9 PM, then leaves a notification.
 */
public final class FamilyCheck {
    private FamilyCheck() {}

    private static final String TAG = "FamilyCheck";
    static final String STORE = "family";
    private static final String KEY_RULES = "rules";
    static final int HOUR = 18;
    static final int LAST_HOUR = 21;
    private static final int REQUEST = 0xFA71;
    private static final int REQUEST_RETRY = 0xFA72;
    private static final int NOTIFICATION_ID = 0xFA73;
    private static final long RETRY_MS = 60 * 60_000L;
    /** The call log is read this far back (the longest check-in plus margin). */
    static final long HISTORY_MS = 200L * CheckInLogic.DAY;

    static final ExecutorService WORK = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "family");
        t.setDaemon(true);
        return t;
    });

    /** App-start hook (boot starts the app too): books the next 6 PM while there are check-ins. */
    public static void schedule(Context context) {
        Context app = context.getApplicationContext();
        WORK.execute(() -> {
            if (rules(app).isEmpty()) {
                Jarvis.cancel(app, DailyReceiver.class, REQUEST);
            } else {
                Jarvis.scheduleDaily(app, DailyReceiver.class, REQUEST, HOUR, 0);
            }
        });
    }

    // ------------------------------------------------------------------ store

    static synchronized List<CheckInRule> rules(Context context) {
        return CheckInRule.decode(JsonStore.of(context, STORE).string(KEY_RULES, ""));
    }

    static synchronized void save(Context context, List<CheckInRule> rules) {
        JsonStore.of(context, STORE).put(KEY_RULES, CheckInRule.encode(rules));
    }

    /** Adds or replaces; returns true when it replaced an existing check-in for the same person. */
    static synchronized boolean put(Context context, CheckInRule rule) {
        List<CheckInRule> before = rules(context);
        List<CheckInRule> after = CheckInRule.put(before, rule);
        save(context, after);
        return after.size() == before.size();
    }

    static synchronized boolean remove(Context context, String key) {
        List<CheckInRule> rules = rules(context);
        List<CheckInRule> keep = new ArrayList<>();
        for (CheckInRule r : rules) if (!r.key().equals(key)) keep.add(r);
        save(context, keep);
        return keep.size() != rules.size();
    }

    static synchronized void markMessaged(Context context, String key, long at) {
        List<CheckInRule> rules = rules(context);
        for (CheckInRule r : rules) if (r.key().equals(key)) r.lastMessageAt = at;
        save(context, rules);
    }

    private static synchronized void markNagged(Context context, String key, long day) {
        List<CheckInRule> rules = rules(context);
        for (CheckInRule r : rules) if (r.key().equals(key)) r.lastNagDay = day;
        save(context, rules);
    }

    // ------------------------------------------------------------------ the evening check

    /** The 6 PM alarm and its retries. Registered in the manifest. */
    public static class DailyReceiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            Context app = context.getApplicationContext();
            boolean retry = intent != null && intent.getBooleanExtra("retry", false);
            if (!retry) schedule(app);
            PendingResult pending = goAsync();
            WORK.execute(() -> {
                try {
                    check(app);
                } catch (RuntimeException e) {
                    Log.e(TAG, "Check-in failed", e);
                } finally {
                    pending.finish();
                }
            });
        }
    }

    /** Background thread: finds the most overdue person and offers a call or a message. */
    static void check(Context app) {
        long now = System.currentTimeMillis();
        TimeZone tz = TimeZone.getDefault();
        Calendar cal = Calendar.getInstance(tz);
        cal.setTimeInMillis(now);
        int hour = cal.get(Calendar.HOUR_OF_DAY);
        if (hour < HOUR - 1 || hour >= LAST_HOUR + 1) return; // a very late alarm stays quiet
        List<CheckInRule> rules = rules(app);
        if (rules.isEmpty()) return;
        List<CheckInLogic.Call> calls = FamilyPhone.calls(app, now - HISTORY_MS);
        List<CheckInLogic.Sent> sent = FamilyPhone.sent(app, now - HISTORY_MS);
        CheckInRule pick = null;
        int pickDays = 0;
        long pickScore = Long.MIN_VALUE;
        for (CheckInRule r : rules) {
            long last = CheckInLogic.lastContact(r, calls, sent);
            if (!CheckInLogic.due(r, last, now, tz)) continue;
            int days = CheckInLogic.daysSince(last, now, tz);
            long score = (days < 0 ? 365 : days) - r.days; // most overdue first
            if (score > pickScore) {
                pick = r;
                pickDays = days;
                pickScore = score;
            }
        }
        if (pick == null) return;
        CheckInRule rule = pick;
        int days = pickDays;
        long today = CheckInLogic.dayIndex(now, tz);
        boolean retryLeft = hour < LAST_HOUR;
        MainThread.get().post(() -> {
            if (Jarvis.converse(c -> FamilyFlow.offer(c, rule, days))) {
                WORK.execute(() -> markNagged(app, rule.key(), today));
            } else if (retryLeft) {
                Jarvis.scheduleAt(app, DailyReceiver.class, REQUEST_RETRY, System.currentTimeMillis() + RETRY_MS,
                        new Intent().putExtra("retry", true));
            } else {
                WORK.execute(() -> markNagged(app, rule.key(), today));
                boolean tamil = Jarvis.tamil(app);
                Jarvis.notify(app, NOTIFICATION_ID, tamil ? "தொடர்பில் இருங்கள்" : "Keep in touch",
                        CheckInWriter.nudge(rule, days, tamil).replaceAll("[^.]*\\?$", "").trim()
                                + (tamil ? " '" + CheckInWriter.address(rule) + " அழை' என்று சொல்லுங்கள்." : " Say \"call " + CheckInWriter.address(rule) + "\" when you're free."));
            }
        });
    }
}
