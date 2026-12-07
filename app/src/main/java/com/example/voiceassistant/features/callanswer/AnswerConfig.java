package com.example.voiceassistant.features.callanswer;

/** The owner's call-answering settings (immutable). Off by default; delay 8..40 seconds, 20 by default. */
public final class AnswerConfig {
    public static final int MIN_DELAY = 8;
    public static final int MAX_DELAY = 40;
    public static final int DEFAULT_DELAY = 20;

    public final boolean enabled;
    public final AnswerWho who;
    public final int delaySec;
    public final AnswerMode mode;
    /**
     * The owner explicitly chose voice answering for numbers not in contacts ("answer by voice when it's quiet", or Smart in
     * Settings > Calls). False by default (D1, batch 15): until voice answering passes a phone test, unknown numbers get the SMS route.
     */
    public final boolean voiceOk;

    public AnswerConfig(boolean enabled, AnswerWho who, int delaySec) {
        this(enabled, who, delaySec, AnswerMode.SMART);
    }

    public AnswerConfig(boolean enabled, AnswerWho who, int delaySec, AnswerMode mode) {
        this(enabled, who, delaySec, mode, false);
    }

    public AnswerConfig(boolean enabled, AnswerWho who, int delaySec, AnswerMode mode, boolean voiceOk) {
        this.mode = mode == null ? AnswerMode.SMART : mode;
        this.voiceOk = voiceOk;
        this.enabled = enabled;
        this.who = who == null ? AnswerWho.UNKNOWN_ONLY : who;
        this.delaySec = clamp(delaySec);
    }

    public static AnswerConfig defaults() {
        return new AnswerConfig(false, AnswerWho.UNKNOWN_ONLY, DEFAULT_DELAY);
    }

    public static int clamp(int sec) {
        if (sec <= 0) return DEFAULT_DELAY;
        return Math.max(MIN_DELAY, Math.min(MAX_DELAY, sec));
    }

    public AnswerConfig withEnabled(boolean on) {
        return new AnswerConfig(on, who, delaySec, mode, voiceOk);
    }

    public AnswerConfig withWho(AnswerWho w) {
        return new AnswerConfig(enabled, w, delaySec, mode, voiceOk);
    }

    public AnswerConfig withDelay(int sec) {
        return new AnswerConfig(enabled, who, sec, mode, voiceOk);
    }

    public AnswerConfig withMode(AnswerMode m) {
        return new AnswerConfig(enabled, who, delaySec, m, voiceOk);
    }

    public AnswerConfig withVoiceOk(boolean ok) {
        return new AnswerConfig(enabled, who, delaySec, mode, ok);
    }

    /** Voice answering is held for this caller: Smart mode, the owner never chose voice, and the number is not a saved contact. */
    public boolean voiceHeldFor(boolean savedContact) {
        return mode == AnswerMode.SMART && !voiceOk && !savedContact;
    }
}
