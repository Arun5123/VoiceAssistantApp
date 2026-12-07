package com.example.voiceassistant.features.wakegate;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Random;

/**
 * Synthetic 16 kHz test audio for the wake-gate tests: noise floors, a fan, and a speech-like "Hey Jarvis" (three voiced
 * syllables). Named *Test so the kit compiles it; its own tests check the levels are what the other tests ask for.
 */
public class SynthAudioTest {
    static final int RATE = 16_000;

    @Test
    public void levelsAreAsAsked() {
        float[] lv = new float[2];
        short[] n = pcm(noise(1, -50, 1));
        EnergyGate.levels(n, 0, 1280, lv);
        assertEquals(-50, lv[0], 1.5);
        short[] w = pcm(word(-30, 2));
        float best = -200;
        for (int k = 0; k + 1280 <= w.length; k += 1280) {
            EnergyGate.levels(w, k, 1280, lv);
            best = Math.max(best, lv[0]);
        }
        assertEquals(-30, best, 1.0);
        short[] f = pcm(fan(2, -40, 3));
        EnergyGate.levels(f, 8000, 1280, lv);
        assertEquals(-40, lv[0], 3.0);
    }

    static double amp(double db) {
        return 32768.0 * Math.pow(10, db / 20.0);
    }

    /** White noise at an RMS of {@code db} dBFS. */
    static double[] noise(double seconds, double db, long seed) {
        Random r = new Random(seed);
        double[] x = new double[(int) (seconds * RATE)];
        double a = amp(db);
        for (int i = 0; i < x.length; i++) x[i] = r.nextGaussian() * a;
        return x;
    }

    /** Low-passed (rumbly) steady noise like a fan or AC, at an RMS of about {@code db} dBFS. */
    static double[] fan(double seconds, double db, long seed) {
        Random r = new Random(seed);
        double[] x = new double[(int) (seconds * RATE)];
        double y = 0;
        double sumSq = 0;
        for (int i = 0; i < x.length; i++) {
            y = 0.9 * y + 0.1 * r.nextGaussian();
            x[i] = y + 0.3 * Math.sin(2 * Math.PI * 100 * i / RATE) * 0.2; // a little motor hum
            sumSq += x[i] * x[i];
        }
        double rms = Math.sqrt(sumSq / Math.max(1, x.length));
        double k = amp(db) / rms;
        for (int i = 0; i < x.length; i++) x[i] *= k;
        return x;
    }

    /**
     * A speech-like "Hey Jarvis", about 0.8 s: three voiced syllables (harmonics of a gliding pitch) with soft onsets and
     * short gaps, the loudest syllable at an RMS of {@code db} dBFS. The "h" onset is a quiet breathy start.
     */
    static double[] word(double db, long seed) {
        Random r = new Random(seed);
        double[][] syl = {{0.00, 0.22, 0.7}, {0.30, 0.55, 1.0}, {0.60, 0.82, 0.6}}; // start, end, relative level
        int n = (int) (0.85 * RATE);
        double[] x = new double[n];
        double phase = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) RATE;
            double f0 = 150 - 30 * t;
            phase += 2 * Math.PI * f0 / RATE;
            double env = 0;
            for (double[] s : syl) {
                if (t < s[0] || t > s[1]) continue;
                double u = (t - s[0]) / (s[1] - s[0]);
                env = Math.max(env, s[2] * Math.sin(Math.PI * Math.min(1, u * 1.2))); // soft rise, faster fall
            }
            double v = 0;
            for (int h = 1; h <= 12; h++) v += Math.sin(h * phase) / h;
            double breath = t < 0.05 ? r.nextGaussian() * 0.3 * (t / 0.05) : 0; // the "h"
            x[i] = env * v + breath;
        }
        // Scale so the loudest 20 ms has the asked RMS.
        double best = 0;
        for (int s = 0; s + 320 <= n; s += 320) {
            double e = 0;
            for (int i = s; i < s + 320; i++) e += x[i] * x[i];
            best = Math.max(best, Math.sqrt(e / 320));
        }
        double k = amp(db) / best;
        for (int i = 0; i < n; i++) x[i] *= k;
        return x;
    }

    static double[] concat(double[]... parts) {
        int n = 0;
        for (double[] p : parts) n += p.length;
        double[] x = new double[n];
        int at = 0;
        for (double[] p : parts) {
            System.arraycopy(p, 0, x, at, p.length);
            at += p.length;
        }
        return x;
    }

    /** Adds {@code src} into {@code dst} at {@code seconds}. */
    static double[] mix(double[] dst, double[] src, double seconds) {
        int at = (int) (seconds * RATE);
        for (int i = 0; i < src.length && at + i < dst.length; i++) dst[at + i] += src[i];
        return dst;
    }

    static short[] pcm(double[] x) {
        short[] s = new short[x.length];
        for (int i = 0; i < x.length; i++) s[i] = (short) Math.max(-32768, Math.min(32767, Math.round(x[i])));
        return s;
    }

    static double seconds(double[] x) {
        return x.length / (double) RATE;
    }
}
