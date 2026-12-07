package com.example.voiceassistant.features.routines;

import android.os.Handler;
import android.os.Looper;

import com.example.voiceassistant.assist.LanguageTools;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * On-device English->Tamil translation with a time limit: the first use may wait on a language-pack
 * download that never finishes offline, and the user must still get exactly one reply.
 */
final class SafeTranslate {
    private static final long TIMEOUT_MS = 8_000L;

    private SafeTranslate() {}

    /** Calls back once on the main thread; on timeout or failure with the English text and ok=false. */
    static void toTamil(String english, LanguageTools.TextCallback callback) {
        Handler main = new Handler(Looper.getMainLooper());
        AtomicBoolean done = new AtomicBoolean(false);
        Runnable timeout = () -> {
            if (done.compareAndSet(false, true)) callback.onResult(english, false);
        };
        main.postDelayed(timeout, TIMEOUT_MS);
        try {
            LanguageTools.translate(english, true, (text, ok) -> main.post(() -> {
                if (done.compareAndSet(false, true)) {
                    main.removeCallbacks(timeout);
                    callback.onResult(text == null ? english : text, ok && text != null);
                }
            }));
        } catch (RuntimeException e) {
            main.removeCallbacks(timeout);
            if (done.compareAndSet(false, true)) callback.onResult(english, false);
        }
    }
}
