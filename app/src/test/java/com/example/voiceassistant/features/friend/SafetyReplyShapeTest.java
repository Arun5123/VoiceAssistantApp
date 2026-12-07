package com.example.voiceassistant.features.friend;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.utils.SpeechProcessor;

import org.junit.Test;

import java.util.Random;

/**
 * Batch 12, decision 11 (NEEDS-guard 6): the protected safety set is exempt from verbosity trimming. In "speak simply"
 * mode every reply over 420 characters was cut at a full stop, so the crisis reply for clear, imminent risk with a close
 * person named (English 425 characters, Tamil 430+) lost its closing question ("Shall I bring up 1 4 4 1 6 on the dialer
 * for you?") while the flow still waited for a yes or no; the sentence splitter also turned the Sneha number's comma
 * into a full stop.
 */
public class SafetyReplyShapeTest {
    private static final String QUESTION_EN = "on the dialer for you?";
    private static final String QUESTION_TA = "டயலரில் திறக்கட்டுமா?";

    private static Line longest() {
        return Crisis.reply("Arun", "Amma", true, new Pick(new Random(1)));
    }

    @Test
    public void crisisReplyIsSpokenExactlyAsWrittenInSimpleMode() {
        Line l = longest();
        assertTrue("the reply asks about the dialer", l.en.endsWith(QUESTION_EN));
        assertEquals("a safety reply: no tone, no trimming", l.en, SpeechProcessor.shapeReply(l.en, true, true, false, s -> s + " Cheers!"));
        assertEquals(l.ta, SpeechProcessor.shapeReply(l.ta, true, true, true, s -> s));
    }

    @Test
    public void withoutTheExemptionSimpleModeDropsTheDialerQuestion() {
        // Pins why the exemption exists (run against the unfixed path: the ordinary reply shaping).
        Line l = longest();
        assertFalse(SpeechProcessor.shapeReply(l.en, false, true, false, s -> s).contains(QUESTION_EN));
        Line ta = Crisis.reply("Arun", "Amma", false, new Pick(new Random(1)));
        assertTrue(ta.ta.contains(QUESTION_TA));
        assertFalse(SpeechProcessor.shapeReply(ta.ta, false, true, true, s -> s).contains(QUESTION_TA));
    }

    @Test
    public void ordinaryRepliesStillGetToneAndSimpleMode() {
        assertEquals("hello. Cheers!", SpeechProcessor.shapeReply("hello.", false, false, false, s -> s + " Cheers!"));
        String simple = SpeechProcessor.shapeReply("The payment was debited immediately.", false, true, false, s -> s);
        assertTrue(simple, simple.contains("right away"));
    }
}
