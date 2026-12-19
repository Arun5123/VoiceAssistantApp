package com.example.voiceassistant.assist;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.nl.smartreply.SmartReply;
import com.google.mlkit.nl.smartreply.SmartReplyGenerator;
import com.google.mlkit.nl.smartreply.SmartReplySuggestion;
import com.google.mlkit.nl.smartreply.SmartReplySuggestionResult;
import com.google.mlkit.nl.smartreply.TextMessage;
import com.google.mlkit.nl.translate.TranslateLanguage;
import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.LongSupplier;

/**
 * On-device language features from Google ML Kit: Tamil<->English translation (the language
 * pack, about 30 MB, downloads once) and English Smart Reply suggestions. Nothing is sent to a server
 * apart from that one-time model download.
 */
public final class LanguageTools {
    private static final String TAG = "LanguageTools";

    public interface TextCallback {
        /** Main thread. On failure, the original text is passed back unchanged. */
        void onResult(String text, boolean ok);
    }

    public interface SuggestionsCallback {
        void onSuggestions(List<String> suggestions);
    }

    private static Translator toEnglish;
    private static Translator toTamil;
    private static SmartReplyGenerator smartReply;

    private LanguageTools() {}

    /** Both language packs are on the phone (set when the one-time download finished, or was already done). */
    private static volatile boolean toEnglishReady, toTamilReady;
    private static volatile boolean warmed;

    /** Pure, memory-only translation timings (no text is kept): the last 50, the failures, and the cold first call. */
    public static final class Latency {
        // Configurable defaults
        public static final int DEFAULT_RING_SIZE = 50;
        public static final long DEFAULT_WINDOW_MS = 3_600_000L; // 1 hour

        private final long[] ring;
        private final long[] timestamps;
        private int n, next, failures;
        private long coldMs = -1;
        
        /** Configurable parameters */
        private final int ringSize;
        private final long windowMs;
        
        /** Persistent storage */
        private SharedPreferences prefs;
        private static final String PREFS_NAME = "LanguageToolsLatencyPrefs";
        private static final String KEY_RING_SIZE = "ringSize";
        private static final String KEY_WINDOW_MS = "windowMs";
        private static final String KEY_N = "n";
        private static final String KEY_NEXT = "next";
        private static final String KEY_FAILURES = "failures";
        private static final String KEY_COLD_MS = "coldMs";
        private static final String KEY_RING_PREFIX = "ring_";
        private static final String KEY_TIMESTAMP_PREFIX = "ts_";
        
        /** Moving average cache */
        private double movingAvg50 = -1;
        private double movingAvg95 = -1;
        private long trendDirection = 0;
        
        /** Clock supplier for testability (defaults to System.currentTimeMillis). */
        private final java.util.function.LongSupplier clock;

        public Latency() {
            this(DEFAULT_RING_SIZE, DEFAULT_WINDOW_MS);
        }
        
        public Latency(int ringSize, long windowMs) {
            this.ringSize = Math.max(1, ringSize);
            this.windowMs = Math.max(1, windowMs);
            this.ring = new long[this.ringSize];
            this.timestamps = new long[this.ringSize];
            this.clock = System::currentTimeMillis;
        }
        
        /** Constructor with explicit clock for testability. */
        public Latency(int ringSize, long windowMs, java.util.function.LongSupplier clock) {
            this.ringSize = Math.max(1, ringSize);
            this.windowMs = Math.max(1, windowMs);
            this.ring = new long[this.ringSize];
            this.timestamps = new long[this.ringSize];
            this.clock = clock;
        }
        
        /** Create an instance with persistence enabled. */
        public static Latency withPersistence(Context context, int ringSize, long windowMs) {
            Latency instance = new Latency(ringSize, windowMs);
            instance.initPersistence(context);
            return instance;
        }
        
        /** Create an instance with default configuration and persistence. */
        public static Latency withPersistence(Context context) {
            return withPersistence(context, DEFAULT_RING_SIZE, DEFAULT_WINDOW_MS);
        }
        
        private void initPersistence(Context context) {
            this.prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            loadFromPrefs();
        }
        
        /** Save current state to persistent storage. */
        public synchronized void saveToPrefs() {
            if (prefs == null) return;
            SharedPreferences.Editor editor = prefs.edit();
            editor.putInt(KEY_RING_SIZE, ringSize);
            editor.putLong(KEY_WINDOW_MS, windowMs);
            editor.putInt(KEY_N, n);
            editor.putInt(KEY_NEXT, next);
            editor.putInt(KEY_FAILURES, failures);
            editor.putLong(KEY_COLD_MS, coldMs);
            for (int i = 0; i < n; i++) {
                int idx = (next - n + i + ringSize) % ringSize;
                editor.putLong(KEY_RING_PREFIX + i, ring[idx]);
                editor.putLong(KEY_TIMESTAMP_PREFIX + i, timestamps[idx]);
            }
            editor.apply();
        }
        
