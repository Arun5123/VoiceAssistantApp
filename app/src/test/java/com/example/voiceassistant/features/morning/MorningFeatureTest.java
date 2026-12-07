package com.example.voiceassistant.features.morning;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Which phrases the morning feature takes, and only before noon for the greeting. */
public class MorningFeatureTest {
    @Test
    public void goodMorningOnlyInTheMorning() {
        assertTrue(MorningFeature.matches("good morning", 7));
        assertTrue(MorningFeature.matches("good morning jarvis", 9));
        assertTrue(MorningFeature.matches("hey good morning", 11));
        assertFalse(MorningFeature.matches("good morning", 14));
        assertFalse(MorningFeature.matches("good morning", 2));
    }

    @Test
    public void leavesOtherMorningPhrasesAlone() {
        assertFalse(MorningFeature.matches("good morning what's the weather", 8));
        assertFalse(MorningFeature.matches("morning brief", 8));
        assertFalse(MorningFeature.matches("translate good morning to hindi", 8));
        assertFalse(MorningFeature.matches("send good morning to ravi", 8));
        assertFalse(MorningFeature.matches("wake me up in the morning", 8));
        assertFalse(MorningFeature.matches("stop the alarm", 8));
    }

    @Test
    public void toggles() {
        assertTrue(MorningFeature.matches("stop the morning check-in", 15));
        assertTrue(MorningFeature.matches("stop the morning check in", 15));
        assertTrue(MorningFeature.matches("turn on morning greetings", 20));
        assertEquals(Boolean.FALSE, MorningFeature.toggle("stop the morning check in"));
        assertEquals(Boolean.FALSE, MorningFeature.toggle("no more morning checkins"));
        assertEquals(Boolean.FALSE, MorningFeature.toggle("turn off the morning greeting"));
        assertEquals(Boolean.TRUE, MorningFeature.toggle("start the morning check-in"));
        assertEquals(Boolean.TRUE, MorningFeature.toggle("resume morning check ins"));
        assertNull(MorningFeature.toggle("good morning"));
    }
}
