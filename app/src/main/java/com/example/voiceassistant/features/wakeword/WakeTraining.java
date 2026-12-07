package com.example.voiceassistant.features.wakeword;

import java.util.List;

/** Picks the personal trigger level from training scores: below the owner's voice, above the room's noise. */
final class WakeTraining {
    private WakeTraining() {}

    static final float MIN = 0.3f;
    static final float MAX = 0.6f;

    /**
     * 70% of the weakest "Hey Jarvis", but at least 0.1 above the loudest noise and within
     * [0.3, 0.6]. -1 when the voice was never clearly heard (try again closer to the phone).
     */
    static float threshold(List<Float> voice, float noise) {
        float weakest = Float.MAX_VALUE;
        for (float v : voice) weakest = Math.min(weakest, v);
        if (voice.isEmpty() || weakest < 0.2f) return -1f;
        float t = Math.max(weakest * 0.7f, noise + 0.1f);
        return Math.max(MIN, Math.min(MAX, t));
    }
}
