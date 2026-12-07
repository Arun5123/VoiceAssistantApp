package com.example.voiceassistant.features.sms;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** The never-add-twice list (the SMS bill list moved to billcards' one bills answer in batch 17). Pure JVM. */
public class SmsBillsTest {
    private static SmsInsights.Message m(String sender, String body, long at) {
        return new SmsInsights.Message(sender, body, at);
    }

    @Test
    public void seenListDropsTheOldestNotEverything() {
        Set<String> seen = new HashSet<>();
        assertTrue(SmsInsights.addSeen(seen, "a", 1, 2));
        assertTrue(SmsInsights.addSeen(seen, "b", 2, 2));
        assertFalse(SmsInsights.addSeen(seen, "a", 5, 2));
        assertTrue(SmsInsights.addSeen(seen, "c", 3, 2));
        assertEquals(2, seen.size());
        assertFalse(SmsInsights.isSeen(seen, "a"));
        assertTrue(SmsInsights.isSeen(seen, "b"));
        assertTrue(SmsInsights.isSeen(seen, "c"));
        // Entries from older builds (no time) still count.
        assertTrue(SmsInsights.isSeen(new HashSet<>(Arrays.asList("AX-HDFCBK|123")), "AX-HDFCBK|123"));
    }
}
