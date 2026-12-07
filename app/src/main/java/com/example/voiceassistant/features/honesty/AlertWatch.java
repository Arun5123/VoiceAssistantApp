package com.example.voiceassistant.features.honesty;

import com.example.voiceassistant.features.trader.Tick;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Price alerts never fire on stale data (batch 12, decision 15): {@link #usable} keeps only prices traded today and within
 * {@link Freshness#STALE_MS}; and when the last {@link #N} polls in a row got no usable price, {@link #pollFailed} says so
 * exactly once so the user can send ONE "price alerts are not working right now" notice (not one per poll).
 */
public final class AlertWatch {
    private AlertWatch() {}

    /** Failed polls in a row before the notice (polls are 10 minutes apart: about half an hour). */
    public static final int N = 3;

    private static int failed;
    private static boolean told;

    /** Only today's prices that are fresh count. */
    public static Map<String, Tick> usable(Map<String, Tick> ticks, LocalDate today, long nowMs) {
        Map<String, Tick> out = new LinkedHashMap<>();
        for (Map.Entry<String, Tick> e : ticks.entrySet()) {
            Tick t = e.getValue();
            if (t.time > 0 && today.equals(t.day()) && t.fresh(nowMs / 1000, Freshness.STALE_MS / 1000)) out.put(e.getKey(), t);
        }
        return out;
    }

    /** A poll that found no usable price. True exactly once per outage: the poll that makes {@link #N} in a row. */
    public static synchronized boolean pollFailed() {
        failed++;
        if (failed >= N && !told) {
            told = true;
            return true;
        }
        return false;
    }

    /** A poll that got usable prices: the outage, if any, is over. */
    public static synchronized void pollOk() {
        failed = 0;
        told = false;
    }

    public static synchronized int failedInARow() {
        return failed;
    }

    public static synchronized void resetForTests() {
        failed = 0;
        told = false;
    }

    public static String notice(boolean tamil) {
        return tamil ? "விலை எச்சரிக்கைகள் இப்போது வேலை செய்யவில்லை: புதிய விலை கிடைக்கவில்லை. உங்கள் ப்ரோக்கர் ஆப்பைப் பாருங்கள்."
                : "Price alerts are not working right now: I can't get fresh prices. Please watch your broker app.";
    }
}
