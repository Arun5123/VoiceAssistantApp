package com.example.voiceassistant.features.callanswer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AnswerDiagTest {
    @Test
    public void lineRoundTripsThroughParse() {
        AnswerDiag d = new AnswerDiag();
        d.set("answered", true);
        d.set("speakerOn", false);
        d.set("volumeSet", true);
        d.set("ttsStarted", true);
        d.set("ttsDone", true);
        d.set("micHeard", true);
        d.setTextLen(12);
        d.set("ended", true);
        d.setTtsPath("comm");
        d.setHungUp(true);
        d.setElapsedMs(23_000);
        AnswerDiag p = AnswerDiag.parse(d.line());
        assertEquals(d.line(), p.line());
        assertEquals(AnswerDiag.State.FAIL, p.get("speakerOn"));
        assertEquals(12, p.textLen());
        assertTrue(p.hungUp());
    }

    @Test
    public void everythingOkSaysSo() {
        AnswerDiag d = new AnswerDiag();
        for (String s : AnswerDiag.ORDER) d.set(s, true);
        d.setTextLen(20);
        assertTrue(d.spoken(false).endsWith("Everything worked."));
        assertFalse(d.spoken(true).isEmpty());
    }

    @Test
    public void echoOnlyIsExplained() {
        AnswerDiag d = new AnswerDiag();
        for (String s : AnswerDiag.ORDER) d.set(s, true);
        d.set("micHeard", false);
        d.setEchoOnly(true);
        assertTrue(d.spoken(false).contains("own voice"));
    }
}
