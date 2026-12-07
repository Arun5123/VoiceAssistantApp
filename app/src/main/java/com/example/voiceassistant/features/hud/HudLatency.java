package com.example.voiceassistant.features.hud;

import java.util.function.LongSupplier;

/**
 * Real latency of the last spoken turn: from the end of the owner's speech to Jarvis's first reply.
 * Typed commands have no end of speech, so they are not measured. No fake numbers: before the first measured turn it shows "--".
 */
public final class HudLatency {
    static final long MAX_MS = 120_000L;

    private final LongSupplier clock;
    private long pendingSince = -1L;
    private volatile long lastMs = -1L;

    public HudLatency(LongSupplier clock) {
        this.clock = clock;
    }

    /** The shared instance the service and speech processor report to. */
    public static final HudLatency GLOBAL = new HudLatency(System::currentTimeMillis);

    public synchronized void endOfSpeech() {
        pendingSince = clock.getAsLong();
    }

    /** The first reply after the end of speech; later replies of the same turn are ignored. */
    public synchronized void firstReply() {
        if (pendingSince < 0) return;
        long ms = clock.getAsLong() - pendingSince;
        pendingSince = -1L;
        if (ms >= 0 && ms <= MAX_MS) lastMs = ms;
    }

    /** A new typed command: nothing pending any more. */
    public synchronized void cancel() {
        pendingSince = -1L;
    }

    /** Milliseconds, or -1 before the first measured turn. */
    public long lastMs() {
        return lastMs;
    }

    public static String format(long ms) {
        if (ms < 0) return "--";
        if (ms >= 10_000L) return (ms / 1000L) + "s";
        return ms + "ms";
    }
}
