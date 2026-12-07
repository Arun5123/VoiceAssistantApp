package com.example.voiceassistant.features.particles;

import com.example.voiceassistant.features.listenviz.ListenState.S;

/** What the mascot does in each ListenState. Constants only, so nothing is allocated per frame. */
public final class FaceBehaviour {
    public int color;          // ARGB of the key dots
    public float alpha;        // 0..1 overall brightness
    public float bob;          // up/down bob amplitude (unit space)
    public float drift;        // tiny random drift (unit space)
    public float eyeScale = 1f;// eyes grow around their centre
    public boolean blink = true;
    public boolean pulse;      // ear-pods / antenna and eyes follow the mic level
    public boolean halo;       // a little ring of dots circles over the head
    public boolean mouth;      // mouth bounces with speech
    public boolean sleepy;     // closed eyes, zzz
    public boolean lookUp;     // pupils glance up
    public boolean surprised;  // round "o" mouth
    public boolean shake;      // quick shake on entering the state
    public long frameDelayMs;  // minimum gap between frames (battery)

    private FaceBehaviour(int color, float alpha, float bob) {
        this.color = color;
        this.alpha = alpha;
        this.bob = bob;
        this.drift = 0.004f;
    }

    private static final FaceBehaviour IDLE = new FaceBehaviour(0xFF5CCFEA, 0.90f, 0.022f);
    private static final FaceBehaviour STANDBY = new FaceBehaviour(0xFF4DD0C4, 0.75f, 0.016f);
    private static final FaceBehaviour LISTEN = new FaceBehaviour(0xFF4FD8F5, 1.00f, 0.012f);
    private static final FaceBehaviour THINK = new FaceBehaviour(0xFF8FC4FF, 0.95f, 0.012f);
    private static final FaceBehaviour SPEAK = new FaceBehaviour(0xFF5EEAD0, 1.00f, 0.016f);
    private static final FaceBehaviour PAUSED = new FaceBehaviour(0xFF9FB8C8, 0.55f, 0.012f);
    private static final FaceBehaviour ERROR = new FaceBehaviour(0xFFFF8FA3, 1.00f, 0f);

    static {
        LISTEN.pulse = true;
        LISTEN.eyeScale = 1.12f;
        THINK.halo = true;
        THINK.lookUp = true;
        SPEAK.mouth = true;
        PAUSED.sleepy = true;
        PAUSED.blink = false;
        PAUSED.drift = 0f;
        PAUSED.frameDelayMs = 60L;
        ERROR.surprised = true;
        ERROR.shake = true;
        ERROR.eyeScale = 1.18f;
        ERROR.drift = 0f;
    }

    public static FaceBehaviour of(S s) {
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

    /** The mascot always has something gently moving (bob, blink, zzz), so it keeps asking for frames. */
    public boolean animated() {
        return true;
    }

    /** Mouth opening 0..1 for time t seconds while speaking: syllable-like envelope. */
    public static float mouthOpen(float t) {
        float a = 0.5f + 0.5f * (float) Math.sin(t * 11f);
        float b = 0.6f + 0.4f * (float) Math.sin(t * 3.1f + 1f);
        return a * b;
    }

    /** Eyelid openness 1 (open) .. 0 (shut) at time t: a quick blink every few seconds, sometimes a double one. */
    public static float blinkOpen(float t) {
        return Math.min(oneBlink(t, 3.9f, 0f), oneBlink(t, 5.3f, 1.9f));
    }

    private static float oneBlink(float t, float period, float offset) {
        float p = (t + offset) % period;
        if (p < 0f) p += period;
        if (p >= 0.18f) return 1f;
        return Math.abs(p / 0.09f - 1f);
    }
}
