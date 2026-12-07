package com.example.voiceassistant.utils;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Calendar;

/** Batch 7: the spoken times people actually use for reminders and alarms. */
public class TimeParserMoreTest {
    private static long at(int year, int month, int day, int hour, int minute) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(year, month, day, hour, minute, 0);
        return c.getTimeInMillis();
    }

    private static int[] dayHourMinute(long millis) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(millis);
        return new int[]{c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE)};
    }

    private static long midnight(long millis) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(millis);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    @Test
    public void englishPeriodWordsSetAmPm() {
        assertArrayEquals(new int[]{19, 0}, TimeParser.parseClockTime("remind me at 7 in the evening"));
        assertArrayEquals(new int[]{21, 0}, TimeParser.parseClockTime("call amma tonight at 9"));
        assertArrayEquals(new int[]{14, 30}, TimeParser.parseClockTime("at 2:30 in the afternoon"));
        assertArrayEquals(new int[]{6, 0}, TimeParser.parseClockTime("tomorrow morning at 6"));
        assertArrayEquals(new int[]{22, 0}, TimeParser.parseClockTime("at 10 at night"));
        // A period word that belongs to the task, not the time, changes nothing.
        assertArrayEquals(new int[]{8, 0}, TimeParser.parseClockTime("at 8 to call the night shift"));
    }

    @Test
    public void noonMidnightOclockHalfPastQuarterTo() {
        assertArrayEquals(new int[]{12, 0}, TimeParser.parseClockTime("remind me at noon"));
        assertArrayEquals(new int[]{0, 0}, TimeParser.parseClockTime("at midnight"));
        assertArrayEquals(new int[]{12, 0}, TimeParser.parseClockTime("at 12 noon"));
        assertArrayEquals(new int[]{7, 0}, TimeParser.parseClockTime("wake me at 7 o'clock"));
        assertArrayEquals(new int[]{7, 30}, TimeParser.parseClockTime("at half past 7"));
        assertArrayEquals(new int[]{7, 15}, TimeParser.parseClockTime("quarter past 7"));
        assertArrayEquals(new int[]{7, 45}, TimeParser.parseClockTime("at quarter to 8"));
        assertArrayEquals(new int[]{18, 30}, TimeParser.parseClockTime("half past 6 in the evening"));
    }

    @Test
    public void ambiguousHourMeansTheNextOneComing() {
        long now = at(2026, Calendar.NOVEMBER, 6, 14, 0); // 2 PM
        assertArrayEquals(new int[]{6, 19, 0}, dayHourMinute(TimeParser.resolveTriggerMillis("remind me at 7", now)));
        long early = at(2026, Calendar.NOVEMBER, 6, 5, 0); // 5 AM
        assertArrayEquals(new int[]{6, 7, 0}, dayHourMinute(TimeParser.resolveTriggerMillis("remind me at 7", early)));
        long late = at(2026, Calendar.NOVEMBER, 6, 23, 0); // 11 PM: 10 has passed both ways
        assertArrayEquals(new int[]{7, 10, 0}, dayHourMinute(TimeParser.resolveTriggerMillis("at 10", late)));
        // "at 12" at 2 PM: midnight comes first.
        assertArrayEquals(new int[]{7, 0, 0}, dayHourMinute(TimeParser.resolveTriggerMillis("at 12", now)));
        // Explicit am/pm is never second-guessed.
        assertArrayEquals(new int[]{7, 7, 0}, dayHourMinute(TimeParser.resolveTriggerMillis("at 7 am", now)));
    }

    @Test
    public void clockReportsAmbiguity() {
        TimeParser.Clock c = TimeParser.parseClock("at 7");
        assertNotNull(c);
        assertTrue(c.ambiguous);
        assertFalse(TimeParser.parseClock("at 7 pm").ambiguous);
        assertFalse(TimeParser.parseClock("at 19:00").ambiguous);
        assertFalse(TimeParser.parseClock("மாலை 5 மணிக்கு").ambiguous);
        assertTrue(TimeParser.parseClock("5 மணிக்கு").ambiguous);
        assertFalse(TimeParser.parseClock("at 7 in the evening").ambiguous);
    }

    @Test
    public void namedDayTimes() {
        long now = at(2026, Calendar.NOVEMBER, 6, 14, 0); // Friday 2 PM
        long tomorrow = midnight(at(2026, Calendar.NOVEMBER, 7, 0, 0));
        // "tomorrow at 7": a morning hour stays morning, "tomorrow at 5" is the afternoon.
        assertArrayEquals(new int[]{7, 7, 0}, dayHourMinute(TimeParser.resolveOnDay(tomorrow, "tomorrow at 7", now)));
        assertArrayEquals(new int[]{7, 17, 0}, dayHourMinute(TimeParser.resolveOnDay(tomorrow, "tomorrow at 5", now)));
        assertArrayEquals(new int[]{7, 12, 0}, dayHourMinute(TimeParser.resolveOnDay(tomorrow, "tomorrow at 12", now)));
        assertArrayEquals(new int[]{7, 21, 0}, dayHourMinute(TimeParser.resolveOnDay(tomorrow, "tomorrow at 9 pm", now)));
        // Today, the next one coming.
        long today = midnight(now);
        assertArrayEquals(new int[]{6, 19, 0}, dayHourMinute(TimeParser.resolveOnDay(today, "today at 7", now)));
        // Today, already past: tomorrow.
        assertArrayEquals(new int[]{7, 9, 0}, dayHourMinute(TimeParser.resolveOnDay(today, "today at 9 am", now)));
        // "on friday at 9 am", said on Friday afternoon: next Friday, not tomorrow.
        assertArrayEquals(new int[]{13, 9, 0}, dayHourMinute(TimeParser.resolveOnDay(today, "on friday at 9 am", now)));
        assertEquals(-1, TimeParser.resolveOnDay(tomorrow, "tomorrow", now));
    }

    @Test
    public void spokenDurations() {
        assertEquals(3600, TimeParser.parseDurationSeconds("remind me in an hour"));
        assertEquals(1800, TimeParser.parseDurationSeconds("in half an hour"));
        assertEquals(5400, TimeParser.parseDurationSeconds("in an hour and a half"));
        assertEquals(5400, TimeParser.parseDurationSeconds("timer for 1.5 hours"));
        assertEquals(60, TimeParser.parseDurationSeconds("in a minute"));
        assertEquals(7200, TimeParser.parseDurationSeconds("in two hours"));
        assertEquals(900, TimeParser.parseDurationSeconds("fifteen minutes"));
        assertEquals(120, TimeParser.parseDurationSeconds("a couple of minutes"));
        assertEquals(-1, TimeParser.parseDurationSeconds("remind me to call the one guy"));
    }

    @Test
    public void stripsTheNewPhrases() {
        assertEquals("take medicine", TimeParser.stripTimePhrases("take medicine in half an hour"));
        assertEquals("call amma", TimeParser.stripTimePhrases("call amma at noon"));
        assertEquals("call amma", TimeParser.stripTimePhrases("call amma at 7 in the evening"));
        assertEquals("pay rent", TimeParser.stripTimePhrases("pay rent at half past 7"));
        assertEquals("check the oven", TimeParser.stripTimePhrases("check the oven in two hours"));
        // Prepositions that belong to the task stay.
        assertEquals("buy milk at the store", TimeParser.stripTimePhrases("buy milk at the store at 5 pm"));
        assertEquals("put the files in the bag", TimeParser.stripTimePhrases("put the files in the bag in 10 minutes"));
        assertEquals("pay for the movie", TimeParser.stripTimePhrases("pay for the movie tomorrow"));
        assertEquals("அம்மாவுக்கு போன் பண்ணு", TimeParser.stripTimePhrases("அம்மாவுக்கு 6 மணிக்கு போன் பண்ணு"));
    }
}
