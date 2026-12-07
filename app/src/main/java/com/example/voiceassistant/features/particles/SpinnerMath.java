package com.example.voiceassistant.features.particles;

/** Geometry of the loading ring: comets of dots whose tails fade. Pure functions. */
public final class SpinnerMath {
    public static final int COMETS = 3;
    public static final int TAIL = 6;
    public static final float STEP = 0.16f; // radians between tail dots

    private SpinnerMath() {}

    /** Angle of tail dot {@code k} (0 = head) of comet {@code c} at t seconds. */
    public static float angle(int c, int k, float t) {
        return (float) (t * 4.2f + c * (2 * Math.PI / COMETS) - k * STEP);
    }

    /** Dot radius as a fraction of the max radius: head biggest. */
    public static float size(int k) {
        return 1f - 0.14f * k;
    }

    public static int alpha(int k) {
        return Math.max(30, 255 - k * 42);
    }
}
