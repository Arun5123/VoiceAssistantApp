package com.example.voiceassistant.features.morning;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.TimeZone;

/** Sleep answers, the morning window and "Here's your day". */
public class MorningTextTest {
    private static final TimeZone IST = TimeZone.getTimeZone("Asia/Kolkata");

    private static long at(int year, int month, int day, int hour, int minute, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz);
        c.clear();
        c.set(year, month - 1, day, hour, minute, 0);
        return c.getTimeInMillis();
    }

    @Test
    public void sleepAnswers() {
        assertEquals(MorningText.Sleep.WELL, MorningText.sleep("yes"));
        assertEquals(MorningText.Sleep.WELL, MorningText.sleep("slept like a baby"));
        assertEquals(MorningText.Sleep.WELL, MorningText.sleep("yeah very well"));
        assertEquals(MorningText.Sleep.WELL, MorningText.sleep("நல்லா தூங்கினேன்"));
        assertEquals(MorningText.Sleep.BADLY, MorningText.sleep("no"));
        assertEquals(MorningText.Sleep.BADLY, MorningText.sleep("not well"));
        assertEquals(MorningText.Sleep.BADLY, MorningText.sleep("i couldn't sleep at all"));
        assertEquals(MorningText.Sleep.BADLY, MorningText.sleep("slept but kept waking up"));
        assertEquals(MorningText.Sleep.BADLY, MorningText.sleep("not really i'm tired"));
        assertEquals(MorningText.Sleep.BADLY, MorningText.sleep("சரியா தூங்கல"));
        assertEquals(MorningText.Sleep.OKAY, MorningText.sleep("not bad"));
        assertEquals(MorningText.Sleep.OKAY, MorningText.sleep("so so"));
        assertEquals(MorningText.Sleep.OKAY, MorningText.sleep("பரவாயில்லை"));
    }

    @Test
    public void commandsAreNotSleepAnswers() {
        assertNull(MorningText.sleep("call ravi"));
        assertNull(MorningText.sleep("what's the weather"));
        assertNull(MorningText.sleep("play some music"));
        assertNull(MorningText.sleep(""));
        assertNull(MorningText.sleep(null));
    }

    @Test
    public void windows() {
        assertFalse(MorningText.inUnlockWindow(4));
        assertTrue(MorningText.inUnlockWindow(5));
        assertTrue(MorningText.inUnlockWindow(10));
        assertFalse(MorningText.inUnlockWindow(11));
        assertTrue(MorningText.isMorning(11));
        assertFalse(MorningText.isMorning(12));
        assertFalse(MorningText.isMorning(23));
    }

    @Test
    public void dayKeyMatchesTheGreeting() {
        Calendar c = Calendar.getInstance(IST);
        c.setTimeInMillis(at(2026, 10, 31, 7, 0, IST));
        assertEquals("2026-304", MorningText.dayKey(c));
    }

    @Test
    public void times() {
        assertEquals("10 AM", MorningText.time(at(2026, 10, 31, 10, 0, IST), IST, false));
        assertEquals("4:30 PM", MorningText.time(at(2026, 10, 31, 16, 30, IST), IST, false));
        assertEquals("12:05 PM", MorningText.time(at(2026, 10, 31, 12, 5, IST), IST, false));
        assertEquals("மாலை 4:30 மணிக்கு", MorningText.time(at(2026, 10, 31, 16, 30, IST), IST, true));
        assertEquals("காலை 9 மணிக்கு", MorningText.time(at(2026, 10, 31, 9, 0, IST), IST, true));
    }

    @Test
    public void todaysDropsYesterdaysAllDayAndOldMultiDayEvents() {
        long now = at(2026, 10, 31, 5, 10, IST);
        TimeZone utc = TimeZone.getTimeZone("UTC");
        List<MorningText.Event> events = Arrays.asList(
                new MorningText.Event("Yesterday's holiday", at(2026, 10, 30, 0, 0, utc), true),
                new MorningText.Event("Halloween", at(2026, 10, 31, 0, 0, utc), true),
                new MorningText.Event("Conference", at(2026, 10, 29, 9, 0, IST), false),
                new MorningText.Event("Standup", at(2026, 10, 31, 10, 0, IST), false),
                new MorningText.Event("  ", at(2026, 10, 31, 11, 0, IST), false));
        List<MorningText.Event> today = MorningText.todays(events, now, IST);
        assertEquals(2, today.size());
        assertEquals("Halloween", today.get(0).title);
        assertEquals("Standup", today.get(1).title);
    }

    @Test
    public void dayText() {
        List<MorningText.Event> events = Arrays.asList(
                new MorningText.Event("Team standup", at(2026, 10, 31, 10, 0, IST), false),
                new MorningText.Event("Dentist", at(2026, 10, 31, 16, 30, IST), false),
                new MorningText.Event("Halloween", at(2026, 10, 31, 0, 0, TimeZone.getTimeZone("UTC")), true));
        assertEquals("Here's your day: at 10 AM, Team standup; and at 4:30 PM, Dentist. All day: Halloween.",
                MorningText.day(events, IST, false));
        assertEquals("Your calendar is free today, nothing planned.", MorningText.day(Collections.emptyList(), IST, false));
        assertTrue(MorningText.day(null, IST, false).contains("Allow feature permissions"));
        assertEquals("Here's your day: Today is Halloween.",
                MorningText.day(Collections.singletonList(events.get(2)), IST, false));
    }

    @Test
    public void manyEventsAreCounted() {
        List<MorningText.Event> events = new ArrayList<>();
        for (int h = 8; h < 15; h++) events.add(new MorningText.Event("Meeting " + h, at(2026, 10, 31, h, 0, IST), false));
        String text = MorningText.day(events, IST, false);
        assertTrue(text, text.contains("at 12 PM, Meeting 12; and 2 more."));
        assertFalse(text, text.contains("Meeting 13"));
    }
}
