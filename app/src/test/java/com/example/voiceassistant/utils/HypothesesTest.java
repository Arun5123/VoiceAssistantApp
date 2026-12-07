package com.example.voiceassistant.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class HypothesesTest {
    @Test
    public void wordDistanceCountsWholeWords() {
        assertEquals(0, Hypotheses.wordDistance("call ravi", "Call Ravi"));
        assertEquals(1, Hypotheses.wordDistance("cool ravi", "call ravi"));
        assertEquals(1, Hypotheses.wordDistance("star wars cast", "start wars cast"));
        assertEquals(2, Hypotheses.wordDistance("the weather", "call mother"));
        assertEquals(1, Hypotheses.wordDistance("message ravi", "message ravi now"));
        assertEquals(2, Hypotheses.wordDistance("", "call ravi"));
    }

    @Test
    public void lessCertainAlternativesAreLeftOut() {
        // Not reported: only trust an alternative when the best guess itself was unsure.
        assertTrue(Hypotheses.closeEnough(0f, 0f));
        assertTrue(Hypotheses.closeEnough(-1f, -1f));
        assertTrue(Hypotheses.closeEnough(0.6f, 0f));
        assertFalse(Hypotheses.closeEnough(0.92f, 0f));
        // Reported for both.
        assertTrue(Hypotheses.closeEnough(0.8f, 0.7f));
        assertFalse(Hypotheses.closeEnough(0.9f, 0.3f));
        assertTrue(Hypotheses.closeEnough(0.4f, 0.1f));
        assertEquals(0f, Hypotheses.score(null, 0), 0f);
        assertEquals(0.5f, Hypotheses.score(new float[]{0.5f}, 0), 0f);
        assertEquals(0f, Hypotheses.score(new float[]{0.5f}, 3), 0f);
    }
}
