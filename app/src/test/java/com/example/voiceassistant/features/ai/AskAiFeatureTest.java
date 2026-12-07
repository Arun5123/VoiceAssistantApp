package com.example.voiceassistant.features.ai;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AskAiFeatureTest {
    private final AskAiFeature f = new AskAiFeature();

    @Test
    public void matchesAiRequests() {
        assertTrue(f.matches("ask the ai write a birthday wish for my sister"));
        assertTrue(f.matches("download the ai"));
        assertTrue(f.matches("install the offline ai model"));
        assertTrue(f.matches("set up on device ai"));
    }

    @Test
    public void leavesWebQuestionsAboutAiAlone() {
        assertFalse(f.matches("get me the latest news about ai"));
        assertFalse(f.matches("how to install chatgpt ai app"));
        assertFalse(f.matches("download the ai photo editor app"));
        assertFalse(f.matches("will i get a job in ai"));
    }
}
