package com.example.voiceassistant.utils;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Calendar;
import java.util.TimeZone;

/**
 * DEBUG variant of the scheduler clock (the release variant in src/release has the same public methods and no
 * override). {@link #setTestTime} makes "now" run from a chosen moment; it expires by itself after
 * {@link #MAX_MS} of real time. Only moments in the real future are accepted, because AlarmManager still runs on
 * the real clock: a fake "past" would book alarms that fire at once, over and over.
 */
public final class JarvisClock {
    private JarvisClock() {}

    public static final String TAG = "JarvisDebug";
    public static final long MAX_MS = 30L * 60_000L;
    /** The furthest a fake "now" may lie ahead of the real one. */
    public static final long MAX_AHEAD_MS = 14L * 24 * 3_600_000L;
    public static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private static volatile long offset;
    private static volatile long expiresAt;
    private static volatile Runnable onExpire;

    /** Real-clock "now" with the override applied (and dropped once it has expired). */
    public static long millis() {
        long real = System.currentTimeMillis();
        long off = offset;
        if (off != 0 && expired(real)) return real;
        return real + off;
    }

    /**
     * Ends an expired override exactly once and runs the expiry callback (DebugQa: restore the dated markers and book
     * every alarm again from real time). True when the override is (now) gone.
     */
    private static boolean expired(long real) {
        if (real <= expiresAt) return false;
        Runnable r;
        synchronized (JarvisClock.class) {
            if (offset == 0) return true;
            offset = 0;
            r = onExpire;
        }
        if (r != null) r.run();
        return true;
    }

    /**
     * Sets the fake "now" for {@link #MAX_MS}; false (and nothing changed) when {@code target} is not in the real
     * future or lies more than {@link #MAX_AHEAD_MS} ahead.
     */
    public static boolean setTestTime(long target) {
        long real = System.currentTimeMillis();
        if (target < real || target - real > MAX_AHEAD_MS) return false;
        synchronized (JarvisClock.class) {
            expiresAt = real + MAX_MS;
            offset = Math.max(1, target - real);
        }
        return true;
    }

    /** Real epoch millis at which the override ends (meaningful while {@link #isActive()}). */
    public static long expiresAt() {
        return expiresAt;
    }

    /** Called once when an override runs out by itself (not on {@link #clear()}); null removes it. */
    public static void setOnExpire(Runnable r) {
        onExpire = r;
    }

    /**
     * A moment worked out on this clock, as the real epoch millis at which this clock will show it: what AlarmManager
     * (which runs on the real clock) must be given. The identity when no override is active (and in release).
     */
    public static long toReal(long clockMillis) {
        long off = offset;
        if (off != 0 && expired(System.currentTimeMillis())) return clockMillis;
        return clockMillis - off;
    }

    /**
     * JVM tests only: any moment, past included, until {@link #clear()}. Never used on the phone (there the
     * future-only rule in {@link #setTestTime} protects AlarmManager).
     */
    public static void setForTests(long target) {
        // No expiry. Computing it as real + (Long.MAX_VALUE - real) overflows when a millisecond ticks between the two
        // reads, which made the override look expired and silently handed the test the real wall clock.
        synchronized (JarvisClock.class) {
            long real = System.currentTimeMillis();
            expiresAt = Long.MAX_VALUE;
            offset = target == real ? 1 : target - real;
        }
    }

    /** JVM tests only: like {@link #setForTests(long)}, expiring after {@code ttlMs} of real time. */
    public static void setForTests(long target, long ttlMs) {
        synchronized (JarvisClock.class) {
            long real = System.currentTimeMillis();
            expiresAt = ttlMs >= Long.MAX_VALUE - real ? Long.MAX_VALUE : real + ttlMs;
            offset = target == real ? 1 : target - real;
        }
    }

    /** Ends the override now (no expiry callback: the caller does its own clean-up). */
    public static void clear() {
        synchronized (JarvisClock.class) {
            offset = 0;
        }
    }

    public static boolean isActive() {
        return offset != 0 && !expired(System.currentTimeMillis());
    }

    /** For logs and status reports. */
    public static String describe() {
        return isActive() ? "TEST TIME " + Instant.ofEpochMilli(millis()).atZone(ZoneId.systemDefault()).toLocalDateTime()
                + " (expires in " + Math.max(0, (expiresAt - System.currentTimeMillis()) / 1000) + " s)" : "real time";
    }

    public static Calendar calendar() {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata"));
        c.setTimeInMillis(millis());
        return c;
    }

    public static Calendar calendar(TimeZone tz) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(millis());
        return c;
    }

    public static LocalDateTime now(ZoneId zone) {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(millis()), zone);
    }

    public static LocalDate today() {
        return now(IST).toLocalDate();
    }

    public static LocalDate today(ZoneId zone) {
        return now(zone).toLocalDate();
    }
}
