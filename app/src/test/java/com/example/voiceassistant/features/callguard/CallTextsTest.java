package com.example.voiceassistant.features.callguard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** R7 (D7): every text Jarvis sends for a call says an automated assistant is writing. */
public class CallTextsTest {

    @Test
    public void theNoteGoesAfterTheOwnersWords() {
        assertEquals("I'm in a meeting. " + CallTexts.NOTE, CallTexts.withNote("I'm in a meeting."));
        assertEquals("I'm in a meeting. " + CallTexts.NOTE, CallTexts.withNote("  I'm in a meeting.  "));
        assertTrue(CallTexts.withNote("I'm in a meeting").contains("automated assistant"));
    }

    @Test
    public void theWhoIsThisTextSaysItToo() {
        assertEquals(CallGuard.WHO_IS_THIS + " " + CallTexts.NOTE, CallTexts.withNote(CallGuard.WHO_IS_THIS));
    }

    @Test
    public void noWordsMeansTheNoteAloneAndNeverTwice() {
        assertEquals(CallTexts.NOTE, CallTexts.withNote(null));
        assertEquals(CallTexts.NOTE, CallTexts.withNote("   "));
        String once = CallTexts.withNote("busy");
        assertEquals(once, CallTexts.withNote(once));
    }
}
