package com.example.voiceassistant.features.meds;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.meds.MedsFakesTest.Clock;
import com.example.voiceassistant.features.meds.MedsFakesTest.MemoryRepo;
import com.example.voiceassistant.features.meds.MedsFakesTest.TestConversation;

import org.junit.Test;

public class MedsPromptTest {
    /** Records which action the answer led to. */
    private static final class Rec implements MedsPrompt.Actions {
        String what = "";
        @Override public void taken() { what = "taken"; }
        @Override public void later(int minutes) { what = "later " + minutes; }
        @Override public void skip() { what = "skip"; }
        @Override public void giveUp() { what = "giveUp"; }
    }

    private static String answer(boolean again, String... replies) {
        TestConversation c = new TestConversation();
        Rec r = new Rec();
        MedsPrompt.ask(c, "BP tablet", again, r);
        for (String s : replies) c.user(s);
        return r.what;
    }

    @Test
    public void asksAtMedicineTime() {
        TestConversation c = new TestConversation();
        MedsPrompt.ask(c, "BP tablet", false, new Rec());
        assertEquals("Time for your BP tablet. Have you taken it?", c.last());
        assertTrue(c.waiting());
    }

    @Test
    public void yesMarksTaken() {
        assertEquals("taken", answer(false, "yes"));
        assertEquals("taken", answer(false, "i took it"));
        assertEquals("taken", answer(false, "already taken"));
        assertEquals("taken", answer(false, "done"));
        assertEquals("taken", answer(true, "yeah just had it"));
    }

    @Test
    public void laterAsksAgain() {
        assertEquals("later 15", answer(false, "not yet"));
        assertEquals("later 15", answer(false, "no"));
        assertEquals("later 15", answer(false, "haven't taken it"));
        assertEquals("later 15", answer(false, "later"));
        assertEquals("later 30", answer(false, "remind me in 30 minutes"));
        assertEquals("later 60", answer(false, "after an hour"));
    }

    @Test
    public void secondNoLeavesNotification() {
        TestConversation c = new TestConversation();
        Rec r = new Rec();
        MedsPrompt.ask(c, "BP tablet", true, r);
        assertEquals("Just checking again: have you taken your BP tablet?", c.last());
        c.user("not yet");
        assertEquals("giveUp", r.what);
        assertTrue(c.last().contains("notifications"));
    }

    @Test
    public void skipToday() {
        assertEquals("skip", answer(false, "skip it today"));
        assertEquals("skip", answer(true, "not today"));
    }

    @Test
    public void unclearShortAnswerIsAskedAgainOnce() {
        TestConversation c = new TestConversation();
        Rec r = new Rec();
        MedsPrompt.ask(c, "BP tablet", false, r);
        assertTrue(c.user("hmm"));
        assertEquals("Sorry, I didn't get that. Have you taken your BP tablet?", c.last());
        assertTrue(c.user("yes"));
        assertEquals("taken", r.what);
    }

    @Test
    public void unrelatedReplyRunsAsCommand() {
        TestConversation c = new TestConversation();
        Rec r = new Rec();
        MedsPrompt.ask(c, "BP tablet", false, r);
        assertFalse(c.user("what is the weather in chennai today"));
        assertEquals("", r.what);
    }

    @Test
    public void newCommandsWithRemindOrAgainAreNotSnoozes() {
        // These used to snooze the tablet ("remind", "give me" and "again" matched anywhere).
        String[] commands = {"remind me to buy milk at 6", "give me the weather", "play that song again"};
        for (String s : commands) {
            TestConversation c = new TestConversation();
            Rec r = new Rec();
            MedsPrompt.ask(c, "BP tablet", false, r);
            assertFalse(s, c.user(s));
            assertEquals(s, "", r.what);
        }
        assertEquals("later 15", answer(false, "give me a few minutes"));
        assertEquals("later 15", answer(false, "remind me later"));
        assertEquals("later 15", answer(false, "ask me again"));
        assertEquals("later 10", answer(false, "give me 10 minutes"));
    }
}