        /** Load state from persistent storage. */
        private synchronized void loadFromPrefs() {
            if (prefs == null) return;
            int savedRingSize = prefs.getInt(KEY_RING_SIZE, -1);
            long savedWindowMs = prefs.getLong(KEY_WINDOW_MS, -1);
            
            if (savedRingSize != ringSize || savedWindowMs != windowMs) {
                return;
            }
            
            n = prefs.getInt(KEY_N, 0);
            next = prefs.getInt(KEY_NEXT, 0);
            failures = prefs.getInt(KEY_FAILURES, 0);
            coldMs = prefs.getLong(KEY_COLD_MS, -1L);
            
            for (int i = 0; i < n; i++) {
                ring[i] = prefs.getLong(KEY_RING_PREFIX + i, 0L);
                timestamps[i] = prefs.getLong(KEY_TIMESTAMP_PREFIX + i, 0L);
            }
            
            updateTrend();
        }
        
        /** Clear all persistent data. */
        public synchronized void clearPersistence() {
            if (prefs == null) return;
            prefs.edit().clear().apply();
            reset();
        }
        
        /** Reset all measurements (keeps configuration). */
        public synchronized void reset() {
            n = 0;
            next = 0;
            failures = 0;
            coldMs = -1;
            movingAvg50 = -1;
            movingAvg95 = -1;
            trendDirection = 0;
        }

        public synchronized void record(long ms, boolean ok) {
            if (!ok) {
                failures++;
                saveToPrefs();
                return;
            }
            long now = clock.getAsLong();
            ring[next] = ms;
            timestamps[next] = now;
            next = (next + 1) % ring.length;
            if (n < ring.length) n++;
            
            updateTrend();
            saveToPrefs();
        }

        public synchronized void recordCold(long ms) {
            if (coldMs < 0) coldMs = ms;
            saveToPrefs();
        }

        public synchronized int count() {
            return n;
        }

        public synchronized int failures() {
            return failures;
        }

        public synchronized long coldMs() {
            return coldMs;
        }

        /** The p-th percentile (0-100) of the recorded timings in ms, or -1 when there are none. */
        public synchronized long percentile(int p) {
            if (n == 0) return -1;
            long[] c = java.util.Arrays.copyOf(ring, n);
            java.util.Arrays.sort(c);
            int i = (int) Math.min(n - 1, Math.max(0, Math.ceil(p / 100.0 * n) - 1));
            return c[i];
        }
        
        /** Average of all recorded latencies, or -1 when empty. */
        public synchronized double average() {
            if (n == 0) return -1;
            long sum = 0;
            for (int i = 0; i < n; i++) {
                sum += ring[i];
            }
            return (double) sum / n;
        }
        
        /** Standard deviation of recorded latencies, or -1 when empty. */
        public synchronized double stdDev() {
            if (n <= 1) return -1;
            double avg = average();
            double sumSq = 0;
            for (int i = 0; i < n; i++) {
                double diff = ring[i] - avg;
                sumSq += diff * diff;
            }
            return Math.sqrt(sumSq / (n - 1));
        }
        
        /** Count of measurements within the configured time window. */
        public synchronized int countInWindow() {
            if (n == 0) return 0;
            long now = clock.getAsLong();
            long cutoff = now - windowMs;
            int count = 0;
            for (int i = 0; i < n; i++) {
                int idx = (next - n + i + ringSize) % ringSize;
                if (timestamps[idx] >= cutoff) count++;
            }
            return count;
        }
        
        /** Average latency within the time window, or -1 if no data. */
        public synchronized double averageInWindow() {
            long now = clock.getAsLong();
            long cutoff = now - windowMs;
            long sum = 0;
            int count = 0;
            for (int i = 0; i < n; i++) {
                int idx = (next - n + i + ringSize) % ringSize;
                if (timestamps[idx] >= cutoff) {
                    sum += ring[idx];
                    count++;
                }
            }
            return count > 0 ? (double) sum / count : -1;
        }
        
