package com.example.voiceassistant.features.payguard;

/**
 * The automatic "screen reading back on" decision, as a pure function. After step-aside turns Jarvis's accessibility service off,
 * a watcher looks at the foreground app every few seconds and asks this class what to do. Jarvis never turns screen reading on
 * while a payment app is in front, and gives up after {@link #MAX_WATCH_MS}. The watcher backs off ({@link #nextDelayMs}): every
 * 3 s in the first minute, every 10 s up to five minutes, then every 30 s; once it sees no payment app in front it looks again
 * after 3 s, so screen reading comes back within about one interval plus 5 s of leaving the payment app.
 */
public final class ReenableDecision {
    private ReenableDecision() {}

    /** How often the watcher looks at the foreground app in the first minute, and while confirming a calm reading. */
    public static final long TICK_MS = 3_000L;
    /** The interval from one minute after the step-aside. */
    public static final long TICK_MID_MS = 10_000L;
    /** The interval from five minutes after the step-aside. */
    public static final long TICK_SLOW_MS = 30_000L;
    static final long FAST_FOR_MS = 60_000L;
    static final long MID_FOR_MS = 5 * 60_000L;
    /** A calm reading is confirmed by a second calm reading at least this much later (a quick switch to read an OTP). */
    public static final long SETTLE_MS = TICK_MS;
    /** No payment app may have been in front for this long before screen reading comes back. */
    public static final long CALM_MS = 5_000L;
    /** The watcher stops after this long, whatever happens. */
    public static final long MAX_WATCH_MS = 30 * 60_000L;

    public enum Verdict {
        /** Keep watching. */
        WAIT,
        /** Turn screen reading back on now. */
        ENABLE,
        /** Nothing left to do: it is on again (the owner did it) or the owner switched the automation off. */
        STOP_DONE,
        /** Give up: too long, or the permission or usage access is gone. The tap notification stays. */
        STOP_FALLBACK
    }

    /**
     * @param autoOn             the owner's "turn screen reading back on automatically" setting
     * @param secureGranted      WRITE_SECURE_SETTINGS is granted
     * @param usageGranted       Usage access is granted (needed to see the foreground app)
     * @param alreadyEnabled     Jarvis's accessibility service is enabled again
     * @param foregroundIsPay    the app in front is a payment app; ignored when {@code foregroundKnown} is false
     * @param foregroundKnown    the foreground app could be read at all
     * @param nowMs              the clock
     * @param startedMs          when the watcher started (the step-aside time)
     * @param lastPayInFrontMs   the last time a payment app was seen in front (the start time until one is seen)
     * @param calmSinceMs        the first reading without a payment app in front since one was last seen (this reading's time
     *                           when it is the first), or -1 when the last known reading was a payment app
     */
    public static Verdict decide(boolean autoOn, boolean secureGranted, boolean usageGranted, boolean alreadyEnabled,
                                 boolean foregroundIsPay, boolean foregroundKnown, long nowMs, long startedMs, long lastPayInFrontMs,
                                 long calmSinceMs) {
        if (alreadyEnabled || !autoOn) return Verdict.STOP_DONE;
        if (!secureGranted || !usageGranted) return Verdict.STOP_FALLBACK;
        if (nowMs - startedMs >= MAX_WATCH_MS) return Verdict.STOP_FALLBACK;
        if (!foregroundKnown) return Verdict.WAIT;
        if (foregroundIsPay) return Verdict.WAIT;
        if (calmSinceMs < 0 || nowMs - calmSinceMs < SETTLE_MS) return Verdict.WAIT;
        if (nowMs - lastPayInFrontMs >= CALM_MS) return Verdict.ENABLE;
        return Verdict.WAIT;
    }

    /**
     * How long to wait before the next look: 3 s in the first minute, 10 s up to five minutes, 30 s after that; 3 s whenever the
     * last reading was calm (no payment app), so the confirming second reading comes quickly.
     *
     * @param calmSinceMs as in {@link #decide}; -1 when the last known reading was a payment app
     */
    public static long nextDelayMs(long nowMs, long startedMs, long calmSinceMs) {
        if (calmSinceMs >= 0) return TICK_MS;
        long elapsed = nowMs - startedMs;
        if (elapsed < FAST_FOR_MS) return TICK_MS;
        if (elapsed < MID_FOR_MS) return TICK_MID_MS;
        return TICK_SLOW_MS;
    }

    /** Whether the watcher should start at all (otherwise today's tap notification is the only way back). */
    public static boolean canWatch(boolean autoOn, boolean secureGranted, boolean usageGranted) {
        return autoOn && secureGranted && usageGranted;
    }
}
