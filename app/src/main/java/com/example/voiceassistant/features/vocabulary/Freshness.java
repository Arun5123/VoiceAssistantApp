package com.example.voiceassistant.features.vocabulary;

/** When the cached hints are rebuilt: at most every 6 hours, sooner after a failure or a clock change. Pure Java. */
final class Freshness {
    private Freshness() {}

    static final long MAX_AGE_MS = 6 * 60 * 60 * 1000L;
    /** After a failed rebuild, try again in 10 minutes rather than on every listen. */
    static final long RETRY_MS = 10 * 60 * 1000L;

    static boolean stale(long builtAt, long now) {
        return builtAt <= 0 || now < builtAt || now - builtAt >= MAX_AGE_MS;
    }

    /** The "built at" time to record after a failure, so {@link #stale} turns true again after {@link #RETRY_MS}. */
    static long afterFailure(long now) {
        return now - MAX_AGE_MS + RETRY_MS;
    }
}
