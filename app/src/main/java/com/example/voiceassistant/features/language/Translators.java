package com.example.voiceassistant.features.language;

import android.util.Log;

import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.common.model.RemoteModelManager;
import com.google.mlkit.nl.translate.TranslateLanguage;
import com.google.mlkit.nl.translate.TranslateRemoteModel;
import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * English -> any ML Kit language, fully on device. Each language pack (about 30 MB) downloads once;
 * after that translation works offline and the text never leaves the phone.
 */
final class Translators {
    private static final String TAG = "Translators";

    interface Downloaded {
        /** Main thread. */
        void onResult(boolean downloaded);
    }

    interface Result {
        /** Main thread. {@code text} is null on failure. */
        void onResult(String text);
    }

    // Each open translator keeps its model in memory; on a 3.5 GB phone keep only the last two.
    private static final int MAX_OPEN = 2;
    private static final Map<String, Translator> CACHE = new LinkedHashMap<String, Translator>(4, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Translator> eldest) {
            if (size() <= MAX_OPEN) return false;
            try {
                eldest.getValue().close();
            } catch (Exception e) {
                Log.w(TAG, "Closing translator failed", e);
            }
            return true;
        }
    };

    static {
        // onTrimMemory (RUNNING_LOW and worse) closes the open packs; the next translation opens them again.
        com.example.voiceassistant.features.perf.MemoryGuard.register(level -> closeAll());
    }

    private Translators() {}

    /** Closes every open translator (a translation in progress then reports failure). */
    static synchronized void closeAll() {
        for (Translator t : CACHE.values()) {
            try {
                t.close();
            } catch (Exception e) {
                Log.w(TAG, "Closing translator failed", e);
            }
        }
        CACHE.clear();
    }

    /** Whether the language pack for {@code code} is already on the phone (English always is). */
    static void isDownloaded(String code, Downloaded callback) {
        if (TranslateLanguage.ENGLISH.equals(code)) {
            callback.onResult(true);
            return;
        }
        try {
            RemoteModelManager.getInstance().isModelDownloaded(new TranslateRemoteModel.Builder(code).build())
                    .addOnSuccessListener(ok -> callback.onResult(Boolean.TRUE.equals(ok)))
                    .addOnFailureListener(e -> callback.onResult(false));
        } catch (RuntimeException e) {
            // ML Kit not initialised or an unknown code: treat as "needs a download"; translate() reports failure.
            Log.w(TAG, "isModelDownloaded failed", e);
            callback.onResult(false);
        }
    }

    /** Downloads the pack if needed, then translates English {@code text} into {@code code}. */
    static void translate(String code, String text, Result callback) {
        Translator translator;
        try {
            translator = translator(code);
        } catch (RuntimeException e) {
            Log.w(TAG, "Translator unavailable for " + code, e);
            callback.onResult(null);
            return;
        }
        translator.downloadModelIfNeeded(new DownloadConditions.Builder().build())
                .addOnSuccessListener(unused -> translator.translate(text)
                        .addOnSuccessListener(callback::onResult)
                        .addOnFailureListener(e -> {
                            Log.w(TAG, "Translation failed", e);
                            callback.onResult(null);
                        }))
                .addOnFailureListener(e -> {
                    Log.w(TAG, "Language pack download failed", e);
                    callback.onResult(null);
                });
    }

    private static synchronized Translator translator(String code) {
        Translator t = CACHE.get(code);
        if (t == null) {
            t = Translation.getClient(new TranslatorOptions.Builder()
                    .setSourceLanguage(TranslateLanguage.ENGLISH).setTargetLanguage(code).build());
            CACHE.put(code, t);
        }
        return t;
    }
}
