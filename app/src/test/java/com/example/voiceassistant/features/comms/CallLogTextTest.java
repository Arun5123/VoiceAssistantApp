package com.example.voiceassistant.features.comms;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.TimeZone;

public class CallLogTextTest {
    private static final TimeZone IST = TimeZone.getTimeZone("Asia/Kolkata");

    private static long at(int day, int h, int m) {
        Calendar c = Calendar.getInstance(IST);
        c.clear();
        c.set(2026, Calendar.OCTOBER, day, h, m, 0);
        return c.getTimeInMillis();
    }

    private static final long NOW = at(31, 18, 0);

    private static List<CallLogText.Entry> log() {
        return Arrays.asList(
                new CallLogText.Entry("Ravi", "+919876543210", CallLogText.MISSED, at(31, 15, 15), 0),
                new CallLogText.Entry("Amma", "9443012345", CallLogText.INCOMING, at(31, 13, 0), 240),
                new CallLogText.Entry("Ravi", "9876543210", CallLogText.MISSED, at(31, 9, 5), 0),
                new CallLogText.Entry("", "04422334455", CallLogText.MISSED, at(30, 20, 30), 0),
                new CallLogText.Entry("Amma", "9443012345", CallLogText.OUTGOING, at(30, 9, 0), 65));
    }

    @Test
    public void whoCalledToday() {
        assertEquals("2 people called you today: Ravi twice and Amma at 1 PM. You missed 2 of those calls.",
                CallLogText.whoCalledToday(log(), NOW, IST, false));
        assertEquals("Nobody has called you today.",
                CallLogText.whoCalledToday(Collections.emptyList(), NOW, IST, false));
    }

    @Test
    public void missedCalls() {
        assertEquals("You have 3 missed calls: Ravi twice, last today at 3:15 PM and a number ending in 4 4 5 5 yesterday at 8:30 PM.",
                CallLogText.missedCalls(log(), NOW, IST, false));
        assertEquals("Ravi", CallLogText.lastMissed(log()).name);
    }

    @Test
    public void personQueries() {
        List<CallLogText.Entry> amma = CallLogText.forPerson(log(), Collections.singletonList("+91 94430 12345"), "");
        assertEquals(2, amma.size());
        assertEquals("You last talked to Amma today at 1 PM, for 4 minutes (they called you).",
                CallLogText.lastTalk("Amma", amma, NOW, IST, false));
        List<CallLogText.Entry> ravi = CallLogText.forPerson(log(), Collections.emptyList(), "ravi");
        assertEquals("Ravi called you twice today. You missed all of them.",
                CallLogText.countToday("Ravi", ravi, NOW, IST, false));
        assertTrue(CallLogText.lastTalk("Ravi", ravi, NOW, IST, false).startsWith("Your call log has no answered call with Ravi"));
        assertEquals("Priya hasn't called you today.",
                CallLogText.countToday("Priya", Collections.emptyList(), NOW, IST, false));
    }

    @Test
    public void recentAndTamil() {
        String s = CallLogText.recent(log(), 2, NOW, IST, false);
        assertEquals("Your last 2 calls: missed call from Ravi today at 3:15 PM; Amma called you today at 1 PM, 4 minutes.", s);
        assertTrue(CallLogText.missedCalls(log(), NOW, IST, true).startsWith("3 தவறிய அழைப்புகள்"));
    }

    @Test
    public void digitsAndNames() {
        assertEquals("plus 9 1, 9 8 7 6 5, 4 3 2 1 0", PhoneDigits.spoken("+91 98765 43210", false));
        assertEquals("9 8 7 6 5, 4 3 2 1 0", PhoneDigits.spoken("98765-43210", false));
        assertEquals("0, 4 4 2 2 3, 3 4 4 5 5", PhoneDigits.spoken("044 2233 4455", false));
        assertTrue(PhoneDigits.same("+919876543210", "09876543210"));
        assertEquals("4, 8, 2, 9", PhoneDigits.slowDigits("4829"));
        assertEquals("Ravi Kumar", Names.titleCase("ravi  kumar"));
        assertEquals(1, Names.pick("the second one", Arrays.asList("Ravi Kumar", "Ravi Shankar")));
        assertEquals(1, Names.pick("ravi shankar", Arrays.asList("Ravi Kumar", "Ravi Shankar")));
        assertEquals(-1, Names.pick("ravi", Arrays.asList("Ravi Kumar", "Ravi Shankar")));
        // Tamil ordinals, and nothing to pick from.
        assertEquals(1, Names.pick("இரண்டாவது", Arrays.asList("Ravi Kumar", "Ravi Shankar")));
        assertEquals(0, Names.pick("முதல் நபர்", Arrays.asList("Ravi Kumar", "Ravi Shankar")));
        assertEquals(-1, Names.pick("the first one", new java.util.ArrayList<>()));
        assertEquals("1 hour 5 minutes", TimeWords.duration(3900, false));
        assertEquals("மாலை 6:30", TimeWords.clock(18, 30, true));
    }
}
