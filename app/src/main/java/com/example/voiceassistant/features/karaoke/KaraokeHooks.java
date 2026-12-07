package com.example.voiceassistant.features.karaoke;

/** App-start hook body: installs the source resolver (cheap, in-process listener, Kind MAIN). */
public final class KaraokeHooks {
    private KaraokeHooks() {
    }

    public static void onAppStart() {
        KaraokeResolver.install();
    }
}
