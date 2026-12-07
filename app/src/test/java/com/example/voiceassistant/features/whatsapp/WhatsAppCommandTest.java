package com.example.voiceassistant.features.whatsapp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** What the user can say to start the round-up and inside it. */
public class WhatsAppCommandTest {

    @Test
    public void startPhrases() {
        String[] yes = {"analyse my whatsapp messages", "analyze my whatsapp messages", "summarise my whatsapp messages",
                "sort my whatsapp messages", "group my whatsapp messages", "organise my whatsapp messages",
                "go through my whatsapp messages", "what's on whatsapp", "any important whatsapp messages",
                "who messaged me on whatsapp", "summarize my whatsapp business messages", "whatsapp summary",
                "go through my whats app messages", "analyse my whatsapp notifications"};
        for (String s : yes) assertTrue(s, WhatsAppCommand.matches(s));
    }

    @Test
    public void leavesOtherFeaturesAlone() {
        String[] no = {"read my whatsapp messages", "read my whatsapp notifications", "send a whatsapp message to ravi",
                "open whatsapp", "read my whatsapp chat with ravi", "what did ravi say on whatsapp", "whatsapp message to amma",
                "how much time on whatsapp today", "any new notifications on whatsapp", "call ravi on whatsapp"};
        for (String s : no) assertFalse(s, WhatsAppCommand.matches(s));
    }

    @Test
    public void whichApp() {
        assertEquals(WhatsAppCommand.Apps.BUSINESS, WhatsAppCommand.apps("summarise my whatsapp business messages"));
        assertEquals(WhatsAppCommand.Apps.ALL, WhatsAppCommand.apps("summarise my whatsapp messages"));
    }

    @Test
    public void answers() {
        assertTrue(WhatsAppCommand.isSkip("skip"));
        assertTrue(WhatsAppCommand.isSkip("next"));
        assertTrue(WhatsAppCommand.isStop("stop"));
        assertTrue(WhatsAppCommand.wantsPromotions("read the promotions"));
        assertEquals(1, WhatsAppCommand.pick("two", 3));
        assertEquals(0, WhatsAppCommand.pick("the first one", 3));
        assertEquals(2, WhatsAppCommand.pick("last", 3));
        assertEquals(-1, WhatsAppCommand.pick("I'll be there at 8", 3));
        assertEquals("I'll be there at 8", WhatsAppCommand.dictated("say I'll be there at 8", "Ravi"));
        assertEquals("I'm coming", WhatsAppCommand.dictated("tell Ravi I'm coming", "Ravi"));
        assertNull(WhatsAppCommand.dictated("yes send it", "Ravi"));
        assertNull(WhatsAppCommand.dictated("yes send it to him", "Ravi"));
        assertNull(WhatsAppCommand.dictated("send it to Ravi", "Ravi"));
    }
    /** Reviewer: only a plain yes may send. */
    @Test
    public void clearYes() {
        for (String y : new String[]{"yes", "yes send it", "okay go ahead", "sure send it to him", "yeah that's perfect"}) {
            assertTrue(y, WhatsAppCommand.isClearYes(y));
        }
        for (String n : new String[]{"okay but make it shorter", "is that right", "yes wait", "please change it",
                "fine but add a smiley", "yes, not that one", "hmm okay", "ok?"}) {
            assertFalse(n, WhatsAppCommand.isClearYes(n));
        }
        assertTrue(WhatsAppCommand.wantsChange("please change it"));
        assertTrue(WhatsAppCommand.wantsChange("make it shorter"));
        assertFalse(WhatsAppCommand.wantsChange("yes send it"));
        assertEquals(-1, WhatsAppCommand.pick("no one", 3));
        assertEquals(0, WhatsAppCommand.pick("number one", 3));
    }

    /** Reviewer: the reader's and messaging's phrases stay theirs. */
    @Test
    public void moreLeftAlone() {
        String[] no = {"read my whatsapp notifications please", "do i have any messages on whatsapp", "any new messages on whatsapp",
                "send whatsapp messages to ravi", "whatsapp ravi", "open whatsapp business", "read whatsapp messages",
                "what's on my calendar", "summarise my emails", "go through my emails"};
        for (String s : no) assertFalse(s, WhatsAppCommand.matches(s));
    }
}
