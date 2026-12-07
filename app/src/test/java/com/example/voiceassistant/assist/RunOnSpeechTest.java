package com.example.voiceassistant.assist;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Spoken messages come without punctuation; two sentences must not run together. */
public class RunOnSpeechTest {
    @Test
    public void splitsAQuestionFromTheNextSentence() {
        assertEquals("What are you doing this evening? I am coming late.",
                TextPolisher.correct("um what you are doing today evening i am coming late na"));
        assertEquals("Reached the office safely. I will call you at lunch.",
                TextPolisher.correct("reached the office safely i will call you at lunch"));
    }

    @Test
    public void keepsJoinedClausesTogether() {
        assertEquals("I think I am late.", TextPolisher.correct("i think i am late"));
        assertEquals("Call me when you are free because I have news.",
                TextPolisher.correct("call me when you are free because i have news"));
        assertEquals("Sorry I am late.", TextPolisher.correct("sorry i am late"));
    }
}
