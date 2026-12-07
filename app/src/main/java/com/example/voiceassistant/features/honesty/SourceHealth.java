package com.example.voiceassistant.features.honesty;

import com.example.voiceassistant.utils.JarvisClock;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What is known about one data source: when it last answered, how many requests in a row failed, and when it may be asked
 * again (back-off). Memory only. Times are {@link JarvisClock} millis so a test can run a day in a second.
 *
 * <p>One failed adapter call is not punished (the phone may have blinked); from the second in a row the source rests
 * 30 s, then 60 s, 2 min, 4 min, ... at most 10 minutes.
 */
public final class SourceHealth {
    public static final long BACKOFF_FIRST_MS = 30_000L, BACKOFF_MAX_MS = 10 * 60_000L;

    private static final Map<String, SourceHealth> ALL = new ConcurrentHashMap<>();

    public final String source;
    private long lastGoodAt, lastFailAt, nextTryAt;
    private int failures;
    private String lastError = "";

    private SourceHealth(String source) {
        this.source = source;
    }

    public static SourceHealth of(String source) {
        return ALL.computeIfAbsent(source, SourceHealth::new);
    }

    /** Forgets everything (tests; "reset" after the user changed network). */
    public static void resetAll() {
        ALL.clear();
    }

    public static long now() {
        return JarvisClock.millis();
    }

    /** False while the source is resting after repeated failures: the caller serves its last good copy instead of asking. */
    public synchronized boolean mayTry(long now) {
        return failures < 2 || now >= nextTryAt;
    }

    public synchronized void ok(long now) {
        lastGoodAt = now;
        failures = 0;
        nextTryAt = 0;
        lastError = "";
    }

    public synchronized void fail(long now, String why) {
        failures++;
        lastFailAt = now;
        lastError = why == null ? "" : why;
        if (failures >= 2) {
            long delay = BACKOFF_FIRST_MS;
            for (int i = 2; i < failures && delay < BACKOFF_MAX_MS; i++) delay *= 2;
            nextTryAt = now + Math.min(delay, BACKOFF_MAX_MS);
        }
    }

    public synchronized long lastGoodAt() {
        return lastGoodAt;
    }

    public synchronized long lastFailAt() {
        return lastFailAt;
    }

    public synchronized long nextTryAt() {
        return nextTryAt;
    }

    public synchronized int failures() {
        return failures;
    }

    public synchronized String lastError() {
        return lastError;
    }

    /** True when the latest news from this source is a failure. */
    public synchronized boolean failing() {
        return failures > 0;
    }
}
