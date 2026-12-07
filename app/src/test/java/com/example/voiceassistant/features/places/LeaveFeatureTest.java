package com.example.voiceassistant.features.places;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LeaveFeatureTest {
    private final LeaveFeature f = new LeaveFeature();

    @Test
    public void matchesTripQuestions() {
        assertTrue(f.matches("when should i leave"));
        assertTrue(f.matches("when should i leave for my meeting"));
        assertTrue(f.matches("when should i leave for the airport"));
        assertTrue(f.matches("what time should i leave for my dentist appointment"));
        assertTrue(f.matches("should i leave now"));
        assertTrue(f.matches("jarvis when do i need to leave to reach on time"));
        assertTrue(f.matches("when do i have to leave from office"));
    }

    @Test
    public void leavesOtherLeavingQuestionsAlone() {
        assertFalse(f.matches("when should i leave my job"));
        assertFalse(f.matches("do i need to leave a tip in america"));
        assertFalse(f.matches("how do i know when to leave a relationship"));
        assertFalse(f.matches("when to leave the baby alone"));
    }
}
