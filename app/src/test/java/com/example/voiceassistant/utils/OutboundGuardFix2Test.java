package com.example.voiceassistant.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.answers.Http;
import com.example.voiceassistant.features.friend.Phone;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/**
 * Batch 12 wave-A review fixes (new APIs): the SMS hashes survive a process restart; words are checked before any address is
 * made of them (the web answer and the "search Google" offer); a blocked request is not retried or counted twice; the report
 * does not claim that nothing left the phone while speech may go to Google's online recogniser.
 */
public class OutboundGuardFix2Test {
    @Before
    @After
    public void clean() {
        OutboundGuard.resetForTest();
        Secrets.clearPrivate();
    }

    private static String enc(String s) {
        return Http.enc(s);
    }

    @Test
    public void smsHashesSurviveAProcessRestart() {
        Phone p = new Phone();
        OutboundGuard.attach(p.ctx);
        OutboundGuard.noteSms("Dear customer, your account XX1234 is debited with Rs 5000 on 14-11-2026 at Amazon");
        OutboundGuard.noteSms("Meet at Ravi's house");
        String stored = p.ctx.getSharedPreferences("outbound_guard", 0).getString("sms", "");
        assertFalse("hashes only, never the text", stored.contains("ravi") || stored.contains("amazon") || stored.isEmpty());
        OutboundGuard.restartForTest();
        assertNull("memory is empty after the restart", OutboundGuard.verdict("https://x.test/s?q=" + enc("meet at ravi's house")));
        OutboundGuard.attach(p.ctx);
        assertEquals(OutboundGuard.SMS_TEXT, OutboundGuard.verdict("https://x.test/s?q=" + enc("meet at ravi's house")));
        assertEquals(OutboundGuard.SMS_TEXT, OutboundGuard.verdict("https://x.test/s?q=" + enc("your account XX1234 is debited with Rs 5000")));
        // "clear the outbound report" clears the counts, not the protection
        OutboundGuard.resetCounts();
        OutboundGuard.restartForTest();
        OutboundGuard.attach(p.ctx);
        assertEquals(OutboundGuard.SMS_TEXT, OutboundGuard.verdict("https://x.test/s?q=" + enc("meet at ravi's house")));
    }

    @Test
    public void smsReceivedBeforeAttachIsStoredOnAttach() {
        OutboundGuard.noteSms("Meet at Ravi's house");
        Phone p = new Phone();
        OutboundGuard.attach(p.ctx);
        OutboundGuard.restartForTest();
        OutboundGuard.attach(p.ctx);
        assertEquals(OutboundGuard.SMS_TEXT, OutboundGuard.verdictForText("meet at ravi's house"));
    }

    @Test
    public void wordsAreCheckedBeforeAnyAddressIsMadeOfThem() {
        Secrets.addPrivate("+91 98765 43210");
        Secrets.addPrivate("me@example.com");
        assertEquals(OutboundGuard.PRIVATE, OutboundGuard.verdictForText("who owns 98765 43210"));
        assertEquals(OutboundGuard.PRIVATE, OutboundGuard.verdictForText("is me@example.com hacked"));
        assertEquals(OutboundGuard.SECRET, OutboundGuard.verdictForText("my cvv is 123"));
        OutboundGuard.noteSms("Dear customer, your account XX1234 is debited with Rs 5000 on 14-11-2026 at Amazon");
        assertEquals(OutboundGuard.SMS_TEXT, OutboundGuard.verdictForText("what does your account XX1234 is debited with Rs 5000 mean"));
        assertNull(OutboundGuard.verdictForText("who won the match yesterday"));
        assertNull(OutboundGuard.verdictForText(null));
        assertTrue(OutboundGuard.keptLine(false).contains("kept it on the phone"));
        assertTrue(OutboundGuard.keptLine(true).matches(".*[\\u0B80-\\u0BFF].*"));
    }

    @Test
    public void aBlockedRequestIsNotRetriedOrCountedTwice() {
        Secrets.addPrivate("me@example.com");
        OutboundGuard.resetCounts();
        long t0 = System.currentTimeMillis();
        assertNull(Http.get("https://x.test/s?q=" + enc("is me@example.com hacked")));
        assertEquals("one question, one block", 1, OutboundGuard.blockedCount());
        assertTrue("no 600 ms retry", System.currentTimeMillis() - t0 < 500);
    }

    @Test
    public void reportNamesOnlineSpeechHonestly() {
        OutboundGuard.resetCounts();
        assertFalse(OutboundGuard.report(false).contains("Nothing has left your phone"));
        OutboundGuard.noteOnlineSpeech();
        OutboundGuard.noteOnlineSpeech();
        String r = OutboundGuard.report(false);
        assertTrue(r, r.contains("Google's online recogniser 2 times"));
        assertTrue(OutboundGuard.report(true).contains("2 முறை"));
    }
}
