package com.example.voiceassistant.assist;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** A request said right after "How are you doing today?" must run, not be taken as the answer. */
public class GreetingReplyTest {
    @Test
    public void questionsAndCommandsAreRequests() {
        for (String s : new String[]{"who am I", "what time is it", "call Amma", "open WhatsApp", "is it going to rain",
                "remind me at 5", "Hey Jarvis what's the weather"}) {
            assertTrue(s, SmallTalk.looksLikeRequest(s));
        }
    }

    @Test
    public void answersAreNotRequests() {
        for (String s : new String[]{"fine", "not bad", "meh", "so so", "how about you", "what about you?", "okay"}) {
            assertFalse(s, SmallTalk.looksLikeRequest(s));
        }
    }
}
