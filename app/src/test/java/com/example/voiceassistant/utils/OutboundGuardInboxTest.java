package com.example.voiceassistant.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.friend.Phone;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.Arrays;

/**
 * Batch 12 decision 2 (1): text that came from an SMS body stays on the phone also when the SMS was read back from the
 * inbox and never seen by the live receivers. The guard notes the recent inbox (hashes only), at most every 15 minutes,
 * started from the safety band on every command; without READ_SMS (or with no provider) nothing happens and nothing breaks.
 */
public class OutboundGuardInboxTest {
    @Before
    @After
    public void clean() {
        OutboundGuard.resetForTest();
    }

    @Test
    public void inboxBodiesAreKeptOutOfRequestsAndWebAnswers() {
        String q = "your parcel is held at customs pay the duty";
        assertNull(OutboundGuard.verdictForText(q));
        OutboundGuard.noteInboxBodies(Arrays.asList("Your parcel is held at customs. Pay the duty of Rs 49 at http://x.test", "ok", null));
        assertEquals(OutboundGuard.SMS_TEXT, OutboundGuard.verdictForText(q));
        assertEquals(OutboundGuard.SMS_TEXT, OutboundGuard.verdict("https://www.google.com/search?q=your+parcel+is+held+at+customs"));
        assertNull(OutboundGuard.verdictForText("what is customs duty on parcels"));
    }

    @Test
    public void theSweepRunsAtMostEveryFifteenMinutesAndNeverThrowsWithoutPermission() throws Exception {
        Phone p = new Phone();
        assertTrue("first sweep starts", OutboundGuard.sweepInbox(p.ctx));
        assertFalse("not again within 15 minutes", OutboundGuard.sweepInbox(p.ctx));
        assertFalse(OutboundGuard.sweepInbox(null));
        Thread.sleep(50); // the background read fails quietly on a context with no permission check or provider
        assertNull(OutboundGuard.verdictForText("set an alarm for six"));
    }
}
