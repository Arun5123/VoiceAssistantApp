package com.example.voiceassistant.features.chatread;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

public class ChatParserTest {
    private static List<String> texts(ChatScreen s) {
        String[] out = new String[s.messages.size()];
        for (int i = 0; i < out.length; i++) out[i] = s.messages.get(i).text;
        return Arrays.asList(out);
    }

    @Test
    public void whatsAppOneToOne() {
        ChatScreen s = ChatParser.parse(Arrays.asList(
                "Ravi Kumar", "last seen today at 9:41 pm",
                "Messages and calls are end-to-end encrypted. No one outside of this chat, not even WhatsApp, can read or listen to them. Tap to learn more.",
                "Yesterday", "Are you coming to the wedding?", "8:15 pm",
                "Yes, leaving at 6", "8:17 pm",
                "Today", "Reached?", "9:02 am", "2 UNREAD MESSAGES", "Call me when free", "9:05 am",
                "Message"));
        assertEquals("Ravi Kumar", s.title);
        assertEquals(ChatScreen.App.WHATSAPP, s.app);
        assertFalse(s.group);
        assertFalse(s.chatList);
        assertEquals(Arrays.asList("Are you coming to the wedding?", "Yes, leaving at 6", "Reached?", "Call me when free"), texts(s));
    }

    @Test
    public void whatsAppTypingAndOnlineAreSkipped() {
        ChatScreen s = ChatParser.parse(Arrays.asList("Amma", "typing…", "Did you eat?", "1:10 pm", "Edited 1:12 pm", "Ok", "1:15 pm"));
        assertEquals("Amma", s.title);
        assertEquals(Arrays.asList("Did you eat?", "Ok"), texts(s));
    }

    @Test
    public void whatsAppGroupSenders() {
        ChatScreen s = ChatParser.parse(Arrays.asList(
                "Family", "Appa, Priya, Ravi Kumar, You",
                "Today",
                "Priya", "Dinner at 8?", "7:01 pm",
                "+91 98765 43210", "~ Selvi", "I'll bring sweets", "7:03 pm",
                "Ravi Kumar", "Running late", "7:05 pm",
                "Sure", "7:06 pm",
                "Message"), new HashSet<>(Arrays.asList("Priya", "Ravi Kumar", "Appa")));
        assertEquals("Family", s.title);
        assertTrue(s.group);
        assertEquals(4, s.messages.size());
        assertEquals("Priya", s.messages.get(0).sender);
        assertEquals("Dinner at 8?", s.messages.get(0).text);
        assertEquals("Selvi", s.messages.get(1).sender);
        assertEquals("I'll bring sweets", s.messages.get(1).text);
        assertEquals("Ravi Kumar", s.messages.get(2).sender);
        assertNull(s.messages.get(3).sender);
        assertEquals("Sure", s.messages.get(3).text);
    }

    @Test
    public void groupMemberListMarksGroupWithoutContacts() {
        ChatScreen s = ChatParser.parse(Arrays.asList("Office team", "tap here for group info", "Meeting moved to 4", "3:00 pm"));
        assertTrue(s.group);
        assertEquals(Collections.singletonList("Meeting moved to 4"), texts(s));
    }

    @Test
    public void titleNameInsideOneToOneIsNotASender() {
        ChatScreen s = ChatParser.parse(Arrays.asList("Ravi", "online", "Ravi", "Hello"), new HashSet<>(Collections.singletonList("Ravi")));
        assertFalse(s.group);
        assertEquals(Arrays.asList("Ravi", "Hello"), texts(s));
        assertNull(s.messages.get(0).sender);
    }

    @Test
    public void telegramLinesCarryTimeAndStatus() {
        ChatScreen s = ChatParser.parse(Arrays.asList(
                "Karthik", "last seen recently",
                "Did you see the match?, 10:01 PM",
                "Yes, what a finish!, 10:03 PM, Seen",
                "Message"));
        assertEquals(ChatScreen.App.TELEGRAM, s.app);
        assertEquals(2, s.messages.size());
        assertEquals("Did you see the match?", s.messages.get(0).text);
        assertFalse(s.messages.get(0).fromMe);
        assertEquals("Yes, what a finish!", s.messages.get(1).text);
        assertTrue(s.messages.get(1).fromMe);
    }

    @Test
    public void multiLineNodesAreSplit() {
        ChatScreen s = ChatParser.parse(Arrays.asList("Karthik", "online", "See you tomorrow\n10:05 PM"));
        assertEquals(Collections.singletonList("See you tomorrow"), texts(s));
    }

    @Test
    public void googleMessagesDeliveredMarksOwnMessage() {
        ChatScreen s = ChatParser.parse(Arrays.asList(
                "Dad", "Friday, 31 October 2026", "Call me after work", "Just now",
                "Will do", "Delivered", "Ok", "RCS message"));
        assertEquals(ChatScreen.App.SMS, s.app);
        assertEquals(Arrays.asList("Call me after work", "Will do", "Ok"), texts(s));
        assertFalse(s.messages.get(0).fromMe);
        assertTrue(s.messages.get(1).fromMe);
        assertFalse(s.messages.get(2).fromMe);
    }

    @Test
    public void samsungMessages() {
        ChatScreen s = ChatParser.parse(Arrays.asList(
                "AX-HDFCBK", "Sat, Oct 31", "Rs 1,240 debited from a/c XX1234 on 31-10-26.", "9:30 AM", "SIM 1", "Enter message"));
        assertEquals(ChatScreen.App.SMS, s.app);
        assertEquals(Collections.singletonList("Rs 1,240 debited from a/c XX1234 on 31-10-26."), texts(s));
    }

    @Test
    public void chatListIsRecognised() {
        ChatScreen s = ChatParser.parse(Arrays.asList("WhatsApp", "Ask Meta AI or Search", "All", "Unread", "Ravi Kumar",
                "Call me when free", "9:05 am", "Chats", "Updates", "Communities", "Calls"));
        assertTrue(s.chatList);
        assertTrue(s.messages.isEmpty());
    }

    @Test
    public void notOnWhatsApp() {
        ChatScreen s = ChatParser.parse(Arrays.asList("Phone number shared via url is invalid.", "OK"));
        assertTrue(s.notOnApp);
    }

    @Test
    public void emptyAndNullScreens() {
        assertTrue(ChatParser.parse(null).messages.isEmpty());
        assertTrue(ChatParser.parse(Collections.emptyList()).messages.isEmpty());
        assertNull(ChatParser.parse(Collections.emptyList()).title);
    }

    @Test
    public void firstLineThatIsASentenceIsNotATitle() {
        ChatScreen s = ChatParser.parse(Arrays.asList("Are you coming tonight?", "8:00 pm", "Yes!"));
        assertNull(s.title);
        assertEquals(Arrays.asList("Are you coming tonight?", "Yes!"), texts(s));
    }

    @Test
    public void noiseDetection() {
        for (String n : new String[]{"9:41 pm", "21:05", "10.30 a.m.", "Today", "YESTERDAY", "Monday", "28 October 2026",
                "Oct 31", "31/10/2026", "Today • 9:30 PM", "online", "last seen yesterday at 10:02 pm", "Ravi is typing…",
                "Read", "Delivered", "Sending…", "3", "1 unread message", "Type a message", "✓✓", "Forwarded", "5 min"}) {
            assertTrue(n, ChatParser.isNoise(n));
        }
        for (String m : new String[]{"Ok", "Meet at 9:30", "Today I went to the temple", "5 pm?", "Sure", "Call me",
                "Monday works for me", "Read the book?"}) {
            assertFalse(m, ChatParser.isNoise(m));
        }
    }
}
