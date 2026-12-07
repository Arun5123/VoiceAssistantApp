package com.example.voiceassistant.features.voicetone;

/** The tone presets: multipliers on top of the user's own speed and pitch settings. */
public enum VoiceTone {
    NORMAL("normal", "Normal", "சாதாரண", 1.00f, 1.00f),
    DEEP("deep", "Deep", "ஆழமான", 0.78f, 0.95f),
    CALM("calm", "Calm", "அமைதியான", 0.95f, 0.85f),
    CHEERFUL("cheerful", "Cheerful", "மகிழ்ச்சியான", 1.15f, 1.08f),
    SOFT("soft", "Soft", "மென்மையான", 1.05f, 0.88f),
    FAST("fast", "Fast", "வேகமான", 1.00f, 1.30f);

    public final String key;
    public final String english;
    public final String tamil;
    public final float pitch;
    public final float rate;

    VoiceTone(String key, String english, String tamil, float pitch, float rate) {
        this.key = key;
        this.english = english;
        this.tamil = tamil;
        this.pitch = pitch;
        this.rate = rate;
    }

    public static VoiceTone fromKey(String key) {
        if (key != null) {
            for (VoiceTone t : values()) if (t.key.equals(key)) return t;
        }
        return NORMAL;
    }

    /** Effective pitch: the user's own pitch times the preset times a gender shift, kept in the engine's range. */
    public static float effectivePitch(float userPitch, VoiceTone tone, float genderShift) {
        return clamp(userPitch * tone.pitch * genderShift);
    }

    /** Effective speed: the user's own speed times the preset. "Say that again slowly" then slows this again. */
    public static float effectiveRate(float userRate, VoiceTone tone) {
        return clamp(userRate * tone.rate);
    }

    private static float clamp(float v) {
        return Math.max(0.5f, Math.min(2.0f, v));
    }
}
