package com.example.voiceassistant.features.shop;

/**
 * The limits of one scan: each app gets {@link #PER_APP_MS} (settling, reading and one scroll together), the whole scan
 * {@link #TOTAL_MS}, and the scan stops before opening another app when the phone is low on memory. A stop keeps what was
 * read so far: the answer is partial and says which apps were not reached. Pure Java.
 */
public final class ScanBudget {
    private ScanBudget() {}

    public static final long PER_APP_MS = 14_000;
    /** An app read screen by screen ({@link ScrollRead}) gets longer: settle, then up to six scrolls. */
    public static final long DEEP_APP_MS = 30_000;
    public static final long TOTAL_MS = 100_000;
    /** A scroll for more rows is only worth it with this much of the app's time left. */
    public static final long SCROLL_NEEDS_MS = 4_000;
    /** Jarvis's own heap headroom below which it stops opening apps (the screen trees are the big allocation). */
    public static final long MIN_HEAP_FREE_BYTES = 24L * 1024 * 1024;
    /** Nodes read from one screen at most; deeper or longer trees are cut (a results list never needs more). */
    public static final int MAX_NODES = 2500;

    public enum Stop { NONE, USER, TIME, MEMORY }

    /** Why to stop before the next app, or NONE. {@code lowMemory} is the system's flag; heapFree is Jarvis's own headroom. */
    public static Stop beforeNextApp(boolean cancelled, long startedAt, long now, boolean lowMemory, long heapFree) {
        if (cancelled) return Stop.USER;
        if (lowMemory || (heapFree >= 0 && heapFree < MIN_HEAP_FREE_BYTES)) return Stop.MEMORY;
        // Starting another app needs at least a few seconds of the total.
        if (now - startedAt > TOTAL_MS - SCROLL_NEEDS_MS) return Stop.TIME;
        return Stop.NONE;
    }

    /** The deadline for one app: its own cap, never past the scan's total. */
    public static long appDeadline(long startedAt, long appStart) {
        return Math.min(appStart + PER_APP_MS, startedAt + TOTAL_MS);
    }

    /** The deadline for one app that is read screen by screen. */
    public static long appDeadline(long startedAt, long appStart, boolean deep) {
        return deep ? Math.min(appStart + DEEP_APP_MS, startedAt + TOTAL_MS) : appDeadline(startedAt, appStart);
    }
}
