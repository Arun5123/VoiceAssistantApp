package com.example.voiceassistant.features.missed;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The batch-9 phrasings: "what happened while I was driving / in the meeting / asleep". */
public class MissedAwayPhrasesTest {
    private final MissedFeature f = new MissedFeature(new MissedFlowTest.FakeActions());

    @Test
    public void matchesAwayQuestions() {
        String[] yes = {"what happened while i was driving", "what happened while i was in the meeting",
                "what happened while i was asleep", "what did i miss while i was driving",
                "what did i miss while i was in a meeting", "what did i miss when i was napping",
                "what came in while i was in class", "what happened while i was having a nap",
                "what did i miss while i was on a call", "what happened when i was at the gym"};
        for (String s : yes) assertTrue(s, f.matches(s));
    }

    @Test
    public void leavesOthersAlone() {
        String[] no = {"who messaged me while i was driving", "what happened in the meeting", "what happened yesterday",
                "what did i miss in class yesterday", "what happened while i was in london", "i'm driving"};
        for (String s : no) assertFalse(s, f.matches(s));
    }
}
