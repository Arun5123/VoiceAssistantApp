package com.example.voiceassistant.features.wishes;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.briefing.ContactDates;

import org.junit.Test;

public class WishCommandsTest {

    private static WishCommands.Parsed p(String s) {
        return WishCommands.parse(s);
    }

    @Test
    public void lists() {
        WishCommands.Parsed today = p("whose birthday is today");
        assertEquals(WishCommands.Type.LIST, today.type);
        assertEquals(0, today.fromDay);
        assertEquals(0, today.toDay);
        assertEquals(ContactDates.BIRTHDAY, today.kind);

        WishCommands.Parsed week = p("any birthdays this week");
        assertEquals(WishCommands.Type.LIST, week.type);
        assertEquals(6, week.toDay);
        assertEquals("this week", week.range);

        WishCommands.Parsed anniv = p("any anniversaries this month");
        assertEquals(WishCommands.Type.LIST, anniv.type);
        assertEquals(ContactDates.ANNIVERSARY, anniv.kind);
    }

    @Test
    public void wishesWithNames() {
        assertEquals("WISH:ravi", p("send ravi a birthday wish").toString());
        assertEquals("WISH:amma/ta", p("write an anniversary message for amma in tamil").toString());
        assertEquals("WISH:wife@whatsapp", p("draft a birthday wish for my wife on whatsapp").toString());
        assertEquals("WISH:ravi@telegram", p("send a birthday message to ravi on telegram").toString());
        assertEquals("WISH:priya", p("wish priya a happy birthday").toString());
        assertEquals(ContactDates.ANNIVERSARY, p("send akka an anniversary wish").kind);
    }

    @Test
    public void wishWithoutName() {
        WishCommands.Parsed w = p("send a birthday wish");
        assertEquals(WishCommands.Type.WISH, w.type);
        assertNull(w.name);
    }

    @Test
    public void alerts() {
        assertEquals(WishCommands.Type.ALERTS_OFF, p("turn off birthday alerts").type);
        assertEquals(WishCommands.Type.ALERTS_OFF, p("stop telling me about birthdays").type);
        assertEquals(WishCommands.Type.ALERTS_ON, p("turn on birthday reminders").type);
        assertEquals(WishCommands.Type.ALERTS_ON, p("tell me the birthdays every morning").type);
        assertEquals(WishCommands.Type.ALERTS_STATUS, p("are birthday alerts on").type);
    }

    @Test
    public void leavesOtherThingsAlone() {
        assertNull(p("when is ravi's birthday")); // the briefing's birthday feature
        assertNull(p("send a birthday wish voice note to arun on whatsapp")); // voice notes
        assertNull(p("send a message to ravi"));
        assertNull(p("remind me about ravi's birthday"));
        assertNull(p("play happy birthday song"));
        assertNull(p("birthday cake ideas"));
        assertNull(p("what is the weather today"));
    }

    @Test
    public void cleanName() {
        assertEquals("ravi", WishCommands.cleanName("my friend ravi"));
        assertEquals("amma", WishCommands.cleanName("my amma"));
        assertEquals("wife", WishCommands.cleanName("my wife"));
        assertNull(WishCommands.cleanName("everyone"));
        assertNull(WishCommands.cleanName("me"));
        assertTrue(WishCommands.cleanName("lakshmi kumar").contains("lakshmi"));
    }
}
