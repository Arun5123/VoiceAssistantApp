package com.example.voiceassistant.features.missed;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MissedFeatureTest {
    private final MissedFeature f = new MissedFeature(new MissedFlowTest.FakeActions());

    @Test
    public void matchesCatchUpPhrases() {
        String[] yes = {"what did i miss", "what did i miss today", "what have i missed", "what ive missed",
                "catch me up", "hey jarvis catch me up", "anything i missed", "did i miss anything",
                "did i miss anything important", "fill me in", "what happened while i was away",
                "what did i miss while i was sleeping", "so what did i miss jarvis", "bring me up to speed"};
        for (String s : yes) assertTrue(s, f.matches(s));
    }

    @Test
    public void leavesOtherRequestsAlone() {
        String[] no = {"what did i miss in the match", "any missed calls", "who did i miss", "did i miss any calls",
                "call ravi", "catch up with ravi tomorrow", "read my notifications", "what is the weather",
                "remind me to catch up on email", "what did i miss in class yesterday"};
        for (String s : no) assertFalse(s, f.matches(s));
    }

    @Test
    public void overridesBuiltIns() {
        assertTrue(f.overridesBuiltIns());
    }
}
