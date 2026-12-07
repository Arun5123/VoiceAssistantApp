package com.example.voiceassistant.features.voiceid;

import java.util.ArrayList;
import java.util.List;

/**
 * The arithmetic behind voice lock, free of Android so it can be unit-tested: comparing voice
 * prints (speaker embeddings) by cosine similarity, the owner's average voice print, and the accept
 * level picked from the owner's own enrolment phrases.
 *
 * <p>Scores are ResNet34 (WeSpeaker, VoxCeleb) cosine similarities: the same voice scored 0.9-0.97
 * on a few seconds of speech in tests; other people score lower (real people mostly below 0.5;
 * synthetic voices, which share a vocoder, 0.5-0.8).
 */
public final class VoiceMath {
    private VoiceMath() {}

    /** Accept level when the enrolment can't suggest one. */
    static final float DEFAULT_THRESHOLD = 0.60f;
    /** Never easier than this: other people would start getting in. */
    static final float MIN_THRESHOLD = 0.50f;
    /** Never stricter than this: the owner would be refused on a cold or in a noisy room. */
    static final float MAX_THRESHOLD = 0.80f;
    /** "Make voice lock stricter" can go up to this (others then rarely get in; the owner sometimes repeats). */
    static final float STRICTEST = 0.90f;
    /** One "stricter" / "less strict" step. */
    static final float STEP = 0.04f;
    /** Real-life clips (a 1-second "Hey Jarvis", the TV in the background) score lower than enrolment phrases. */
    static final float MARGIN = 0.12f;
    /** An enrolment phrase agreeing less than this with the others wasn't the same voice, or was mostly noise. */
    static final float MIN_AGREEMENT = 0.60f;
    /** Less speech than this gives a shakier voice print ("yes"), so the accept level drops a little. */
    static final float SHORT_SECONDS = 1.0f;
    static final float SHORT_ALLOWANCE = 0.04f;

    /** A unit-length copy (an all-zero vector stays zero). */
    public static float[] normalize(float[] v) {
        double sum = 0;
        for (float x : v) sum += x * (double) x;
        float[] out = new float[v.length];
        if (sum <= 0) return out;
        double inv = 1.0 / Math.sqrt(sum);
        for (int i = 0; i < v.length; i++) out[i] = (float) (v[i] * inv);
        return out;
    }

    /** Cosine similarity in [-1, 1]; 0 when the lengths differ or a vector is all zeros. */
    public static float cosine(float[] a, float[] b) {
        if (a == null || b == null || a.length != b.length || a.length == 0) return 0f;
        double dot = 0;
        double na = 0;
        double nb = 0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * (double) b[i];
            na += a[i] * (double) a[i];
            nb += b[i] * (double) b[i];
        }
        if (na <= 0 || nb <= 0) return 0f;
        return (float) (dot / Math.sqrt(na * nb));
    }

    /** The average voice print: the mean of the unit-length prints, made unit length again. */
    public static float[] mean(List<float[]> prints) {
        if (prints.isEmpty()) return new float[0];
        float[] sum = new float[prints.get(0).length];
        for (float[] p : prints) {
            float[] u = normalize(p);
            for (int i = 0; i < sum.length && i < u.length; i++) sum[i] += u[i];
        }
        return normalize(sum);
    }

    /** How well each print agrees with the average of the others (leave one out); 1 for a single print. */
    static float[] agreement(List<float[]> prints) {
        float[] out = new float[prints.size()];
        if (prints.size() < 2) {
            java.util.Arrays.fill(out, 1f);
            return out;
        }
        for (int i = 0; i < prints.size(); i++) {
            List<float[]> others = new ArrayList<>(prints);
            others.remove(i);
            out[i] = cosine(prints.get(i), mean(others));
        }
        return out;
    }

    /** The phrase agreeing least with the others when it's below {@link #MIN_AGREEMENT}; -1 when all agree. */
    static int outlier(List<float[]> prints) {
        float[] a = agreement(prints);
        int worst = -1;
        for (int i = 0; i < a.length; i++) {
            if (a[i] < MIN_AGREEMENT && (worst < 0 || a[i] < a[worst])) worst = i;
        }
        return worst;
    }

    /** The owner's accept level: {@link #MARGIN} below their weakest enrolment phrase, within [MIN, MAX]. */
    static float threshold(List<float[]> prints) {
        if (prints.size() < 2) return DEFAULT_THRESHOLD;
        float weakest = Float.MAX_VALUE;
        for (float a : agreement(prints)) weakest = Math.min(weakest, a);
        return clamp(weakest - MARGIN, MIN_THRESHOLD, MAX_THRESHOLD);
    }

    /** The accept level one step stricter ({@code stricter}) or looser, within [MIN_THRESHOLD, STRICTEST]. */
    static float adjusted(float threshold, boolean stricter) {
        return clamp(threshold + (stricter ? STEP : -STEP), MIN_THRESHOLD, STRICTEST);
    }

    /** The score a clip needs: a little lower when it holds under a second of speech ("yes"). */
    static float required(float threshold, float speechSeconds) {
        if (speechSeconds >= SHORT_SECONDS) return threshold;
        return Math.max(MIN_THRESHOLD - SHORT_ALLOWANCE, threshold - SHORT_ALLOWANCE);
    }

    /** The closest single enrolment phrase (logged next to the score against the average). */
    static float best(float[] print, List<float[]> prints) {
        float best = -1f;
        for (float[] p : prints) best = Math.max(best, cosine(print, p));
        return best;
    }

    static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