        /** p-th percentile within the time window, or -1 if no data. */
        public synchronized long percentileInWindow(int p) {
            long now = clock.getAsLong();
            long cutoff = now - windowMs;
            int windowCount = 0;
            for (int i = 0; i < n; i++) {
                int idx = (next - n + i + ringSize) % ringSize;
                if (timestamps[idx] >= cutoff) windowCount++;
            }
            if (windowCount == 0) return -1;
            
            long[] windowData = new long[windowCount];
            int wi = 0;
            for (int i = 0; i < n; i++) {
                int idx = (next - n + i + ringSize) % ringSize;
                if (timestamps[idx] >= cutoff) {
                    windowData[wi++] = ring[idx];
                }
            }
            java.util.Arrays.sort(windowData);
            int idx = (int) Math.min(windowCount - 1, Math.max(0, Math.ceil(p / 100.0 * windowCount) - 1));
            return windowData[idx];
        }
        
        /** Get the trend direction: 1 = improving (latency decreasing), -1 = degrading, 0 = stable. */
        public synchronized long trendDirection() {
            return trendDirection;
        }
        
        /** Get the 50th percentile moving average (cached). */
        public synchronized double movingAvg50() {
            return movingAvg50;
        }
        
        /** Get the 95th percentile moving average (cached). */
        public synchronized double movingAvg95() {
            return movingAvg95;
        }
        
        /** Update trend metrics based on recent data. */
        private void updateTrend() {
            if (n < 10) {
                movingAvg50 = percentile(50);
                movingAvg95 = percentile(95);
                trendDirection = 0;
                return;
            }
            
            // Compare recent 10 vs previous 10
            int recentCount = Math.min(10, n);
            int prevCount = Math.min(10, n - recentCount);
            
            if (prevCount < 5) {
                movingAvg50 = percentile(50);
                movingAvg95 = percentile(95);
                trendDirection = 0;
                return;
            }
            
            long recentSum = 0, prevSum = 0;
            for (int i = 0; i < recentCount; i++) {
                int idx = (next - 1 - i + ringSize) % ringSize;
                recentSum += ring[idx];
            }
            for (int i = 0; i < prevCount; i++) {
                int idx = (next - 1 - recentCount - i + ringSize) % ringSize;
                prevSum += ring[idx];
            }
            
            double recentAvg = (double) recentSum / recentCount;
            double prevAvg = (double) prevSum / prevCount;
            
            movingAvg50 = percentile(50);
            movingAvg95 = percentile(95);
            
            double change = (recentAvg - prevAvg) / prevAvg;
            if (change < -0.1) trendDirection = 1;      // Improving (>10% better)
            else if (change > 0.1) trendDirection = -1; // Degrading (>10% worse)
            else trendDirection = 0;                    // Stable
        }
        
        /** Get the configured ring buffer size. */
        public int getRingSize() {
            return ringSize;
        }
        
        /** Get the configured time window in milliseconds. */
        public long getWindowMs() {
            return windowMs;
        }

        public synchronized String summary() {
            if (n == 0 && coldMs < 0 && failures == 0) return "No Tamil translations measured yet.";
            String trendStr = "";
            if (trendDirection == 1) trendStr = ", trend: improving";
            else if (trendDirection == -1) trendStr = ", trend: degrading";
            return "Tamil to English translation: " + n + " measured, median " + percentile(50) + " ms, slowest 1 in 20 " + percentile(95)
                    + " ms, avg " + String.format("%.0f", average()) + " ms, stdDev " + String.format("%.0f", stdDev()) + " ms, first (cold) call " + (coldMs < 0 ? "not measured" : coldMs + " ms") + ", " + failures + " failed" + trendStr + ".";
        }
        
        /** Detailed summary including windowed statistics. */
        public synchronized String detailedSummary() {
            if (n == 0 && coldMs < 0 && failures == 0) return "No Tamil translations measured yet.";
            int windowCount = countInWindow();
            return "Tamil to English translation:\n" +
                   "  All time: " + n + " measured, median " + percentile(50) + " ms, p95 " + percentile(95) + " ms, " +
                   "avg " + String.format("%.0f", average()) + " ms, stdDev " + String.format("%.0f", stdDev()) + " ms\n" +
                   "  Last " + (windowMs / 60000) + " min: " + windowCount + " measured, " +
                   "median " + percentileInWindow(50) + " ms, p95 " + percentileInWindow(95) + " ms, " +
                   "avg " + String.format("%.0f", averageInWindow()) + " ms\n" +
                   "  Cold start: " + (coldMs < 0 ? "not measured" : coldMs + " ms") + "\n" +
                   "  Failures: " + failures +
                   (trendDirection == 1 ? " (improving)" : trendDirection == -1 ? " (degrading)" : " (stable)");
        }
    }

    private static final Latency LATENCY = new Latency();

    /** The timing hook: what translation costs on this phone (the debug QA and the health check read this). */
    public static Latency latency() {
        return LATENCY;
    }
    
    /** Create a new Latency instance with persistence enabled. */
    public static Latency createPersistentLatency(Context context) {
        return Latency.withPersistence(context);
    }
    
