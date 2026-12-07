package com.example.voiceassistant.features.friend;

/**
 * "You've been at it for three hours": the phone is checked every half hour and these rules turn the
 * checks into "screen has been on continuously since". Pure.
 */
final class Stretch {
    private Stretch() {}

    static final long LIMIT_MS = 3L * 3_600_000L;
    /** Two checks further apart than this don't prove the screen stayed on in between. */
    static final long MAX_GAP_MS = 50L * 60_000L;

    /** The new "on since" (0 = the screen is off or the run was broken) after a check. */
    static long onSince(long prevSince, long prevCheck, long now, boolean screenOn) {
        if (!screenOn) return 0;
        if (prevSince == 0 || prevCheck == 0 || now - prevCheck > MAX_GAP_MS) return now;
        return prevSince;
    }

    static boolean due(long since, long now) {
        return since > 0 && now - since >= LIMIT_MS;
    }

    /** "three hours" for a spoken line, rounded down to whole hours (at least one). */
    static int hours(long since, long now) {
        return (int) Math.max(1, (now - since) / 3_600_000L);
    }
}
