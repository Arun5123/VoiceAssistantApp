package com.example.voiceassistant.features.wakeword;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;

public class WakeTrainingTest {
    @Test
    public void setsTheLevelBetweenVoiceAndNoise() {
        assertEquals(0.42f, WakeTraining.threshold(Arrays.asList(0.9f, 0.6f, 0.8f), 0.05f), 0.001f);
        assertEquals(0.5f, WakeTraining.threshold(Arrays.asList(0.7f, 0.65f, 0.75f), 0.4f), 0.001f); // noisy room
        assertEquals(WakeTraining.MAX, WakeTraining.threshold(Arrays.asList(0.99f, 0.98f, 0.99f), 0.0f), 0.001f);
        assertEquals(WakeTraining.MIN, WakeTraining.threshold(Arrays.asList(0.3f, 0.35f, 0.3f), 0.0f), 0.001f);
    }

    @Test
    public void asksAgainWhenTheVoiceWasntHeard() {
        assertTrue(WakeTraining.threshold(Arrays.asList(0.9f, 0.1f, 0.8f), 0.0f) < 0);
    }

    @Test
    public void matchesTheCommands() {
        WakeTrainingFeature f = new WakeTrainingFeature();
        assertTrue(f.matches("train my wake word"));
        assertTrue(f.matches("tune hey jarvis to my voice"));
        assertTrue(f.matches("reset my wake word"));
    }
}
