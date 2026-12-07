package com.example.voiceassistant.features.screen;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ScreenFeatureMatchTest {
    private final ScreenFeature f = new ScreenFeature();

    @Test
    public void matchesScreenRequests() {
        assertTrue(f.matches("read this screen"));
        assertTrue(f.matches("read the page to me"));
        assertTrue(f.matches("read this article aloud"));
        assertTrue(f.matches("read this message"));
        assertTrue(f.matches("what's on my screen"));
        assertTrue(f.matches("read it to me"));
        assertTrue(f.matches("summarize this page"));
        assertTrue(f.matches("summarise this"));
        assertTrue(f.matches("give me the gist of this article"));
        assertTrue(f.matches("summary of this"));
    }

    @Test
    public void leavesMessagesAndWebQuestionsAlone() {
        assertFalse(f.matches("read the message from ravi"));
        assertFalse(f.matches("read my message"));
        assertFalse(f.matches("read the article about cricket"));
        assertFalse(f.matches("read the post office timings"));
        assertFalse(f.matches("give me a summary of this week's news"));
        assertFalse(f.matches("summary of the match yesterday"));
    }
}
