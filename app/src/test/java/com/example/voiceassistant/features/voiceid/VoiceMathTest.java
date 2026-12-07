package com.example.voiceassistant.features.voiceid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

public class VoiceMathTest {
    private static final int DIM = 512;

    /** A random unit "voice". */
    private static float[] voice(Random r) {
        float[] v = new float[DIM];
        for (int i = 0; i < DIM; i++) v[i] = (float) r.nextGaussian();
        return VoiceMath.normalize(v);
    }

    /** The same voice in a different recording: the voice plus noise of the given strength. */
    private static float[] recording(float[] voice, double noise, Random r) {
        float[] v = new float[DIM];
        double scale = noise / Math.sqrt(DIM);
        for (int i = 0; i < DIM; i++) v[i] = (float) (voice[i] + r.nextGaussian() * scale);
        return v;
    }

    @Test
    public void cosineBasics() {
        assertEquals(1f, VoiceMath.cosine(new float[]{1, 2, 3}, new float[]{2, 4, 6}), 1e-6f);
        assertEquals(0f, VoiceMath.cosine(new float[]{1, 0}, new float[]{0, 5}), 1e-6f);
        assertEquals(-1f, VoiceMath.cosine(new float[]{1, 1}, new float[]{-1, -1}), 1e-6f);
        assertEquals(0f, VoiceMath.cosine(new float[]{1, 1}, new float[]{1, 1, 1}), 0f); // different models
        assertEquals(0f, VoiceMath.cosine(new float[]{0, 0}, new float[]{1, 1}), 0f);
        assertEquals(0f, VoiceMath.cosine(null, new float[]{1}), 0f);
    }

    @Test
    public void normalizeAndMean() {
        float[] n = VoiceMath.normalize(new float[]{3, 4});
        assertEquals(0.6f, n[0], 1e-6f);
        assertEquals(0.8f, n[1], 1e-6f);
        assertTrue(Arrays.equals(new float[]{0, 0}, VoiceMath.normalize(new float[]{0, 0})));
        // The mean weighs each print equally whatever its length.
        float[] m = VoiceMath.mean(Arrays.asList(new float[]{10, 0}, new float[]{0, 0.1f}));
        assertEquals(Math.sqrt(0.5), m[0], 1e-6);
        assertEquals(Math.sqrt(0.5), m[1], 1e-6);
        assertEquals(0, VoiceMath.mean(new ArrayList<>()).length);
    }

    @Test
    public void consistentEnrolmentGivesACappedThreshold() {
        Random r = new Random(1);
        float[] owner = voice(r);
        List<float[]> prints = new ArrayList<>();
        for (int i = 0; i < 4; i++) prints.add(recording(owner, 0.2, r)); // very alike (~0.97)
        for (float a : VoiceMath.agreement(prints)) assertTrue(a > 0.95f);
        assertEquals(-1, VoiceMath.outlier(prints));
        assertEquals(VoiceMath.MAX_THRESHOLD, VoiceMath.threshold(prints), 1e-6f);
    }

    @Test
    public void thresholdSitsBelowTheWeakestPhrase() {
        Random r = new Random(2);
        float[] owner = voice(r);
        List<float[]> prints = new ArrayList<>();
        for (int i = 0; i < 4; i++) prints.add(recording(owner, 1.0, r)); // a real voice: ~0.6-0.7
        float weakest = 1f;
        for (float a : VoiceMath.agreement(prints)) weakest = Math.min(weakest, a);
        float t = VoiceMath.threshold(prints);
        assertEquals(VoiceMath.clamp(weakest - VoiceMath.MARGIN, VoiceMath.MIN_THRESHOLD, VoiceMath.MAX_THRESHOLD), t, 1e-6f);
        assertTrue(t >= VoiceMath.MIN_THRESHOLD && t <= VoiceMath.MAX_THRESHOLD);
        // Another recording of the owner passes; other people don't.
        float[] mean = VoiceMath.mean(prints);
        assertTrue(VoiceMath.cosine(recording(owner, 1.0, r), mean) >= t);
        for (int i = 0; i < 20; i++) assertTrue(VoiceMath.cosine(recording(voice(r), 1.0, r), mean) < VoiceMath.MIN_THRESHOLD);
    }

    @Test
    public void noisyEnrolmentNeverGoesBelowTheFloor() {
        Random r = new Random(3);
        float[] owner = voice(r);
        List<float[]> prints = new ArrayList<>();
        for (int i = 0; i < 4; i++) prints.add(recording(owner, 1.6, r)); // ~0.4 agreement
        assertEquals(VoiceMath.MIN_THRESHOLD, VoiceMath.threshold(prints), 1e-6f);
        assertEquals(VoiceMath.DEFAULT_THRESHOLD, VoiceMath.threshold(prints.subList(0, 1)), 0f);
    }

    @Test
    public void findsThePhraseSaidBySomeoneElse() {
        Random r = new Random(4);
        float[] owner = voice(r);
        List<float[]> prints = new ArrayList<>();
        for (int i = 0; i < 4; i++) prints.add(recording(owner, 0.8, r));
        prints.set(2, recording(voice(r), 0.8, r)); // a visitor spoke the third sentence
        assertEquals(2, VoiceMath.outlier(prints));
    }

    @Test
    public void shortSpeechNeedsALittleLess() {
        assertEquals(0.65f, VoiceMath.required(0.65f, 2.0f), 0f);
        assertEquals(0.65f, VoiceMath.required(0.65f, VoiceMath.SHORT_SECONDS), 0f);
        assertEquals(0.61f, VoiceMath.required(0.65f, 0.6f), 1e-6f);
        // never below the floor minus the allowance
        assertEquals(VoiceMath.MIN_THRESHOLD - VoiceMath.SHORT_ALLOWANCE, VoiceMath.required(VoiceMath.MIN_THRESHOLD, 0.4f), 1e-6f);
    }

    @Test
    public void stricterAndLooserStayInRange() {
        assertEquals(0.70f, VoiceMath.adjusted(0.66f, true), 1e-6f);
        assertEquals(0.62f, VoiceMath.adjusted(0.66f, false), 1e-6f);
        assertEquals(VoiceMath.STRICTEST, VoiceMath.adjusted(VoiceMath.STRICTEST - 0.01f, true), 1e-6f);
        assertEquals(VoiceMath.MIN_THRESHOLD, VoiceMath.adjusted(VoiceMath.MIN_THRESHOLD, false), 1e-6f);
    }

    @Test
    public void bestIsTheClosestPhrase() {
        List<float[]> prints = Arrays.asList(new float[]{1, 0}, new float[]{0, 1});
        assertEquals(1f, VoiceMath.best(new float[]{0, 3}, prints), 1e-6f);
    }
}
