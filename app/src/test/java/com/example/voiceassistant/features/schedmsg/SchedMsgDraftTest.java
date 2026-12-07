package com.example.voiceassistant.features.schedmsg;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SchedMsgDraftTest {
    @Test
    public void about() {
        assertEquals("Hi Ravi, just a gentle reminder about the payment. Thanks!",
                SchedMsgDraft.draft(SchedMsgCommand.Content.ABOUT, "the payment", "Ravi Kumar", false));
        assertEquals("Hi Ravi, just a gentle reminder about your appointment. Thanks!",
                SchedMsgDraft.draft(SchedMsgCommand.Content.ABOUT, "his appointment", "Ravi", false));
    }

    @Test
    public void followUpAndTasks() {
        assertEquals("Hi Ravi, just following up on the document. Any update?",
                SchedMsgDraft.draft(SchedMsgCommand.Content.TO, "follow up on the document", "Ravi", false));
        assertEquals("Hi Ravi, just a reminder to send your bill. Thanks!",
                SchedMsgDraft.draft(SchedMsgCommand.Content.TO, "send his bill", "Ravi", false));
        assertTrue(SchedMsgDraft.draft(SchedMsgCommand.Content.TO, "wish him happy birthday", "Ravi", false).startsWith("Happy birthday, Ravi!"));
    }

    @Test
    public void say() {
        assertEquals("Good morning, Amma!", SchedMsgDraft.draft(SchedMsgCommand.Content.SAY, "good morning", "Amma", false));
        assertEquals("I'll be late.", SchedMsgDraft.draft(SchedMsgCommand.Content.SAY, "i'll be late", "Priya", false));
        assertEquals("நான் வர தாமதமாகும்.", SchedMsgDraft.draft(SchedMsgCommand.Content.SAY, "நான் வர தாமதமாகும்", "Amma", false));
    }

    @Test
    public void pronouns() {
        assertEquals("you are coming", SchedMsgDraft.toYou("he is coming"));
        assertEquals("call your mother", SchedMsgDraft.toYou("call her mother"));
        assertEquals("thank you", SchedMsgDraft.toYou("thank him"));
    }
}
