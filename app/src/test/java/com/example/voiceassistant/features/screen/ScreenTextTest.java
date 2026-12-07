package com.example.voiceassistant.features.screen;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;

public class ScreenTextTest {
    @Test
    public void dropsButtonsAndJoinsSentences() {
        String joined = ScreenText.join(Arrays.asList("Home", "Share", "Chennai gets heavy rain this week",
                "Schools stay closed on Monday.", "Like"));
        assertEquals("Chennai gets heavy rain this week. Schools stay closed on Monday.", joined);
    }

    @Test
    public void summaryKeepsTheMainSentences() {
        String text = "Heavy rain lashed Chennai on Friday, flooding several roads. Traffic was slow across the city. "
                + "The weather office says heavy rain will continue in Chennai until Monday. Schools in Chennai will stay closed "
                + "because of the rain. A cricket match was also played in Mumbai. Fans enjoyed the cricket.";
        String s = ScreenText.summary(text, 2);
        assertTrue(s, s.contains("Chennai"));
        assertFalse(s, s.contains("cricket"));
    }
}
