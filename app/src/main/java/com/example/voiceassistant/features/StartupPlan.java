package com.example.voiceassistant.features;

/**
 * Batch 15 (meeting action 6): which app-start hooks run where, and whether the alarm re-booking hooks
 * need to run at all on this process start. Pure Java (no Android), so the decision is tested on the JVM;
 * the Android side (reading the boot count, the sentinel alarm, the exit reasons) is in {@link FeatureHooks}.
 *
 * <p>Every app-start hook has exactly one {@link Kind}:
 * <ul>
 *   <li>{@link Kind#MAIN}: runs on every process start, on the main thread, in order (in-process listeners,
 *       caches read by matches(), hooks that mix a listener with an alarm).</li>
 *   <li>{@link Kind#SCHEDULE}: only books alarms the system forgets on reboot, update, force-stop or a clock
 *       change. Runs (on the main thread, in order) only when {@link #needReason} says so.</li>
 *   <li>{@link Kind#BACKGROUND}: runs on every process start, on one background thread.</li>
 * </ul>
 */
public final class StartupPlan {

    public enum Kind { MAIN, SCHEDULE, BACKGROUND }

    /** A clock change moves the wall-clock time of the boot by more than this (NTP slews stay far below it). */
    public static final long CLOCK_TOLERANCE_MS = 2L * 60 * 1000;
    /** Safety net: the alarms are booked again at least this often, whatever else says. */
    public static final long STALE_MS = 6L * 60 * 60 * 1000;

    private StartupPlan() {}

    /** What the last full run of the SCHEDULE hooks saw, or what this start sees. */
    public static final class Epoch {
        /** versionCode | lastUpdateTime | boot count | time-zone id | zone offset now. */
        public final String key;
        /** System.currentTimeMillis() - SystemClock.elapsedRealtime(): the wall-clock time of the boot. */
        public final long bootWallMs;
        /** When the SCHEDULE hooks last all ran (stored epoch), or now (this start). */
        public final long atMs;

        public Epoch(String key, long bootWallMs, long atMs) {
            this.key = key == null ? "" : key;
            this.bootWallMs = bootWallMs;
            this.atMs = atMs;
        }
    }

    /** The stored key's parts in one string. bootCount -1 when Settings.Global.BOOT_COUNT is unreadable. */
    public static String key(long versionCode, long lastUpdateTime, int bootCount, String zoneId, int zoneOffsetMs) {
        return versionCode + "|" + lastUpdateTime + "|" + bootCount + "|" + zoneId + "|" + zoneOffsetMs;
    }

    /**
     * Null when the SCHEDULE hooks can be skipped; otherwise a short reason for the log.
     *
     * @param stored            the epoch saved after the last full run, or null when there is none
     * @param now               this start's epoch
     * @param sentinelAlive     whether the far-future sentinel alarm booked after the last run still exists
     *                          (a force-stop or reboot removes it together with every other alarm)
     * @param stoppedSinceRun   whether Android reports a force-stop / user stop / package change after the last run
     */
    public static String needReason(Epoch stored, Epoch now, boolean sentinelAlive, boolean stoppedSinceRun) {
        if (now == null) return "no-epoch";
        if (stored == null || stored.key.isEmpty()) return "first";
        if (!stored.key.equals(now.key)) return "key";
        if (Math.abs(stored.bootWallMs - now.bootWallMs) > CLOCK_TOLERANCE_MS) return "clock";
        long age = now.atMs - stored.atMs;
        if (age < 0 || age >= STALE_MS) return "stale";
        if (!sentinelAlive) return "sentinel";
        if (stoppedSinceRun) return "stopped";
        return null;
    }

    // ApplicationExitInfo.REASON_* (copied so the JVM test needs no Android).
    static final int REASON_USER_REQUESTED = 10;
    static final int REASON_USER_STOPPED = 11;
    static final int REASON_PACKAGE_STATE_CHANGE = 15;
    static final int REASON_PACKAGE_UPDATED = 16;

    /** Whether a process exit with this reason also cleared the app's alarms (force-stop, task-manager stop, update). */
    public static boolean exitClearsAlarms(int reason) {
        return reason == REASON_USER_REQUESTED || reason == REASON_USER_STOPPED
                || reason == REASON_PACKAGE_STATE_CHANGE || reason == REASON_PACKAGE_UPDATED;
    }

    /** The one debug line the lead compares before/after on the phone. */
    public static String timingLine(long mainMs, long bgMs, int hooks, int skipped, String reason) {
        return "startup ms main=" + mainMs + " bg=" + bgMs + " hooks=" + hooks + " skipped=" + skipped
                + " schedule=" + (reason == null ? "skip" : reason);
    }
}
