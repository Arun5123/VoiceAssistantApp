package com.example.voiceassistant.features.meetingprep;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;

import org.junit.Test;

public class MeetingPrepTextTest {
    private static long at(int h, int m) {
        Calendar c = Calendar.getInstance();
        c.set(2026, Calendar.NOVEMBER, 10, h, m, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    @Test
    public void tenMinutesBefore() {
        long start = at(15, 0);
        MeetingMatcher.Meeting m = new MeetingMatcher.Meeting(1, "Budget review", start, "Room 4",
                Arrays.asList("Ravi Kumar", "Priya S"));
        MeetingMatcher.Item it = new MeetingMatcher.Item("WhatsApp", "Ravi Kumar", "I'll bring the numbers", start - 12 * 60_000L - 2 * 3600_000L, false);
        List<MeetingMatcher.Hit> hits = MeetingMatcher.related(m, Collections.singletonList(it), "", 3);
        String s = MeetingPrepText.compose(m, hits, start - 10 * 60_000L, false);
        assertTrue(s, s.startsWith("In 10 minutes: Budget review, at 3 PM, with Ravi and Priya, at Room 4."));
        assertTrue(s, s.contains("Ravi Kumar on WhatsApp, 2 hours ago: \"I'll bring the numbers\""));
        assertFalse(s.contains("sir"));
    }

    @Test
    public void nothingRelated() {
        long start = at(18, 30);
        MeetingMatcher.Meeting m = new MeetingMatcher.Meeting(1, "Call with Ravi", start, "https://meet.google.com/x", Arrays.asList("Ravi"));
        String s = MeetingPrepText.compose(m, Collections.emptyList(), start - 3 * 3600_000L, false);
        assertEquals("Your next meeting: Call with Ravi, at 6:30 PM, with Ravi, online. Nothing recent from them in your messages.", s);
        assertEquals("Ravi", MeetingPrepText.mainPerson(m, Collections.emptyList()));
        assertFalse(MeetingPrepText.compose(m, Collections.emptyList(), start - 600_000L, true).isEmpty());
    }

    @Test
    public void longQuoteCut() {
        String q = MeetingPrepText.quote("one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen twenty");
        assertTrue(q.endsWith("eighteen..."));
        assertEquals("an hour ago", MeetingPrepText.ago(61 * 60_000L, false));
        assertEquals("yesterday", MeetingPrepText.ago(25 * 3600_000L, false));
    }
}
