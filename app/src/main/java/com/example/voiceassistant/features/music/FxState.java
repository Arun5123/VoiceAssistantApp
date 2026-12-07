package com.example.voiceassistant.features.music;

/**
 * Sound settings for Jarvis's music player (batch 18 contract). Plain value object, pure Java, immutable:
 * change it with the {@code with...} copies. Owner: the "engine" agent may add fields and JSON load/save,
 * but must keep these names and meanings.
 */
public final class FxState {
    public static final int VOCAL_NORMAL = 0;
    /** Instant centre-voice cancel (rough). */
    public static final int VOCAL_QUICK_KARAOKE = 1;
    /** On-device AI split; the voice-free copy is made once per song. */
    public static final int VOCAL_AI_KARAOKE = 2;

    public static final int REPEAT_OFF = 0;
    public static final int REPEAT_ALL = 1;
    public static final int REPEAT_ONE = 2;

    /** Preset name: "flat", "bass", "vocal", "treble", "tamil melody", "kuthu", "night", "custom". */
    public final String preset;
    /** Equalizer band levels in millibels, one per phone band; empty = flat. */
    public final int[] bandsMb;
    /** 0..1000. */
    public final int bass;
    /** 0..1000 (surround). */
    public final int virtualizer;
    /** Extra loudness in millibels, 0..1500. */
    public final int loudnessMb;
    /** Lifts the singer's frequencies on top of the preset. */
    public final boolean vocalBoost;
    /** Key change in semitones, -6..+6. */
    public final float pitchSemitones;
    /** Speed, 0.5..2.0. */
    public final float speed;
    public final int vocalMode;

    public FxState(String preset, int[] bandsMb, int bass, int virtualizer, int loudnessMb, boolean vocalBoost,
            float pitchSemitones, float speed, int vocalMode) {
        this.preset = preset == null ? "flat" : preset;
        this.bandsMb = bandsMb == null ? new int[0] : bandsMb.clone();
        this.bass = clamp(bass, 0, 1000);
        this.virtualizer = clamp(virtualizer, 0, 1000);
        this.loudnessMb = clamp(loudnessMb, 0, 1500);
        this.vocalBoost = vocalBoost;
        this.pitchSemitones = Math.max(-6f, Math.min(6f, pitchSemitones));
        this.speed = Math.max(0.5f, Math.min(2.0f, speed));
        this.vocalMode = vocalMode < VOCAL_NORMAL || vocalMode > VOCAL_AI_KARAOKE ? VOCAL_NORMAL : vocalMode;
    }

    public static FxState defaults() {
        return new FxState("flat", new int[0], 0, 0, 0, false, 0f, 1.0f, VOCAL_NORMAL);
    }

    public FxState withPreset(String p, int[] bands) {
        return new FxState(p, bands, bass, virtualizer, loudnessMb, vocalBoost, pitchSemitones, speed, vocalMode);
    }

    public FxState withBass(int v) {
        return new FxState(preset, bandsMb, v, virtualizer, loudnessMb, vocalBoost, pitchSemitones, speed, vocalMode);
    }

    public FxState withVirtualizer(int v) {
        return new FxState(preset, bandsMb, bass, v, loudnessMb, vocalBoost, pitchSemitones, speed, vocalMode);
    }

    public FxState withLoudness(int mb) {
        return new FxState(preset, bandsMb, bass, virtualizer, mb, vocalBoost, pitchSemitones, speed, vocalMode);
    }

    public FxState withVocalBoost(boolean on) {
        return new FxState(preset, bandsMb, bass, virtualizer, loudnessMb, on, pitchSemitones, speed, vocalMode);
    }

    public FxState withPitch(float semitones) {
        return new FxState(preset, bandsMb, bass, virtualizer, loudnessMb, vocalBoost, semitones, speed, vocalMode);
    }

    public FxState withSpeed(float s) {
        return new FxState(preset, bandsMb, bass, virtualizer, loudnessMb, vocalBoost, pitchSemitones, s, vocalMode);
    }

    public FxState withVocalMode(int m) {
        return new FxState(preset, bandsMb, bass, virtualizer, loudnessMb, vocalBoost, pitchSemitones, speed, m);
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