    /** Create a new Latency instance with custom config and persistence. */
    public static Latency createPersistentLatency(Context context, int ringSize, long windowMs) {
        return Latency.withPersistence(context, ringSize, windowMs);
    }

    /** True when both packs are on the phone, so the first Tamil command needs no download. */
    public static boolean modelsReady() {
        return toEnglishReady && toTamilReady;
    }

    /**
     * Starts downloading both language packs in the background so the first Tamil command is fast, then runs one tiny translation to
     * load the model into memory (the first real call otherwise pays for that). Safe to call often: it only does work once the packs
     * are missing or the model is cold.
     */
    public static void prepare() {
        for (boolean intoTamil : new boolean[]{false, true}) {
            final boolean tamil = intoTamil;
            translator(tamil).downloadModelIfNeeded(new DownloadConditions.Builder().build())
                    .addOnSuccessListener(unused -> {
                        if (tamil) toTamilReady = true;
                        else toEnglishReady = true;
                        if (!tamil) warmUp();
                    })
                    .addOnFailureListener(e -> Log.w(TAG, "Language pack not downloaded yet: " + e.getMessage()));
        }
    }

    /** One tiny Tamil to English translation, timed as the cold call; no user text is involved. */
    private static void warmUp() {
        if (warmed) return;
        warmed = true;
        final long t0 = System.nanoTime();
        translator(false).translate("வணக்கம்")
                .addOnSuccessListener(r -> LATENCY.recordCold((System.nanoTime() - t0) / 1_000_000))
                .addOnFailureListener(e -> warmed = false);
    }

    public static void translate(String text, boolean intoTamil, TextCallback callback) {
        // BUG-33: a card or login secret is never handed to a translator (the router refuses it first).
        if (com.example.voiceassistant.utils.Secrets.isSecret(text)) {
            callback.onResult(text, false);
            return;
        }
        Translator translator = translator(intoTamil);
        final long t0 = System.nanoTime();
        translator.downloadModelIfNeeded(new DownloadConditions.Builder().build())
                .addOnSuccessListener(unused -> translator.translate(text)
                        .addOnSuccessListener(result -> {
                            long ms = (System.nanoTime() - t0) / 1_000_000;
                            if (!intoTamil) LATENCY.record(ms, true);
                            // timings only, never the words: QA reads this with  adb logcat -d | grep "LanguageTools: Translate"
                            Log.i(TAG, "Translate " + (intoTamil ? "en->ta" : "ta->en") + " ms=" + ms + " chars=" + text.length() + " ready=" + modelsReady()
                                    + (LATENCY.count() % 10 == 0 && !intoTamil ? " | " + LATENCY.summary() : ""));
                            callback.onResult(result, true);
                        })
                        .addOnFailureListener(e -> {
                            Log.w(TAG, "Translation failed", e);
                            if (!intoTamil) LATENCY.record(0, false);
                            callback.onResult(text, false);
                        }))
                .addOnFailureListener(e -> {
                    Log.w(TAG, "Language pack download failed", e);
                    if (!intoTamil) LATENCY.record(0, false);
                    callback.onResult(text, false);
                });
    }

    private static synchronized Translator translator(boolean intoTamil) {
        if (intoTamil) {
            if (toTamil == null) toTamil = Translation.getClient(new TranslatorOptions.Builder()
                    .setSourceLanguage(TranslateLanguage.ENGLISH).setTargetLanguage(TranslateLanguage.TAMIL).build());
            return toTamil;
        }
        if (toEnglish == null) toEnglish = Translation.getClient(new TranslatorOptions.Builder()
                .setSourceLanguage(TranslateLanguage.TAMIL).setTargetLanguage(TranslateLanguage.ENGLISH).build());
        return toEnglish;
    }

    /** Suggested replies to an English message from someone else; empty for other languages. */
    public static void suggestReplies(String incoming, SuggestionsCallback callback) {
        synchronized (LanguageTools.class) {
            if (smartReply == null) smartReply = SmartReply.getClient();
        }
        List<TextMessage> conversation = Collections.singletonList(
                TextMessage.createForRemoteUser(incoming, System.currentTimeMillis(), "sender"));
        smartReply.suggestReplies(conversation)
                .addOnSuccessListener(result -> {
                    List<String> out = new ArrayList<>();
                    if (result.getStatus() == SmartReplySuggestionResult.STATUS_SUCCESS) {
                        for (SmartReplySuggestion s : result.getSuggestions()) out.add(s.getText());
                    }
                    callback.onSuggestions(out);
                })
                .addOnFailureListener(e -> callback.onSuggestions(new ArrayList<>()));
    }
}
