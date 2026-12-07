package com.example.voiceassistant.features.inbox;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

/** Sample open chats: left bubbles are theirs, right ones the owner's, centre ones date chips. */
public class ChatReaderTest {
    @Test
    public void unansweredAfterOwnersLast() {
        ChatReader.Result r = ChatReader.read(Arrays.asList(
                RawRow.center("Yesterday"),
                RawRow.left("Hi", "9:00 pm"),
                RawRow.right("Hello! What's up?", "9:05 pm", "Read"),
                RawRow.center("Today"),
                RawRow.left("Are you free tomorrow?", "10:44 am"),
                RawRow.left("Thinking of a movie", "10:45 am")), false);
        assertEquals(Arrays.asList("Are you free tomorrow?", "Thinking of a movie"), r.texts());
        assertFalse(r.lastIsMine);
        assertEquals("Hello! What's up?", r.myLast);
    }

    @Test
    public void ownerWroteLast() {
        ChatReader.Result r = ChatReader.read(Arrays.asList(
                RawRow.left("Can you send the file?", "9:00 am"),
                RawRow.right("Sending in 5 min", "9:01 am", "Delivered")), false);
        assertTrue(r.lastIsMine);
        assertTrue(r.unanswered.isEmpty());
        assertEquals("Sending in 5 min", r.myLast);
    }

    @Test
    public void groupSenders() {
        ChatReader.Result r = ChatReader.read(Arrays.asList(
                RawRow.left("Amma", "Dinner at 8", "7:00 pm"),
                RawRow.left("~ Priya", "I'll bring dessert", "7:05 pm")), true);
        assertEquals("Amma", r.unanswered.get(0).sender);
        assertEquals("Dinner at 8", r.unanswered.get(0).text);
        assertEquals("Priya", r.unanswered.get(1).sender);
    }

    @Test
    public void oneLineGreetingIsNotASender() {
        ChatReader.Result r = ChatReader.read(Arrays.asList(RawRow.left("Okay", "7:00 pm")), true);
        assertNull(r.unanswered.get(0).sender);
        assertEquals("Okay", r.unanswered.get(0).text);
    }

    @Test
    public void mediaBubbles() {
        ChatReader.Result r = ChatReader.read(Arrays.asList(RawRow.left("Photo", "7:00 pm"), RawRow.left("Voice message (0:12)")), false);
        assertEquals(2, r.unanswered.size());
        assertEquals("[a photo or voice message]", r.unanswered.get(0).text);
    }

    @Test
    public void noiseIgnored() {
        ChatReader.Result r = ChatReader.read(Arrays.asList(
                RawRow.left("Forwarded", "Meeting moved to 4", "Edited", "3:00 pm"),
                RawRow.center("2 unread messages")), false);
        assertEquals(Arrays.asList("Meeting moved to 4"), r.texts());
    }

    @Test
    public void keepsOnlyTheNewest() {
        List<RawRow> rows = new ArrayList<>();
        for (int i = 1; i <= 10; i++) rows.add(RawRow.left("message " + i));
        ChatReader.Result r = ChatReader.read(rows, false);
        assertEquals(ChatReader.MAX, r.unanswered.size());
        assertEquals("message 10", r.unanswered.get(r.unanswered.size() - 1).text);
    }

    @Test
    public void nullScreen() {
        ChatReader.Result r = ChatReader.read(null, false);
        assertTrue(r.unanswered.isEmpty());
        assertFalse(r.lastIsMine);
    }

    @Test
    public void namesLookLikeNames() {
        assertTrue(ChatReader.looksLikeName("Ravi"));
        assertTrue(ChatReader.looksLikeName("+91 98765 43210"));
        assertFalse(ChatReader.looksLikeName("thanks"));
        assertFalse(ChatReader.looksLikeName("are you free today?"));
    }
}
