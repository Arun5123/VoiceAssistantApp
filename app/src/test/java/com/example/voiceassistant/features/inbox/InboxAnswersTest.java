package com.example.voiceassistant.features.inbox;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class InboxAnswersTest {
    @Test
    public void stop() {
        for (String s : new String[]{"stop", "that's enough", "okay stop", "I'm done", "cancel", "no more", "போதும்"}) {
            assertTrue(s, InboxAnswers.isStop(s));
        }
        assertFalse(InboxAnswers.isStop("send it"));
        assertFalse(InboxAnswers.isStop("say I can't stop thinking about the trip, see you soon"));
    }

    @Test
    public void skip() {
        for (String s : new String[]{"skip", "next", "next one", "skip this one", "move on", "later", "no reply", "அடுத்து"}) {
            assertTrue(s, InboxAnswers.isSkip(s));
        }
        assertFalse(InboxAnswers.isSkip("two"));
    }

    @Test
    public void again() {
        for (String s : new String[]{"read it again", "again", "repeat", "say that again", "what did he say", "pardon"}) {
            assertTrue(s, InboxAnswers.isAgain(s));
        }
        assertFalse(InboxAnswers.isAgain("send it"));
    }

    @Test
    public void change() {
        for (String s : new String[]{"change it", "something else", "none of them", "let me say it", "different ones", "edit it"}) {
            assertTrue(s, InboxAnswers.isChange(s));
        }
        assertFalse(InboxAnswers.isChange("one"));
    }

    @Test
    public void picks() {
        assertEquals(0, InboxAnswers.pick("one", 3));
        assertEquals(1, InboxAnswers.pick("the second one", 3));
        assertEquals(1, InboxAnswers.pick("send number two", 3));
        assertEquals(2, InboxAnswers.pick("3", 3));
        assertEquals(2, InboxAnswers.pick("last", 3));
        assertEquals(-1, InboxAnswers.pick("three", 2));
        assertEquals(1, InboxAnswers.pick("ரெண்டு", 3));
        assertEquals(-1, InboxAnswers.pick("I'll call you in one hour", 3));
    }

    @Test
    public void dictated() {
        assertEquals("I'll call you tonight", InboxAnswers.dictated("say I'll call you tonight", "Ravi"));
        assertEquals("okay see you at 8", InboxAnswers.dictated("reply saying okay see you at 8", "Ravi"));
        assertEquals("I'm on my way", InboxAnswers.dictated("tell Ravi I'm on my way", "Ravi Kumar"));
        assertEquals("see you soon", InboxAnswers.dictated("change it to see you soon", "Ravi"));
        assertNull(InboxAnswers.dictated("reply", "Ravi"));
        assertNull(InboxAnswers.dictated("say it again", "Ravi"));
        assertNull(InboxAnswers.dictated("two", "Ravi"));
        assertNull(InboxAnswers.dictated(null, "Ravi"));
    }

    @Test
    public void startAndPromos() {
        assertTrue(InboxAnswers.wantsStart("ok let's go"));
        assertTrue(InboxAnswers.wantsStart("start"));
        assertTrue(InboxAnswers.wantsPromoList("list them"));
        assertTrue(InboxAnswers.wantsPromoList("yes read them"));
        assertFalse(InboxAnswers.wantsPromoList("no"));
    }
}
