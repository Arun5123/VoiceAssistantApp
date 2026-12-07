package com.example.voiceassistant.features.particles;

/** Drops the fraction of dots drawn when frames run slow; recovers slowly when they are fast again. */
public final class FrameBudget {
    public static final float SLOW_MS = 20f;
    static final float MIN = 0.4f;
    private float fraction = 1f;
    private int slow;
    private int fast;

    public float fraction() {
        return fraction;
    }

    /** Report the time one frame took to update and draw. */
    public void record(float ms) {
        if (ms > SLOW_MS) {
            fast = 0;
            if (++slow >= 5) {
                slow = 0;
                fraction = Math.max(MIN, fraction * 0.8f);
            }
        } else {
            slow = 0;
            if (ms < SLOW_MS * 0.6f && ++fast >= 120) {
                fast = 0;
                fraction = Math.min(1f, fraction * 1.1f);
            }
        }
    }
}
