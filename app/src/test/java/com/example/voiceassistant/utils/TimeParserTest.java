package com.example.voiceassistant.utils;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.Calendar;

public class TimeParserTest {
    @Test
    public void parsesEnglishClockTimes() {
        assertArrayEquals(new int[]{18, 30}, TimeParser.parseClockTime("wake me at 6:30 pm"));
        assertArrayEquals(new int[]{7, 0}, TimeParser.parseClockTime("alarm 7 a.m"));
        assertArrayEquals(new int[]{0, 15}, TimeParser.parseClockTime("12:15 am"));
        assertArrayEquals(new int[]{12, 0}, TimeParser.parseClockTime("12 pm"));
        assertArrayEquals(new int[]{21, 45}, TimeParser.parseClockTime("at 21:45"));
        assertArrayEquals(new int[]{5, 0}, TimeParser.parseClockTime("remind me at 5"));
    }

    @Test
    public void parsesTamilClockTimes() {
        assertArrayEquals(new int[]{6, 0}, TimeParser.parseClockTime("காலை 6 மணிக்கு அலாரம் வை"));
        assertArrayEquals(new int[]{17, 30}, TimeParser.parseClockTime("மாலை 5:30 மணிக்கு"));
        assertArrayEquals(new int[]{21, 0}, TimeParser.parseClockTime("இரவு 9 மணி"));
    }

    @Test
    public void rejectsInvalidTimes() {
        assertNull(TimeParser.parseClockTime("13 pm"));
        assertNull(TimeParser.parseClockTime("call ravi"));
    }

    @Test
    public void parsesDurations() {
        assertEquals(600, TimeParser.parseDurationSeconds("timer for 10 minutes"));
        assertEquals(5400, TimeParser.parseDurationSeconds("1 hour 30 minutes"));
        assertEquals(300, TimeParser.parseDurationSeconds("5 நிமிடம் டைமர்"));
        assertEquals(45, TimeParser.parseDurationSeconds("45 seconds"));
        assertEquals(-1, TimeParser.parseDurationSeconds("set a timer"));
    }

    @Test
    public void clockTimeInThePastMeansTomorrow() {
        Calendar now = Calendar.getInstance();
        now.set(2026, Calendar.OCTOBER, 30, 20, 0, 0);
        long trigger = TimeParser.resolveTriggerMillis("at 7 pm", now.getTimeInMillis());
        Calendar t = Calendar.getInstance();
        t.setTimeInMillis(trigger);
        assertEquals(31, t.get(Calendar.DAY_OF_MONTH));
        assertEquals(19, t.get(Calendar.HOUR_OF_DAY));
    }

    @Test
    public void durationCountsFromNow() {
        assertEquals(1000L + 600_000L, TimeParser.resolveTriggerMillis("in 10 minutes", 1000L));
    }

    @Test
    public void stripsTimePhrasesFromReminderText() {
        assertEquals("to pay the bill", TimeParser.stripTimePhrases("to pay the bill at 7 pm"));
        assertEquals("call amma", TimeParser.stripTimePhrases("call amma in 10 minutes"));
    }
}
