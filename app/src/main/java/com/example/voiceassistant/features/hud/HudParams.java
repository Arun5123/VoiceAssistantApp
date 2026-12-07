package com.example.voiceassistant.features.hud;

import com.example.voiceassistant.features.listenviz.ListenState.S;

/** What each listening state looks like: pure numbers so they can be tested. */
public final class HudParams {
    /** Ring speed multiplier. */
    public final float speed;
    /** Core brightness 0..1 before the level and beat are added. */
    public final float glow;
    /** Colour saturation 0..1 (paused is nearly grey). */
    public final float sat;
    /** Idle shimmer height of the waveform. */
    public final float shimmer;
    /** True when a bright scanner arc sweeps round (thinking). */
    public final boolean scan;
    /** True when the core spins faster (thinking). */
    public final boolean spin;
    /** True when the core and wave follow the speech beat. */
    public final boolean beat;
    /** True when the level from the microphone drives the core and wave. */
    public final boolean useLevel;
    /** Red flash on the rings. */
    public final boolean error;
    /** Milliseconds between frames; 0 means a still picture (no frame loop). */
    public final int frameMs;

    private HudParams(float speed, float glow, float sat, float shimmer, boolean scan, boolean spin, boolean beat,
                      boolean useLevel, boolean error, int frameMs) {
        this.speed = speed;
        this.glow = glow;
        this.sat = sat;
        this.shimmer = shimmer;
        this.scan = scan;
        this.spin = spin;
        this.beat = beat;
        this.useLevel = useLevel;
        this.error = error;
        this.frameMs = frameMs;
    }

    private static final HudParams IDLE = new HudParams(0.6f, 0.45f, 1f, 0.05f, false, false, false, false, false, 40);
    private static final HudParams STANDBY = new HudParams(0.8f, 0.55f, 1f, 0.07f, false, false, false, false, false, 40);
    private static final HudParams LISTEN = new HudParams(2.2f, 0.7f, 1f, 0.06f, false, false, false, true, false, 16);
    private static final HudParams THINK = new HudParams(1.5f, 0.78f, 1f, 0.10f, true, true, false, false, false, 16);
    private static final HudParams SPEAK = new HudParams(1.3f, 0.65f, 1f, 0.05f, false, false, true, false, false, 16);
    private static final HudParams PAUSED = new HudParams(0f, 0.2f, 0.15f, 0.01f, false, false, false, false, false, 0);
    private static final HudParams ERROR = new HudParams(0.3f, 0.5f, 1f, 0.08f, false, false, false, false, true, 33);

    public static HudParams of(S s) {
        if (s == null) return IDLE;
        switch (s) {
            case WAKE_WORD_STANDBY: return STANDBY;
            case LISTENING: return LISTEN;
            case THINKING: return THINK;
            case SPEAKING: return SPEAK;
            case PAUSED: return PAUSED;
            case ERROR: return ERROR;
            default: return IDLE;
        }
    }

    /** A stand-in for the speech envelope while Jarvis talks (the TTS engine gives no audio level). */
    public static float beatAt(float t) {
        float a = 0.5f + 0.5f * (float) Math.sin(t * 11f);
        float b = 0.6f + 0.4f * (float) Math.sin(t * 3.1f + 1f);
        return a * b;
    }
}
