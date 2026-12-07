package com.example.voiceassistant.features.karaoke;

/** Holder for the registered {@link StemEngine}; none until the AI library is added. */
public final class KaraokeEngines {
    private KaraokeEngines() {
    }

    private static volatile StemEngine engine;

    public static void set(StemEngine e) {
        engine = e;
    }

    public static StemEngine get() {
        return engine;
    }
}
