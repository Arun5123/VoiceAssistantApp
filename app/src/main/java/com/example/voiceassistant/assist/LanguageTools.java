package com.example.voiceassistant.assist;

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
        private final long[] ring = new long[50];
        private int n, next, failures;
        private long coldMs = -1;

        public synchronized void record(long ms, boolean ok) {
            if (!ok) {
                failures++;
                return;
            }
            ring[next] = ms;
            next = (next + 1) % ring.length;
            if (n < ring.length) n++;
        }

        public synchronized void recordCold(long ms) {
            coldMs = ms;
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

        public synchronized String summary() {
            if (n == 0 && coldMs < 0 && failures == 0) return "No Tamil translations measured yet.";
            return "Tamil to English translation: " + n + " measured, median " + percentile(50) + " ms, slowest 1 in 20 " + percentile(95)
                    + " ms, first (cold) call " + (coldMs < 0 ? "not measured" : coldMs + " ms") + ", " + failures + " failed.";
        }
    }

    private static final Latency LATENCY = new Latency();

    /** The timing hook: what translation costs on this phone (the debug QA and the health check read this). */
    public static Latency latency() {
        return LATENCY;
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
