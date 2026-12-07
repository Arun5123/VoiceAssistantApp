package com.example.voiceassistant.features.world;

import com.example.voiceassistant.assist.LanguageTools;
import com.example.voiceassistant.features.MainThread;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Headlines are searched and read in English (the app's rule); for Tamil replies they are translated on the phone, one by one,
 * with the same helper the news explainer uses. After the time limit, or when a translation fails, the English headline is kept.
 */
final class WorldTranslate {
    private WorldTranslate() {}

    static final long LIMIT_MS = 20_000L;

    /** Calls {@code done} once on the main thread with the translated (or original) lines, same order. */
    static void all(List<String> english, Consumer<List<String>> done) {
        List<String> out = new ArrayList<>(english);
        if (english.isEmpty()) {
            MainThread.get().post(() -> done.accept(out));
            return;
        }
        boolean[] finished = {false};
        MainThread.get().postDelayed(() -> finish(finished, out, done), LIMIT_MS);
        step(english, 0, out, finished, done);
    }

    private static void step(List<String> english, int i, List<String> out, boolean[] finished, Consumer<List<String>> done) {
        if (i >= english.size()) {
            MainThread.get().post(() -> finish(finished, out, done));
            return;
        }
        try {
            LanguageTools.translate(english.get(i), true, (text, ok) -> MainThread.get().post(() -> {
                if (finished[0]) return;
                if (ok && text != null && !text.trim().isEmpty()) out.set(i, text.trim());
                step(english, i + 1, out, finished, done);
            }));
        } catch (RuntimeException e) {
            MainThread.get().post(() -> finish(finished, out, done));
        }
    }

    private static void finish(boolean[] finished, List<String> out, Consumer<List<String>> done) {
        if (finished[0]) return;
        finished[0] = true;
        done.accept(new ArrayList<>(out));
    }
}
