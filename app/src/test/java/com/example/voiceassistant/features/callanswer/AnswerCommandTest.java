package com.example.voiceassistant.features.callanswer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class AnswerCommandTest {
    private static AnswerCommand.Kind kind(String s) {
        AnswerCommand.Parsed p = AnswerCommand.parse(s);
        assertNotNull(s, p);
        return p.kind;
    }

    @Test
    public void onOffStatus() {
        assertEquals(AnswerCommand.Kind.ON, kind("turn on call answering"));
        assertEquals(AnswerCommand.Kind.ON, kind("Hey Jarvis, enable call answering"));
        assertEquals(AnswerCommand.Kind.ON, kind("start answering calls"));
        assertEquals(AnswerCommand.Kind.OFF, kind("stop answering calls"));
        assertEquals(AnswerCommand.Kind.OFF, kind("turn off call answering"));
        assertEquals(AnswerCommand.Kind.OFF, kind("don't answer my calls"));
        assertEquals(AnswerCommand.Kind.STATUS, kind("is call answering on"));
    }

    @Test
    public void whoAndDelay() {
        AnswerCommand.Parsed p = AnswerCommand.parse("answer unknown calls for me after 20 seconds");
        assertEquals(AnswerCommand.Kind.SET, p.kind);
        assertEquals(AnswerWho.UNKNOWN_ONLY, p.who);
        assertEquals(20, p.delaySec);
        p = AnswerCommand.parse("answer everyone except favourites");
        assertEquals(AnswerWho.EXCEPT_FAVOURITES, p.who);
        p = AnswerCommand.parse("answer all calls after fifteen seconds");
        assertEquals(AnswerWho.EVERYONE, p.who);
        assertEquals(15, p.delaySec);
        p = AnswerCommand.parse("answer my calls after 30 seconds");
        assertNull(p.who);
        assertEquals(30, p.delaySec);
        p = AnswerCommand.parse("wait 12 seconds before answering calls");
        assertEquals(12, p.delaySec);
    }

    @Test
    public void pleaseAskingIsExplainedNotSwitchedOn() {
        assertEquals(AnswerCommand.Kind.EXPLAIN, kind("can you answer calls for me"));
        // Jarvis strips "can you" upstream: the bare forms must only explain, never switch on (owner's phone, 2026-12-01).
        assertEquals(AnswerCommand.Kind.EXPLAIN, kind("answer calls for me"));
        assertEquals(AnswerCommand.Kind.EXPLAIN, kind("answer my calls"));
        assertEquals(AnswerCommand.Kind.EXPLAIN, kind("answer all my calls for me"));
        assertEquals(AnswerCommand.Kind.ON, kind("turn on call answering"));
        assertEquals(AnswerCommand.Kind.EXPLAIN, kind("will you pick up my calls"));
    }

    @Test
    public void reportsAndReadBack() {
        assertEquals(AnswerCommand.Kind.LAST_DIAG, kind("how did the last answered call go"));
        assertEquals(AnswerCommand.Kind.LAST_DIAG, kind("did call answering work"));
        assertEquals(AnswerCommand.Kind.LAST_SAID, kind("what did the last caller say"));
        assertEquals(AnswerCommand.Kind.LAST_SAID, kind("what did the caller say"));
    }

    @Test
    public void neighbouringPhrasesAreNotTaken() {
        String[] no = {"answer the call", "answer", "take calls again", "decline calls till 5", "stop declining", "turn on call screening",
                "that was spam", "what did Ravi say on the call", "read my call notes", "ask the caller who it is", "answer my question",
                "how did the match go", "is the light on", "pick up milk", "turn on the torch", "call answering machine", "stop asking after calls"};
        for (String s : no) assertNull(s, AnswerCommand.parse(s));
    }

    @Test
    public void numberWords() {
        assertEquals(20, AnswerCommand.seconds("twenty"));
        assertEquals(25, AnswerCommand.seconds("twenty five"));
        assertEquals(0, AnswerCommand.seconds("a while"));
        assertEquals(12, AnswerCommand.seconds("12"));
    }

    @Test
    public void textModeAndSmartModePhrases() {
        assertEquals(AnswerCommand.Kind.TEXT_ALWAYS, AnswerCommand.parse("always text instead of answering").kind);
        assertEquals(AnswerCommand.Kind.TEXT_ALWAYS, AnswerCommand.parse("text instead of answering calls").kind);
        assertEquals(AnswerCommand.Kind.TEXT_ALWAYS, AnswerCommand.parse("never speak on calls, always text").kind);
        assertEquals(AnswerCommand.Kind.SMART, AnswerCommand.parse("answer by voice when it's quiet").kind);
        assertEquals(AnswerCommand.Kind.SMART, AnswerCommand.parse("answer calls by voice when its quiet").kind);
        assertNull(AnswerCommand.parse("always text Ravi"));
    }

    @Test
    public void voiceOnAndOffPhrases() {
        assertEquals(AnswerCommand.Kind.SMART, AnswerCommand.parse("turn on voice call answering").kind);
        assertEquals(AnswerCommand.Kind.SMART, AnswerCommand.parse("turn on answering calls by voice").kind);
        assertEquals(AnswerCommand.Kind.VOICE_OFF, AnswerCommand.parse("stop answering by voice").kind);
        assertEquals(AnswerCommand.Kind.VOICE_OFF, AnswerCommand.parse("don't answer unknown calls by voice").kind);
        assertEquals(AnswerCommand.Kind.VOICE_OFF, AnswerCommand.parse("turn off voice call answering").kind);
        assertEquals(AnswerCommand.Kind.OFF, AnswerCommand.parse("stop answering calls").kind);
        assertEquals(AnswerCommand.Kind.ON, AnswerCommand.parse("turn on call answering").kind);
    }
}
