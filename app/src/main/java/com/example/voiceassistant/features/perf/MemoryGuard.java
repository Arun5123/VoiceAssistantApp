package com.example.voiceassistant.features.perf;

import android.app.ActivityManager;
import android.content.Context;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

/**
 * Memory-pressure guard for the 3.5 GB phone. Two jobs:
 * <ul>
 * <li>{@link #busy}: heavy work (shopping scans, inbox sweeps, OCR, model loads) asks first; a non-null answer is the sentence
 * to speak ("low memory, try again in a moment") and the work must not start;</li>
 * <li>{@link #onTrimMemory}: ApplicationClass forwards the system's trim level; every registered heavy part releases itself
 * (the language model, the voice-ID model, the translation packs);</li>
 * <li>{@link #inUse} / {@link #doneWith}: on-device OCR and image labelling say while they are loaded, and {@link #mayLoadLlm}
 * refuses the ~1 GB language model meanwhile (callers fall back to rules). The wake word is never checked or refused.</li>
 * </ul>
 * Usage: {@code String why = MemoryGuard.busy(ctx, c.tamil()); if (why != null) { c.reply(why); return; }}
 */
public final class MemoryGuard {
    private MemoryGuard() {}

    /** ComponentCallbacks2 levels, as literals so the JVM kit needs no Android constants. */
    public static final int TRIM_RUNNING_LOW = 10;
    public static final int TRIM_RUNNING_CRITICAL = 15;
    public static final int TRIM_UI_HIDDEN = 20;

    /** Free RAM below this is "low" (MB). The phone has 3.5 GB; Android's own low-memory line is far lower. */
    static final long LOW_AVAIL_MB = 350;
    /** A trim signal this recent still counts as pressure. */
    static final long TRIM_MEMORY_MS = 60_000L;

    /** A heavy part that can give its memory back and rebuild itself on the next use. */
    public interface Releasable {
        void release(int level);
    }

    private static final List<Releasable> PARTS = new ArrayList<>();
    /** Heavy models loaded right now, by name, with how many users each has. */
    private static final Map<String, Integer> IN_USE = new HashMap<>();
    private static volatile int lastTrimLevel;
    private static volatile long lastTrimAt = -1;

    /** Registers a heavy part (idempotent per object). Call from the part's own lazy initialiser. */
    public static void register(Releasable part) {
        synchronized (PARTS) {
            if (!PARTS.contains(part)) PARTS.add(part);
        }
    }

    /** True when this trim level should free big things: low, critical or background levels; not the plain "UI hidden" (20). */
    static boolean shouldRelease(int level) {
        return level >= TRIM_RUNNING_LOW && level != TRIM_UI_HIDDEN;
    }

    /** From Application.onTrimMemory. Records the level and asks every registered part to release. */
    public static void onTrimMemory(int level) {
        onTrimMemory(level, System.currentTimeMillis());
    }

    static void onTrimMemory(int level, long now) {
        if (!shouldRelease(level)) return;
        lastTrimLevel = level;
        lastTrimAt = now;
        List<Releasable> copy;
        synchronized (PARTS) {
            copy = new ArrayList<>(PARTS);
        }
        for (Releasable p : copy) {
            try {
                p.release(level);
            } catch (RuntimeException | LinkageError ignored) {
                // one part failing to release must not stop the others
            }
        }
    }

    /** Pure decision, tested on the JVM. */
    static boolean lowFor(long availMb, boolean systemLowFlag, long msSinceTrim) {
        return systemLowFlag || availMb < LOW_AVAIL_MB || (msSinceTrim >= 0 && msSinceTrim < TRIM_MEMORY_MS);
    }

    /** True when RAM is short right now (never throws; false when it cannot tell). */
    public static boolean isLow(Context context) {
        try {
            long since = lastTrimAt < 0 ? -1 : System.currentTimeMillis() - lastTrimAt;
            if (context == null) return lowFor(Long.MAX_VALUE, false, since);
            ActivityManager am = context.getSystemService(ActivityManager.class);
            if (am == null) return lowFor(Long.MAX_VALUE, false, since);
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            return lowFor(mi.availMem / (1024 * 1024), mi.lowMemory, since);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** A heavy model (OCR, image labelling) is loaded; pair every call with {@link #doneWith} (in a finally or onDestroy). */
    public static void inUse(String name) {
        if (name == null) return;
        synchronized (IN_USE) {
            IN_USE.merge(name, 1, Integer::sum);
        }
    }

    /** The heavy model {@code name} was closed. Extra calls are ignored. */
    public static void doneWith(String name) {
        if (name == null) return;
        synchronized (IN_USE) {
            Integer n = IN_USE.get(name);
            if (n == null) return;
            if (n <= 1) IN_USE.remove(name);
            else IN_USE.put(name, n - 1);
        }
    }

    /** The heavy models loaded right now, sorted (for logs, the health check and tests). */
    public static List<String> inUse() {
        synchronized (IN_USE) {
            return new ArrayList<>(new TreeSet<>(IN_USE.keySet()));
        }
    }

    /** Pure decision, tested on the JVM: the language model loads only when memory is fine and no other heavy model is loaded. */
    static boolean llmAllowed(boolean low, int heavyInUse) {
        return !low && heavyInUse == 0;
    }

    /** Whether the ~1 GB language model may load now (never throws). Already-loaded models are not affected. */
    public static boolean mayLoadLlm(Context context) {
        int n;
        synchronized (IN_USE) {
            n = IN_USE.size();
        }
        return llmAllowed(isLow(context), n);
    }

    /** The sentence to speak when the work must wait, or null when it may go ahead. */
    public static String busy(Context context, boolean tamil) {
        return isLow(context) ? message(tamil) : null;
    }

    public static String message(boolean tamil) {
        return tamil ? "நினைவகம் குறைவாக உள்ளது. சிறிது நேரம் கழித்து மீண்டும் முயற்சி செய்யுங்கள்."
                : "The phone is low on memory right now. Try again in a moment.";
    }

    /** For tests and the perf report: the last trim level that released things (0 = none yet). */
    public static int lastTrimLevel() {
        return lastTrimLevel;
    }

    /** One line for logs and the health check: "memory ok" / "memory low". */
    public static String status(Context context) {
        List<String> heavy = inUse();
        return String.format(Locale.ROOT, "memory %s", isLow(context) ? "low" : "ok")
                + (heavy.isEmpty() ? "" : " (in use: " + String.join(", ", heavy) + ")");
    }
}
