package com.example.voiceassistant.features.geo;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Answers to "Shall I replace it?" / "Shall I open the settings?" vs new commands said instead. */
public class GeoShortReplyTest {
    @Test
    public void shortAnswersCount() {
        assertTrue(GeoFlows.shortReply("keep it", "keep"));
        assertTrue(GeoFlows.shortReply("yes replace it", "replace"));
        assertTrue(GeoFlows.shortReply("Open it", "open"));
    }

    @Test
    public void newCommandsDoNot() {
        assertFalse(GeoFlows.shortReply("open youtube", "open"));
        assertFalse(GeoFlows.shortReply("keep a note that the gate code is 1234", "keep"));
        assertFalse(GeoFlows.shortReply("reopen", "open"));
        assertFalse(GeoFlows.shortReply("what is the exchange rate today", "change"));
        assertFalse(GeoFlows.shortReply(null, "keep"));
    }
}
