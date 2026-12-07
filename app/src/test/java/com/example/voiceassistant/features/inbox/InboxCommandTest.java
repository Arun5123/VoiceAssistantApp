package com.example.voiceassistant.features.inbox;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class InboxCommandTest {
    private static InboxApp app(String s) {
        InboxCommand.Request r = InboxCommand.parse(s);
        assertNotNull(s, r);
        return r.app;
    }

    @Test
    public void appsByName() {
        assertEquals(InboxApp.TELEGRAM, app("go through my telegram messages"));
        assertEquals(InboxApp.GMAIL, app("go through my gmail"));
        assertEquals(InboxApp.GMAIL, app("go through my g mail emails"));
        assertEquals(InboxApp.OUTLOOK, app("sort out my outlook inbox"));
        assertEquals(InboxApp.INSTAGRAM, app("go through my instagram dms"));
        assertEquals(InboxApp.INSTAGRAM, app("go through my insta messages"));
        assertEquals(InboxApp.TEAMS, app("go through my teams chats"));
        assertEquals(InboxApp.TEAMS, app("jarvis please go through my microsoft teams messages"));
        assertEquals(InboxApp.MESSAGES, app("go through my text messages"));
        assertEquals(InboxApp.MESSAGES, app("go through my sms"));
        assertEquals(InboxApp.WHATSAPP_BUSINESS, app("open whatsapp business and go through my chats"));
    }

    @Test
    public void whatsappWithAppOpeningOrUnreplied() {
        assertEquals(InboxApp.WHATSAPP, app("open whatsapp and go through my chats"));
        assertEquals(InboxApp.WHATSAPP, app("check my whatsapp chats i haven't replied to"));
        assertEquals(InboxApp.WHATSAPP, app("go through my whatsapp messages i haven't replied to"));
        assertEquals(InboxApp.WHATSAPP, app("go through my whats app chats and suggest replies"));
    }

    @Test
    public void softVerbsNeedUnreplied() {
        assertEquals(InboxApp.GMAIL, app("check my unreplied gmail emails"));
        assertEquals(InboxApp.TELEGRAM, app("read my telegram messages i haven't replied to"));
        assertNull(InboxCommand.parse("check my gmail"));
        assertNull(InboxCommand.parse("read my emails"));
        assertNull(InboxCommand.parse("read my telegram messages"));
    }

    @Test
    public void withoutAnApp() {
        InboxCommand.Request r = InboxCommand.parse("go through all my messages");
        assertNotNull(r);
        assertNull(r.app);
        assertNotNull(InboxCommand.parse("go through my unread messages one by one"));
        assertNull(InboxCommand.parse("go through my emails")); // the email reader's
        assertEquals(InboxApp.MESSAGES, app("go through my texts"));
    }

    @Test
    public void unrelated() {
        for (String s : new String[]{"send a message to ravi", "read my messages", "any new messages", "reply to this email",
                "go through my photos", "what's on whatsapp", "call ravi on whatsapp", "go through the news", "", "check the weather"}) {
            assertFalse(s, InboxCommand.matches(s));
        }
        assertFalse(InboxCommand.matches(null));
    }

    @Test
    public void tamil() {
        assertEquals(InboxApp.TELEGRAM, app("டெலிகிராம் மெசேஜ் எல்லாம் பார்"));
    }

    @Test
    public void normalize() {
        assertEquals("go through my whatsapp chats", InboxCommand.normalize("Go through my Whats App chats!"));
        assertTrue(InboxCommand.normalize("out look").contains("outlook"));
    }

    @Test
    public void appFinder() {
        assertEquals(InboxApp.WHATSAPP_BUSINESS, InboxApp.find("whatsapp business"));
        assertEquals(InboxApp.WHATSAPP, InboxApp.find("whatsapp"));
        assertEquals(InboxApp.TEAMS, InboxApp.find("teams"));
        assertNull(InboxApp.find("facebook"));
        assertNull(InboxApp.find(null));
        assertEquals(InboxApp.MESSAGES, InboxApp.ofPackage("com.samsung.android.messaging"));
        assertTrue(InboxApp.GMAIL.email);
        assertEquals("emails", InboxApp.OUTLOOK.unit(true));
        assertEquals("chat", InboxApp.TELEGRAM.unit(false));
    }
}
