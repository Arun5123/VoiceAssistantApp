package com.example.voiceassistant.features.vocabulary;

import android.content.Context;
import android.util.Log;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * The personal vocabulary for the speech recogniser: up to {@link HintRanker#MAX} phrases the user
 * is likely to say (taught words, "Jarvis", the owner's name, nicknames, contacts, list names,
 * saved places, app names), best first. The recogniser gets them as biasing strings so names like
 * "Kaushik" or "Thiruvalluvar" are heard right.
 *
 * <p>{@link #hints} never blocks: it returns the cached phrases (just "Jarvis" before the first
 * build) and rebuilds them in the background when they're older than 6 hours.
 */
public final class Vocabulary {
    private static final String TAG = "Vocabulary";
    private static final List<String> FALLBACK = Collections.singletonList("Jarvis");
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "vocabulary");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });
    private static final AtomicBoolean QUEUED = new AtomicBoolean();

    private static volatile List<String> hints;
    private static volatile List<String> automatic = Collections.emptyList();
    private static volatile long builtAt;

    private Vocabulary() {}

    /**
     * The phrases to bias the recogniser towards, best first (unmodifiable). Safe on the main
     * thread: starts a background rebuild when the list is missing or older than 6 hours.
     */
    public static List<String> hints(Context context) {
        List<String> h = hints;
        if (h == null || Freshness.stale(builtAt, System.currentTimeMillis())) refreshAsync(context);
        return h != null ? h : FALLBACK;
    }

    /** Rebuilds the hints in the background unless they're fresh (call at app or service start). */
    public static void refreshAsync(Context context) {
        if (hints != null && !Freshness.stale(builtAt, System.currentTimeMillis())) return;
        queue(context);
    }

    /** Rebuilds soon whatever their age (a word was taught or forgotten). */
    static void refreshSoon(Context context) {
        queue(context);
    }

    /** Rebuilds the hints now and returns them. Background thread only. */
    public static List<String> refresh(Context context) {
        Context app = context.getApplicationContext();
        try {
            HintRanker r = new HintRanker();
            int taught = VocabularySources.collect(app, r);
            List<String> top = Collections.unmodifiableList(r.top(HintRanker.MAX));
            hints = top;
            automatic = Collections.unmodifiableList(new ArrayList<>(top.subList(Math.min(taught, top.size()), top.size())));
            builtAt = System.currentTimeMillis();
            return top;
        } catch (RuntimeException e) {
            Log.w(TAG, "vocabulary rebuild failed: " + e.getMessage());
            builtAt = Freshness.afterFailure(System.currentTimeMillis());
            // Without this, a failed first build left hints null and every listen queued another one.
            if (hints == null) hints = FALLBACK;
            return hints;
        }
    }

    /** The phrases picked up automatically at the last build (not the taught ones), best first. */
    static List<String> automatic() {
        return automatic;
    }

    private static void queue(Context context) {
        if (!QUEUED.compareAndSet(false, true)) return;
        Context app = context.getApplicationContext();
        EXECUTOR.execute(() -> {
            QUEUED.set(false); // a change during this build queues another one
            refresh(app);
        });
    }
}
