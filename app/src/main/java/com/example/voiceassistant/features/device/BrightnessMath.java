package com.example.voiceassistant.features.device;

/**
 * Converts between the brightness slider percent the user sees and the 0-255
 * Settings.System.SCREEN_BRIGHTNESS value. Android's slider is not linear: it uses the HLG gamma
 * curve (BrightnessUtils in SystemUI), so "50 percent" must land where the slider's middle is,
 * not on 128 (which looks almost full).
 */
public final class BrightnessMath {
    private BrightnessMath() {}

    public static final int MIN_LEVEL = 1;   // 0 turns the backlight fully off on some panels
    public static final int MAX_LEVEL = 255;
    /** How far "increase/decrease brightness" moves the slider. */
    public static final int STEP_PERCENT = 20;

    private static final double R = 0.5;
    private static final double A = 0.17883277;
    private static final double B = 0.28466892;
    private static final double C = 0.55991073;

    /** Slider percent (0-100) -> brightness level (1-255). */
    public static int levelForPercent(int percent) {
        double gamma = clamp(percent, 0, 100) / 100.0;
        double linear = gamma <= R ? (gamma / R) * (gamma / R) : Math.exp((gamma - C) / A) + B;
        linear = Math.min(1.0, linear / 12.0);
        return (int) Math.round(MIN_LEVEL + linear * (MAX_LEVEL - MIN_LEVEL));
    }

    /** Brightness level (0-255) -> slider percent (0-100). */
    public static int percentForLevel(int level) {
        double linear = (clamp(level, MIN_LEVEL, MAX_LEVEL) - MIN_LEVEL) / (double) (MAX_LEVEL - MIN_LEVEL);
        double scaled = linear * 12.0;
        double gamma = scaled <= 1.0 ? R * Math.sqrt(scaled) : A * Math.log(scaled - B) + C;
        return (int) Math.round(clamp(gamma, 0, 1) * 100);
    }

    /** New slider percent after one step up (+1) or down (-1), kept within 0-100. */
    public static int step(int currentPercent, int direction) {
        int next = currentPercent + direction * STEP_PERCENT;
        // Snap to a round number so repeated steps read nicely: 47 -> 60 rather than 67.
        next = (int) Math.round(next / 10.0) * 10;
        return clamp(next, 0, 100);
    }

    static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
