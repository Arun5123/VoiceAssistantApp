package com.example.voiceassistant.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/**
 * Batch 12 wave-A review fixes for OutboundGuard: a short SMS (3 or 4 words) was stored under String.hashCode and checked
 * under List.hashCode, so it was never blocked.
 */
public class OutboundGuardFixTest {
    @Before
    @After
    public void clean() {
        OutboundGuard.resetForTest();
        Secrets.clearPrivate();
    }

    private static String enc(String s) {
        return com.example.voiceassistant.answers.Http.enc(s);
    }

    @Test
    public void aShortSmsIsBlockedWhenItsWholeTextIsSent() {
        OutboundGuard.noteSms("Meet at Ravi's house");
        assertEquals(OutboundGuard.SMS_TEXT, OutboundGuard.verdict("https://x.test/s?q=" + enc("meet at ravi's house")));
        OutboundGuard.noteSms("Reached Madurai, call later");
        assertEquals(OutboundGuard.SMS_TEXT, OutboundGuard.verdict("https://x.test/s?q=" + enc("reached madurai call later")));
        OutboundGuard.noteSms("call me back");
        assertEquals(OutboundGuard.SMS_TEXT, OutboundGuard.verdict("https://x.test/s?q=" + enc("Call me back")));
        assertNull(OutboundGuard.verdict("https://x.test/s?q=" + enc("meet at the station")));
    }
}
