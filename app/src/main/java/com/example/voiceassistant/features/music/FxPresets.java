package com.example.voiceassistant.features.music;

import java.util.Locale;

/**
 * Equalizer presets as a pure table: a preset is a gain curve at five reference frequencies, and
 * {@link #levels} turns it into millibel levels for any number of bands (log-frequency interpolation).
 * Also the pitch factor for PlaybackParams.
 */
public final class FxPresets {
    private FxPresets() {}

    public static final String[] NAMES = {"flat", "bass", "vocal", "treble", "tamil melody", "kuthu", "night", "custom"};

    /** Reference frequencies (Hz) the curves below are defined at. */
    static final double[] REF_HZ = {60, 230, 910, 3600, 14000};

    /** Gains in millibels at {@link #REF_HZ}. */
    private static final int[][] CURVES = {
        {0, 0, 0, 0, 0},                 // flat
        {600, 400, 0, 0, 0},             // bass
        {-200, 0, 300, 400, 100},        // vocal
        {0, 0, 0, 400, 600},             // treble
        {200, 100, 300, 200, 300},       // tamil melody: warm, clear voice, soft sparkle
        {700, 300, -100, 200, 300},      // kuthu: punchy low end and bright top
        {-300, 0, 200, 0, -400},         // night: gentle, no harsh highs
    };

    /** The preset name for a spoken or typed phrase, or null. "tamil" and "normal" are accepted. */
    public static String canonical(String spoken) {
        if (spoken == null) return null;
        String s = spoken.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+", " ");
        s = s.replaceAll("^(?:the |a )", "").replaceAll(" (?:preset|mode|equalizer|equaliser|setting)$", "");
        switch (s) {
            case "flat":
            case "normal":
            case "off":
            case "default":
            case "none":
                return "flat";
            case "bass":
            case "bass boost":
            case "bass booster":
            case "heavy bass":
                return "bass";
            case "vocal":
            case "vocals":
            case "voice":
                return "vocal";
            case "treble":
            case "treble boost":
                return "treble";
            case "tamil melody":
            case "tamil":
            case "melody":
            case "tamil melodies":
                return "tamil melody";
            case "kuthu":
            case "kuthu song":
            case "dance":
                return "kuthu";
            case "night":
            case "night mode":
            case "late night":
                return "night";
            case "custom":
                return "custom";
            default:
                return null;
        }
    }

    /**
     * Band levels in millibels for the phone's bands.
     * @param preset a name from {@link #NAMES}; unknown or custom = flat
     * @param vocalBoost adds a smooth lift around 1-4 kHz
     */
    public static int[] levels(String preset, int[] centersHz, int minMb, int maxMb, boolean vocalBoost) {
        int n = centersHz == null ? 0 : centersHz.length;
        int[] out = new int[n];
        int[] curve = curve(preset);
        for (int i = 0; i < n; i++) {
            double v = interpolate(curve, centersHz[i]);
            if (vocalBoost) v += vocalLift(centersHz[i]);
            out[i] = (int) Math.max(minMb, Math.min(maxMb, Math.round(v)));
        }
        return out;
    }

    /** Extra millibels at a frequency for "vocal boost": about +400 at 1-4 kHz, fading out either side. */
    static double vocalLift(double hz) {
        if (hz <= 0) return 0;
        double lo = Math.log(1000), hi = Math.log(4000), x = Math.log(hz);
        if (x >= lo && x <= hi) return 400;
        double d = x < lo ? lo - x : x - hi;
        double span = Math.log(2.5); // fades to nothing 2.5x outside the range
        return d >= span ? 0 : 400 * (1 - d / span);
    }

    private static int[] curve(String preset) {
        for (int i = 0; i < CURVES.length; i++) {
            if (NAMES[i].equals(preset)) return CURVES[i];
        }
        return CURVES[0];
    }

    private static double interpolate(int[] curve, double hz) {
        if (hz <= REF_HZ[0]) return curve[0];
        if (hz >= REF_HZ[REF_HZ.length - 1]) return curve[curve.length - 1];
        for (int i = 0; i < REF_HZ.length - 1; i++) {
            if (hz <= REF_HZ[i + 1]) {
                double t = (Math.log(hz) - Math.log(REF_HZ[i])) / (Math.log(REF_HZ[i + 1]) - Math.log(REF_HZ[i]));
                return curve[i] + t * (curve[i + 1] - curve[i]);
            }
        }
        return curve[curve.length - 1];
    }

    /** PlaybackParams pitch for a key change: 2^(semitones/12). */
    public static float pitchFactor(float semitones) {
        return (float) Math.pow(2.0, semitones / 12.0);
    }

    /** A custom or preset band list resolved for the phone: custom keeps the saved levels (padded or cut to fit). */
    public static int[] resolve(FxState fx, int[] centersHz, int minMb, int maxMb) {
        int n = centersHz == null ? 0 : centersHz.length;
        if (!"custom".equals(fx.preset)) return levels(fx.preset, centersHz, minMb, maxMb, fx.vocalBoost);
        int[] out = new int[n];
        for (int i = 0; i < n; i++) {
            int v = i < fx.bandsMb.length ? fx.bandsMb[i] : 0;
            if (fx.vocalBoost) v += (int) Math.round(vocalLift(centersHz[i]));
            out[i] = Math.max(minMb, Math.min(maxMb, v));
        }
        return out;
    }
}
