package com.example.voiceassistant.features.inbox;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.LocalDateTime;

import org.junit.Test;

public class ScreenWordsTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 10, 18, 0); // a Tuesday

    @Test
    public void times() {
        for (String t : new String[]{"10:45 am", "9:02 PM", "21:30", "Yesterday", "Mon", "Tuesday", "31/10/2026", "Oct 31",
                "31 Oct", "2h", "5m", "3 days ago", "now", "· 2h", "10:45 am"}) {
            assertTrue(t, ScreenWords.isTime(t));
        }
        for (String t : new String[]{"Ravi", "Are you free?", "2", "Monday meeting", ""}) assertFalse(t, ScreenWords.isTime(t));
    }

    @Test
    public void badgeCounts() {
        assertEquals(3, ScreenWords.count("3"));
        assertEquals(99, ScreenWords.count("99+"));
        assertEquals(-1, ScreenWords.count("0"));
        assertEquals(-1, ScreenWords.count("abc"));
    }

    @Test
    public void unreadWords() {
        assertEquals(3, ScreenWords.unreadWords("3 unread messages"));
        assertEquals(4, ScreenWords.unreadWords("4+ new messages"));
        assertEquals(-1, ScreenWords.unreadWords("Unread"));
        assertEquals(-1, ScreenWords.unreadWords("New message"));
        assertEquals(0, ScreenWords.unreadWords("Ravi"));
    }

    @Test
    public void flags() {
        assertTrue(ScreenWords.isOwnTick("Read"));
        assertTrue(ScreenWords.isOwnTick("Delivered"));
        assertTrue(ScreenWords.isMuted("Muted"));
        assertTrue(ScreenWords.isPinned("Pinned chat"));
        assertTrue(ScreenWords.startsWithYou("You: ok"));
        assertFalse(ScreenWords.startsWithYou("Young: ok"));
    }

    @Test
    public void senderPrefix() {
        assertArrayEquals(new String[]{"Ravi", "see you"}, ScreenWords.senderPrefix("Ravi: see you"));
        assertArrayEquals(new String[]{"Priya K", "hi"}, ScreenWords.senderPrefix("~ Priya K: hi"));
        assertArrayEquals(new String[]{"+91 98765 43210", "call me"}, ScreenWords.senderPrefix("+91 98765 43210: call me"));
        assertNull(ScreenWords.senderPrefix("Note: bring the file"));
        assertNull(ScreenWords.senderPrefix("no prefix here"));
    }

    @Test
    public void cleanRemovesInvisibles() {
        assertEquals("Ravi Kumar", ScreenWords.clean("‎Ravi  Kumar‏ "));
        assertEquals("", ScreenWords.clean(null));
    }

    @Test
    public void numbers() {
        assertTrue(ScreenWords.looksLikeNumber("+91 98765 43210"));
        assertTrue(ScreenWords.looksLikeNumber("98765-43210"));
        assertFalse(ScreenWords.looksLikeNumber("Ravi 2"));
    }

    // ---------------------------------------------------------------- TimeAge

    @Test
    public void clockToday() {
        assertEquals(75, TimeAge.minutesAgo("4:45 pm", NOW));
        assertEquals(0, TimeAge.minutesAgo("now", NOW));
    }

    @Test
    public void clockLaterThanNowIsYesterday() {
        assertEquals(23 * 60, TimeAge.minutesAgo("7:00 pm", NOW));
    }

    @Test
    public void relative() {
        assertEquals(120, TimeAge.minutesAgo("2h", NOW));
        assertEquals(5, TimeAge.minutesAgo("5m", NOW));
        assertEquals(3 * 24 * 60, TimeAge.minutesAgo("3 days ago", NOW));
        assertEquals(7 * 24 * 60, TimeAge.minutesAgo("1w", NOW));
    }

    @Test
    public void yesterdayAndWeekday() {
        assertEquals(30 * 60, TimeAge.minutesAgo("Yesterday", NOW)); // noon yesterday
        assertEquals(24 * 60 + 18 * 60 - (21 * 60 + 2), TimeAge.minutesAgo("yesterday at 9:02 PM", NOW));
        assertEquals((24 + 6) * 60, TimeAge.minutesAgo("Mon", NOW));
        assertEquals((7 * 24 + 6) * 60, TimeAge.minutesAgo("Tue", NOW)); // last week's Tuesday
    }

    @Test
    public void dates() {
        assertEquals((10 * 24 + 6) * 60, TimeAge.minutesAgo("31/10/2026", NOW));
        assertEquals((10 * 24 + 6) * 60, TimeAge.minutesAgo("Oct 31", NOW));
        assertEquals((10 * 24 + 6) * 60, TimeAge.minutesAgo("31 Oct", NOW));
        assertTrue(TimeAge.minutesAgo("Dec 25", NOW) > 300 * 24 * 60); // last year's
    }

    @Test
    public void unknown() {
        assertEquals(TimeAge.UNKNOWN, TimeAge.minutesAgo("", NOW));
        assertEquals(TimeAge.UNKNOWN, TimeAge.minutesAgo("soon", NOW));
        assertEquals(TimeAge.UNKNOWN, TimeAge.minutesAgo("45/45/2026", NOW));
    }
}
