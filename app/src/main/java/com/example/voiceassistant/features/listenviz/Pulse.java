package com.example.voiceassistant.features.listenviz;

/** Maps the recogniser's RMS (about -2 to 10 dB) to a 0..1 pulse with fast attack and slow decay. */
public final class Pulse {
    public static final float MIN_DB = -2f;
    public static final float MAX_DB = 10f;
    static final float ATTACK = 0.6f;
    static final float DECAY = 0.15f;

    private Pulse() {}

    public static float fromDb(float db) {
        if (Float.isNaN(db)) return 0f;
        float v = (db - MIN_DB) / (MAX_DB - MIN_DB);
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }

    public static float smooth(float previous, float target) {
        float k = target > previous ? ATTACK : DECAY;
        return previous + (target - previous) * k;
    }

    /** Orb radius as a fraction of its base size: 0.78 at silence up to 1.0 at full level. */
    public static float scale(float level) {
        float l = level < 0f ? 0f : (level > 1f ? 1f : level);
        return 0.78f + 0.22f * l;
    }
}
