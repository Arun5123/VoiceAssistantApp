package com.example.voiceassistant.features.callanswer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LoudnessTest {
    @Test
    public void levelIsMeanAbsolute() {
        assertEquals(0, Loudness.level(new short[]{0, 0, 0}, 3));
        assertEquals(1000, Loudness.level(new short[]{1000, -1000, 1000, -1000}, 4));
        assertEquals(0, Loudness.level(null, 4));
    }

    @Test
    public void speechNeedsSeveralLoudChunks() {
        assertTrue(Loudness.heardSpeech(new int[]{100, 1500, 2000, 1800, 50}, 900, 3));
        assertFalse(Loudness.heardSpeech(new int[]{100, 1500, 80, 60}, 900, 3));
        assertFalse(Loudness.heardSpeech(new int[]{}, 900, 3));
    }
}
