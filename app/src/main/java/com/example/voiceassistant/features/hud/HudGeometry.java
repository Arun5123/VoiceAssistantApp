package com.example.voiceassistant.features.hud;

/**
 * Pure geometry of the HUD rings (no Android): radius as a fraction of the outer radius, arc segments, speeds, ticks, glyphs.
 * HudView draws exactly this, and the host-side preview renderer in the tests draws the same numbers.
 */
public final class HudGeometry {
    private HudGeometry() {}

    public static final int DASH = 0;
    public static final int ARC_CYAN = 1;
    public static final int ARC_PURPLE = 2;
    public static final int DOT = 3;

    public static final int CYAN = 0xFF2FE6FF;
    public static final int PURPLE = 0xFF8A5CFF;
    public static final int WHITE = 0xFFE8F4FF;
    public static final int NAVY = 0xFF050A16;

    public static final class Ring {
        public final int kind;
        /** Fraction of the outer radius. */
        public final float radius;
        /** Stroke width in dp. */
        public final float widthDp;
        /** Degrees per second at speed multiplier 1 (negative = counter-clockwise). */
        public final float speed;
        public final float startDeg;
        /** start, sweep pairs in degrees; empty for DASH and DOT rings. */
        public final float[] arcs;

        Ring(int kind, float radius, float widthDp, float speed, float startDeg, float[] arcs) {
            this.kind = kind;
            this.radius = radius;
            this.widthDp = widthDp;
            this.speed = speed;
            this.startDeg = startDeg;
            this.arcs = arcs;
        }
    }

    /** {@code count} arcs spread round the circle with a gap between them; sizes vary in a fixed, repeatable way. */
    public static float[] segments(int count, float gapDeg, float coverage) {
        if (count < 1) return new float[0];
        float slot = 360f / count;
        float[] out = new float[count * 2];
        float total = 0f;
        for (int i = 0; i < count; i++) {
            float w = 0.75f + 0.5f * ((i * 7 % 5) / 4f); // 0.75..1.25
            out[i * 2 + 1] = w;
            total += w;
        }
        float room = 360f - gapDeg * count;
        float used = room * coverage;
        float at = 0f;
        for (int i = 0; i < count; i++) {
            float sweep = used * out[i * 2 + 1] / total;
            out[i * 2] = at + (slot - sweep) / 2f;
            out[i * 2 + 1] = sweep;
            at += slot;
        }
        return out;
    }

    private static final Ring[] RINGS = {
            new Ring(DASH, 0.88f, 1.5f, 5f, 0f, new float[0]),
            new Ring(ARC_CYAN, 0.80f, 4f, -13f, 20f, segments(3, 38f, 0.8f)),
            new Ring(ARC_PURPLE, 0.70f, 5f, 19f, 70f, segments(4, 30f, 0.78f)),
            new Ring(DOT, 0.55f, 1.6f, -9f, 0f, new float[0]),
            new Ring(ARC_CYAN, 0.46f, 2.5f, 31f, 140f, segments(2, 70f, 0.7f)),
    };

    public static int ringCount() {
        return RINGS.length;
    }

    public static Ring ring(int i) {
        return RINGS[i];
    }

    /** Four compass ticks (degrees, 0 = top, clockwise) on the outer ring. */
    public static final float[] COMPASS = {0f, 90f, 180f, 270f};
    public static final int MINOR_TICKS = 36;

    /** Small decorative labels on the glyph ring: symbols, never numbers that could be mistaken for readings. */
    public static final String[] GLYPHS = {"<>", "//", "[]", "::"};
    public static final float GLYPH_RADIUS = 0.62f;

    /** Core sphere radius (fraction of outer) and the shell the particles drift in. */
    public static final float CORE = 0.22f;
    public static final float SHELL_MIN = 0.17f;
    public static final float SHELL_MAX = 0.27f;
    public static final float HAZE_MIN = 0.93f;
    public static final float HAZE_MAX = 1.08f;

    /** Angle of a ring after {@code phase} seconds of ring-time (phase already carries the speed multiplier). */
    public static float angle(Ring r, float phase) {
        float a = (r.startDeg + r.speed * phase) % 360f;
        return a < 0 ? a + 360f : a;
    }

    /** x of a point on a circle (0 = top, clockwise). */
    public static float px(float cx, float radius, float deg) {
        return cx + radius * (float) Math.sin(Math.toRadians(deg));
    }

    public static float py(float cy, float radius, float deg) {
        return cy - radius * (float) Math.cos(Math.toRadians(deg));
    }

    /** Linear blend of two ARGB colours; no allocation. */
    public static int lerp(int a, int b, float t) {
        if (t <= 0f) return a;
        if (t >= 1f) return b;
        int al = (int) (((a >>> 24) & 255) + (((b >>> 24) & 255) - ((a >>> 24) & 255)) * t);
        int r = (int) (((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int g = (int) (((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
        return (al << 24) | (r << 16) | (g << 8) | bl;
    }

    public static int withAlpha(int color, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (color & 0xFFFFFF);
    }
}
