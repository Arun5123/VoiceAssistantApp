package com.example.voiceassistant.utils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Calendar;
import java.util.TimeZone;

/**
 * The one place the time-based schedulers (market alerts and briefs, dividend check, friend nudges, morning
 * check-in, routines, developer clock) ask "what time is it". RELEASE variant: always the system clock, with no
 * way to change it. The debug variant (src/debug) has the same methods plus a test override; keep the shared
 * methods identical (the debug-only test controls live in src/debug; the shared unit tests reach them only by reflection, through DialogueHarness.Clock, and skip themselves here).
 */
public final class JarvisClock {
    private JarvisClock() {}

    public static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    public static long millis() {
        return System.currentTimeMillis();
    }

    /** Never: release has no override. */
    public static boolean isActive() {
        return false;
    }

    /** A moment on this clock as real epoch millis for AlarmManager: the identity in release. */
    public static long toReal(long clockMillis) {
        return clockMillis;
    }

    public static Calendar calendar() {
        return Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata"));
    }

    public static Calendar calendar(TimeZone tz) {
        return Calendar.getInstance(tz);
    }

    public static LocalDateTime now(ZoneId zone) {
        return LocalDateTime.now(zone);
    }

    public static LocalDate today() {
        return LocalDate.now(IST);
    }

    public static LocalDate today(ZoneId zone) {
        return LocalDate.now(zone);
    }
}
