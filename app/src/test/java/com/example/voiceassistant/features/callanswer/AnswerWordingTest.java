package com.example.voiceassistant.features.callanswer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AnswerWordingTest {
    @Test
    public void everyWhoModeReadsNaturally() {
        assertEquals("anyone calls", AnswerWho.EVERYONE.trigger(false));
        assertEquals("anyone except your favourites calls", AnswerWho.EXCEPT_FAVOURITES.trigger(false));
        assertEquals("someone who isn't in your contacts calls", AnswerWho.UNKNOWN_ONLY.trigger(false));
        for (AnswerWho w : AnswerWho.values()) {
            assertFalse(w.trigger(false).contains("call call"));
            assertFalse(w.trigger(true).isEmpty());
        }
    }

    @Test
    public void textBackMatchesTheOwnersWording() {
        // Batch 15 (S4, R7): changed deliberately from "I'm Arun's personal assistant" / "The owner can't take your call".
        assertEquals("Hi, this is Arun's automated assistant. Arun can't take your call right now. Please reply with your message and I'll pass it on.",
                AnswerText.textBack("Arun", false));
        assertTrue(AnswerText.textBack("", false).contains("The person you called can't take your call"));
        assertEquals("Please send your message to this number by SMS, and I'll pass it on. Thank you, goodbye.", AnswerText.closingSms("", false));
        assertFalse(AnswerText.reasonWords("voiceHeldUntilTested", false).isEmpty());
        assertTrue(AnswerText.textBack("Arun", true).contains("Arun"));
        assertFalse(AnswerText.textBack("Arun", false).contains("{"));
    }

    @Test
    public void smsClosingAndReasonWords() {
        assertEquals("Please send your message to Arun by SMS, and I'll pass it on. Thank you, goodbye.", AnswerText.closingSms("Arun", false));
        for (String why : new String[]{"alwaysText", "silentMode", "dnd", "ownerSilenced", "ownerNear", "noise", "headset", "speakerUnconfirmed", "smart"}) {
            assertFalse(why, AnswerText.reasonWords(why, false).isEmpty());
            assertFalse(why, AnswerText.reasonWords(why, true).isEmpty());
        }
    }

    @Test
    public void diagnosticsSayWhichRouteWasChosenAndWhy() {
        AnswerDiag d = new AnswerDiag();
        d.note("route", "text");
        d.note("reason", "noise");
        d.note("noise", "-28dB");
        d.note("sms", "ok");
        String line = d.line();
        assertTrue(line, line.contains("route=text reason=noise noise=-28dB sms=ok"));
        String spoken = AnswerDiag.parse(line).spoken(false);
        assertTrue(spoken, spoken.contains("too noisy"));
        assertTrue(spoken, spoken.contains("texted"));
    }

    @Test
    public void modeKeysRoundTrip() {
        assertEquals(AnswerMode.SMART, AnswerMode.fromKey(""));
        assertEquals(AnswerMode.ALWAYS_TEXT, AnswerMode.fromKey("text"));
        AnswerConfig c = AnswerConfig.defaults().withMode(AnswerMode.ALWAYS_TEXT).withDelay(15);
        assertEquals(AnswerMode.ALWAYS_TEXT, c.mode);
        assertEquals(15, c.delaySec);
        assertEquals(AnswerMode.ALWAYS_TEXT, c.withEnabled(true).withWho(AnswerWho.EVERYONE).mode);
    }

    @Test
    public void loudnessRms() {
        short[] s = {1000, -1000, 1000, -1000};
        assertEquals(1000.0, Loudness.rms(s, 4), 0.001);
        assertEquals(0.0, Loudness.rms(s, 0), 0.0);
    }
}
