package com.example.voiceassistant.features.meetingprep;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.Test;

public class MeetingMatcherTest {
    private static MeetingMatcher.Item msg(String app, String sender, String text, long time) {
        return new MeetingMatcher.Item(app, sender, text, time, "Gmail".equals(app));
    }

    @Test
    public void findsAttendeeAndSubjectMessages() {
        MeetingMatcher.Meeting m = new MeetingMatcher.Meeting(1, "Budget review", 0, "",
                Arrays.asList("Ravi Kumar", "Arun"));
        List<MeetingMatcher.Item> items = Arrays.asList(
                msg("WhatsApp", "Ravi Kumar", "I'll bring the numbers", 100),
                msg("Gmail", "Priya", "Budget sheet for Thursday's budget review", 200),
                msg("WhatsApp", "Amma", "Did you eat?", 300),
                msg("WhatsApp", "Kavya", "Ravi said he is running late", 250),
                msg("WhatsApp", "Arun", "note to self", 50));
        List<MeetingMatcher.Hit> hits = MeetingMatcher.related(m, items, "Arun", 3);
        assertEquals(3, hits.size());
        assertEquals("I'll bring the numbers", hits.get(0).item.text);
        assertEquals("Ravi Kumar", hits.get(0).person);
        for (MeetingMatcher.Hit h : hits) assertTrue(!h.item.sender.equals("Amma") && !h.item.sender.equals("Arun"));
    }

    @Test
    public void namesInTitleCount() {
        MeetingMatcher.Meeting m = new MeetingMatcher.Meeting(2, "Lunch with Senthil", 0, "", Collections.emptyList());
        List<MeetingMatcher.Hit> hits = MeetingMatcher.related(m,
                Arrays.asList(msg("Telegram", "Senthil", "See you at 1", 10), msg("SMS", "Bank", "Your lunch order", 20)), "", 3);
        assertEquals(1, hits.size());
        assertEquals("Senthil", hits.get(0).item.sender);
    }

    @Test
    public void genericTitleWordsDoNotMatch() {
        MeetingMatcher.Meeting m = new MeetingMatcher.Meeting(3, "Weekly team sync", 0, "", Collections.emptyList());
        assertTrue(MeetingMatcher.related(m, Arrays.asList(msg("Teams", "Bot", "weekly team sync notes", 1)), "", 3).isEmpty());
    }

    @Test
    public void duplicatesDropped() {
        MeetingMatcher.Meeting m = new MeetingMatcher.Meeting(4, "Call", 0, "", Arrays.asList("Ravi"));
        List<MeetingMatcher.Hit> hits = MeetingMatcher.related(m,
                Arrays.asList(msg("WhatsApp", "Ravi", "ok", 1), msg("WhatsApp", "Ravi", "ok", 2)), "", 3);
        assertEquals(1, hits.size());
    }

    @Test
    public void nameFromEmail() {
        assertEquals("Ravi Kumar", MeetingMatcher.nameFromEmail("ravi.kumar42@example.com"));
        assertEquals("Priya", MeetingMatcher.nameFromEmail("priya@x.in"));
    }
}
