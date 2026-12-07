package com.example.voiceassistant.features.hudkit;

/**
 * The HUD look shared by every screen: one palette and the small pure maths behind the frames, rings and wave.
 * Pure (no Android types), so it is tested on the JVM.
 */
public final class HudKit {
    private HudKit() {}

    public static final int CYAN = 0xFF2FE6FF;
    public static final int CYAN_DIM = 0xFF1F7E99;
    public static final int GREEN = 0xFF27E08A;
    public static final int RED = 0xFFFF4D5E;
    public static final int AMBER = 0xFFFFB547;
    public static final int PURPLE = 0xFF8A5CFF;

    public static final int BG_TOP = 0xFF07121F;
    public static final int BG_BOTTOM = 0xFF02060C;
    public static final int PANEL = 0xE60A1626;
    public static final int TEXT = 0xFFE8F6FF;
    public static final int TEXT_DIM = 0xFF8FA9BF;

    /** Frame interval in ms for the small animated pieces; 0 means draw one still frame. */
    public static final int STILL = 0;
    public static final int MS_BATTERY = 66;
    public static final int MS_CHARGING = 33;
    /** Fastest a HUD view may redraw (60 fps), only while charging. */
    public static final int MS_FAST = 16;

    public static int withAlpha(int color, int alpha) {
        int a = Math.max(0, Math.min(255, alpha));
        return (a << 24) | (color & 0x00FFFFFF);
    }

    /** Length of a corner bracket: a fifth of the short side, kept between {@code min} and {@code max}. */
    public static float bracket(float w, float h, float min, float max) {
        float s = Math.min(w, h) / 5f;
        if (s < min) s = min;
        if (s > max) s = max;
        return Math.min(s, Math.min(w, h) / 2f);
    }

    /**
     * How often the rings and the wave redraw. Still when the system asks for no motion, in battery saver,
     * or below 20% on battery; 15 fps on battery; 30 fps while charging.
     */
    public static int frameMs(boolean reducedMotion, boolean powerSave, boolean charging, int batteryPct) {
        if (reducedMotion || powerSave) return STILL;
        if (charging) return MS_CHARGING;
        if (batteryPct >= 0 && batteryPct < 20) return STILL;
        return MS_BATTERY;
    }

    /** As {@link #frameMs(boolean, boolean, boolean, int)}, and still while the screen is off. */
    public static int frameMs(boolean reducedMotion, boolean powerSave, boolean screenOn, boolean charging, int batteryPct) {
        if (!screenOn) return STILL;
        return frameMs(reducedMotion, powerSave, charging, batteryPct);
    }

    /**
     * Frame interval for a view whose own state wants {@code stateMs} (0 = still), under the power policy {@code policyMs} from
     * {@link #frameMs}. Still if either is still; while charging the view's own rate kept between 60 and 30 fps; on battery no
     * faster than 15 fps.
     */
    public static int paceMs(int policyMs, int stateMs) {
        if (policyMs <= STILL || stateMs <= STILL) return STILL;
        if (policyMs == MS_CHARGING) return Math.max(MS_FAST, Math.min(MS_CHARGING, stateMs));
        return Math.max(policyMs, stateMs);
    }

    /** Battery percent from the battery broadcast's level and scale; -1 when unknown. */
    public static int batteryPct(int level, int scale) {
        if (level < 0 || scale <= 0) return -1;
        return Math.max(0, Math.min(100, Math.round(level * 100f / scale)));
    }

    /** Text colour that reads on a solid fill of {@code accent}: dark on bright fills (cyan, amber), white on the rest. */
    public static int onAccent(int accent) {
        int r = (accent >> 16) & 0xFF;
        int g = (accent >> 8) & 0xFF;
        int b = accent & 0xFF;
        double lum = (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255.0;
        return lum > 0.6 ? 0xFF03101C : 0xFFFFFFFF;
    }

    /**
     * Height of the call wave at {@code x} (0..1 across the view) and time {@code t} (seconds), in -1..1.
     * The wave is decoration: Android gives an app no level for the call audio, so it only shows "talking" (live) or "quiet".
     */
    public static float wave(float x, float t, boolean live) {
        float cx = Math.max(0f, Math.min(1f, x));
        float envelope = (float) Math.sin(Math.PI * cx);
        if (!live) return 0.06f * envelope * (float) Math.sin(cx * 18f + t * 1.5f);
        double v = 0.55 * Math.sin(cx * 23.0 + t * 7.0)
                + 0.30 * Math.sin(cx * 57.0 - t * 11.0)
                + 0.15 * Math.sin(cx * 101.0 + t * 17.0);
        double pulse = 0.65 + 0.35 * Math.sin(t * 2.3 + cx * 3.0);
        float out = (float) (v * pulse * envelope);
        return Math.max(-1f, Math.min(1f, out));
    }

    /** Angle in degrees of a ring that turns {@code degPerSec} (negative = the other way), at {@code t} seconds. */
    public static float ringAngle(float degPerSec, float t) {
        float a = (degPerSec * t) % 360f;
        return a < 0 ? a + 360f : a;
    }
}
