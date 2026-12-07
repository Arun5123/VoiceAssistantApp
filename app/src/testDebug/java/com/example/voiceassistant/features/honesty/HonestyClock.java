package com.example.voiceassistant.features.honesty;

import com.example.voiceassistant.utils.JarvisClock;

import java.time.LocalDateTime;
import java.time.ZoneId;

/** Test helper: a fake JarvisClock in India time. Always call {@link #reset()} in @After. */
final class HonestyClock {
    private HonestyClock() {}

    static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    /** 2026-11-17 is a Tuesday and an NSE trading day. */
    static long at(int day, int hour, int minute) {
        return LocalDateTime.of(2026, 11, day, hour, minute).atZone(IST).toInstant().toEpochMilli();
    }

    static long set(int day, int hour, int minute) {
        long t = at(day, hour, minute);
        JarvisClock.setForTests(t);
        return t;
    }

    static void reset() {
        JarvisClock.clear();
        SourceHealth.resetAll();
        Feed.clearForTests();
        Feed.setFetcherForTests(null);
        AlertWatch.resetForTests();
        Freshness.useCalendar(null);
    }
}
