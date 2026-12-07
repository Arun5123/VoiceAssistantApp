package com.example.voiceassistant.features.digest;

import android.content.Context;
import android.util.Log;

import com.example.voiceassistant.answers.AnswerEngine;
import com.example.voiceassistant.assist.LanguageTools;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.briefing.BriefingText;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BiConsumer;

/**
 * Builds one digest: the phone's facts on a background thread and the weather from the free
 * answer sources at the same time, then hands the finished text to {@code ready} on the main
 * thread exactly once (after {@link #TIMEOUT_MS} at the latest, without the weather if it's slow).
 */
final class DigestRunner {
    private DigestRunner() {}

    private static final String TAG = "DigestRunner";
    private static final long TIMEOUT_MS = 10_000;
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final MainThread MAIN = MainThread.get();

    /** Main thread. {@code ready} gets the spoken text and the data (for a notification fallback). */
    static void prepare(Context context, boolean tamil, long missedSince, BiConsumer<String, DigestData> ready) {
        Context app = context.getApplicationContext();
        new Run(app, tamil, ready).start(missedSince);
    }

    private static final class Run {
        private final Context app;
        private final boolean tamil;
        private final BiConsumer<String, DigestData> ready;
        private DigestData data;
        private String weather;
        private boolean weatherDone;
        private boolean done;

        Run(Context app, boolean tamil, BiConsumer<String, DigestData> ready) {
            this.app = app;
            this.tamil = tamil;
            this.ready = ready;
        }

        void start(long missedSince) {
            EXECUTOR.execute(() -> {
                DigestData d;
                try {
                    d = DigestSources.gather(app, missedSince);
                } catch (RuntimeException e) {
                    Log.e(TAG, "gather failed", e);
                    d = new DigestData();
                    d.canSeeNotes = d.canSeeCalls = d.canSeeCalendar = false;
                }
                DigestData result = d;
                MAIN.post(() -> {
                    data = result;
                    maybeFinish(false);
                });
            });
            try {
                weather("what's the weather", true);
            } catch (RuntimeException e) {
                Log.w(TAG, "weather failed", e);
                weatherDone = true;
            }
            MAIN.postDelayed(() -> maybeFinish(true), TIMEOUT_MS);
        }

        /** Like the briefing: where the phone is, else Chennai (AnswerEngine asks "which city?" without one). */
        private void weather(String question, boolean mayFallBack) {
            AnswerEngine engine = new AnswerEngine(app);
            engine.answer(question, tamil, new AnswerEngine.Callback() {
                @Override
                public void onAnswer(String answer, boolean inReplyLanguage) {
                    engine.shutdown();
                    if (!BriefingText.usableWeather(answer)) {
                        if (mayFallBack && !done) weather("what's the weather in chennai", false);
                        else weatherReady(null);
                    } else if (inReplyLanguage || !tamil) {
                        weatherReady(answer);
                    } else {
                        LanguageTools.translate(answer, true, (text, ok) -> MAIN.post(() -> weatherReady(ok ? text : null)));
                    }
                }

                @Override
                public void onOffline() {
                    engine.shutdown();
                    weatherReady(null);
                }
            });
        }

        private void weatherReady(String text) {
            weather = text == null ? null : text.replace(", sir", "").replace(" sir,", "").replace(" sir.", ".");
            weatherDone = true;
            maybeFinish(false);
        }

        private void maybeFinish(boolean timedOut) {
            if (done) return;
            if (!timedOut && (data == null || !weatherDone)) return;
            done = true;
            DigestData d = data != null ? data : new DigestData();
            if (data == null) d.canSeeNotes = d.canSeeCalls = d.canSeeCalendar = false;
            d.weather = weatherDone ? weather : null;
            ready.accept(DigestText.compose(d, tamil), d);
        }
    }
}
