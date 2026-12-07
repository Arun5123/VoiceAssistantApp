package com.example.voiceassistant.features.readaloud;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.services.NotificationReaderService;

import org.junit.After;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class MessageFinderTest {
    private static final long T = 1_700_000_000_000L;

    private static MessageFinder.Msg wa(String sender, String chat, String text, long minutes, boolean group) {
        return new MessageFinder.Msg(sender, chat, "com.whatsapp", "WhatsApp", text, T + minutes * 60_000L, group);
    }

    @After
    public void tearDown() {
        ReadMemory.clear();
    }

    @Test
    public void newestMessageWithItsBurst() {
        List<MessageFinder.Msg> msgs = Arrays.asList(
                wa("Ravi Kumar", "Ravi Kumar", "old one", 0, false),
                wa("Ravi Kumar", "Ravi Kumar", "Hey", 40, false),
                wa("Ravi Kumar", "Ravi Kumar", "are you free tonight?", 41, false),
                wa("Ravi Kumar", "Ravi Kumar", "dinner at 8", 42, false),
                wa("Amma", "Amma", "call me", 50, false));
        ReadItem item = MessageFinder.lastFrom("ravi", null, msgs);
        assertNotNull(item);
        assertEquals("Hey. are you free tonight? dinner at 8", item.text);
        assertEquals("Ravi Kumar", item.sender);
        assertEquals("WhatsApp", item.app);
    }

    @Test
    public void groupMessagesNameTheGroup() {
        List<MessageFinder.Msg> msgs = Collections.singletonList(wa("Ravi", "Family", "I'll be late", 1, true));
        assertEquals("Ravi in Family", MessageFinder.lastFrom("ravi", null, msgs).sender);
        assertEquals("I'll be late", MessageFinder.lastFrom("family group", null, msgs).text);
    }

    @Test
    public void appFilterAndAliases() {
        List<MessageFinder.Msg> msgs = Arrays.asList(
                wa("Lakshmi Kumar", "Lakshmi Kumar", "on whatsapp", 1, false),
                new MessageFinder.Msg("Lakshmi Kumar", "Lakshmi Kumar", "org.telegram.messenger", "Telegram", "on telegram", T + 120_000, false));
        assertEquals("on whatsapp", MessageFinder.lastFrom("lakshmi", "whatsapp", msgs).text);
        assertEquals("on telegram", MessageFinder.lastFrom(Arrays.asList("amma", "Lakshmi Kumar"), null, msgs).text);
        assertNull(MessageFinder.lastFrom("priya", null, msgs));
    }

    @Test
    public void notWordFragments() {
        List<MessageFinder.Msg> msgs = Collections.singletonList(wa("Ravindra", "Ravindra", "hi", 1, false));
        assertNull(MessageFinder.lastFrom("ravi", null, msgs));
    }

    @Test
    public void notificationItemsBecomeMessages() {
        List<NotificationReaderService.Message> m = Arrays.asList(
                new NotificationReaderService.Message("Ravi", "hi", T, false),
                new NotificationReaderService.Message("", "hello", T + 1, true));
        List<NotificationReaderService.Item> items = Arrays.asList(
                NotificationReaderService.testItem("1", "com.whatsapp", "WhatsApp", "Ravi", "hi", T, m, "", false),
                NotificationReaderService.testItem("2", "com.google.android.gm", "Gmail", "HDFC", "Statement\nYour statement is ready", T, Collections.emptyList(), "", false));
        List<MessageFinder.Msg> msgs = ReadSources.fromItems(items);
        assertEquals(1, msgs.size());
        assertEquals("hi", msgs.get(0).text);
        ReadItem email = ReadSources.latestEmail(items);
        assertEquals("Statement", email.subject);
        assertEquals("Your statement is ready", email.text);
        assertEquals(ReadItem.Kind.EMAIL, email.kind);
    }

    @Test
    public void groupEventsSplitSenderAndChat() {
        MessageFinder.Msg m = ReadSources.fromEvent("com.whatsapp", "Family: Ravi", "late", true, T);
        assertEquals("Ravi", m.sender);
        assertEquals("Family", m.chat);
        assertEquals("WhatsApp", m.appName);
    }

    @Test
    public void memoryForgetsAfterAWhile() {
        ReadItem item = new ReadItem(ReadItem.Kind.MESSAGE, "Ravi", "WhatsApp", "", "hello", T);
        ReadMemory.rememberAt(item, T);
        assertEquals(item, ReadMemory.recent(T + 60_000));
        assertNull(ReadMemory.recent(T + ReadMemory.RECENT_MS + 1));
        long now = System.currentTimeMillis();
        ReadMemory.addMessage(new MessageFinder.Msg("Ravi", "Ravi", "com.whatsapp", "WhatsApp", "x", now, false));
        assertEquals(1, ReadMemory.messages(now + 1000).size());
        assertTrue(ReadMemory.messages(now + ReadMemory.KEEP_MESSAGES_MS + 1).isEmpty());
    }
}
