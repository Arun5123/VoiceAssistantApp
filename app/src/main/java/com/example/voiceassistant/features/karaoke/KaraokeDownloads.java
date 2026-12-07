package com.example.voiceassistant.features.karaoke;

import android.content.Context;

import com.example.voiceassistant.features.api.Jarvis;

/** Runs the model download off the main thread (on the package's one worker in KaraokeJobs) and tells the owner the result. */
final class KaraokeDownloads {
    private static boolean running;

    private KaraokeDownloads() {
    }

    static void start(Context ctx) {
        synchronized (KaraokeDownloads.class) {
            if (running) return;
            running = true;
        }
        KaraokeJobs.submit(() -> {
            String why = "";
            try {
                why = ModelDownloader.download(ModelManifest.current(), KaraokeStore.modelDir(ctx));
            } catch (RuntimeException e) {
                why = "download failed";
            } finally {
                synchronized (KaraokeDownloads.class) {
                    running = false;
                }
            }
            Jarvis.announce(why.isEmpty() ? "The karaoke model is downloaded." : "The karaoke model download failed: " + why + ".");
        });
    }
}
