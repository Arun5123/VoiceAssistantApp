package com.example.voiceassistant.features.photos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;

public class OnThisDayTest {
    /** Tuesday 10 November 2026, 8:25 AM. */
    private static long now() {
        Calendar c = Calendar.getInstance();
        c.set(2026, Calendar.NOVEMBER, 10, 8, 25, 0);
        return c.getTimeInMillis();
    }

    private static int[] ymd(long millis) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(millis);
        return new int[]{c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)};
    }

    @Test
    public void datesYearsBack() {
        long[] r = OnThisDay.dayRange(now(), 2);
        assertEquals(2024, ymd(r[0])[0]);
        assertEquals(10, ymd(r[0])[2]);
        assertEquals(11, ymd(r[1])[2]);
        Calendar then = Calendar.getInstance();
        then.set(2021, Calendar.NOVEMBER, 10, 18, 0, 0);
        assertEquals(5, OnThisDay.sameDateYearsAgo(then.getTimeInMillis(), now()));
        then.set(2021, Calendar.NOVEMBER, 11, 18, 0, 0);
        assertEquals(0, OnThisDay.sameDateYearsAgo(then.getTimeInMillis(), now()));
    }

    @Test
    public void pastDatesKnowYearsAgo() {
        assertEquals(1, PastDates.yearsAgo("from this day last year"));
        assertEquals(2, PastDates.yearsAgo("on this day two years ago"));
        assertEquals(1, PastDates.yearsAgo("a year ago today"));
        long[] r = PastDates.range("from this day last year", now());
        assertEquals(2025, ymd(r[0])[0]);
        assertEquals(10, ymd(r[0])[2]);
        assertEquals(11, ymd(r[1])[2]);
        r = PastDates.range("from 3 years ago", now());
        assertEquals(7, ymd(r[0])[2]); // the week around it
        assertTrue(new PhotoSearchFeature().matches("show me photos from this day last year"));
    }

    @Test
    public void speaksTheSummary() {
        OnThisDay.Year one = new OnThisDay.Year(1);
        one.photos.addAll(Arrays.asList(1L, 2L, 3L));
        one.writings.add("Had a lovely day at the beach.");
        OnThisDay.Year five = new OnThisDay.Year(5);
        five.photos.add(9L);
        String s = OnThisDay.summary(Arrays.asList(one, five), false, true);
        assertEquals("On this day: 3 photos from a year ago and 1 from 5 years ago. A year ago you wrote: Had a lovely day at the beach.", s);
        assertFalse(OnThisDay.summary(Arrays.asList(one, five), false, false).contains("beach"));
        assertTrue(OnThisDay.summary(Collections.emptyList(), false, true).startsWith("Nothing from this day"));
        assertEquals("Good morning! A year ago today you took 3 photos, and there are more from other years. Want to see them?",
                OnThisDay.morningLine(Arrays.asList(one, five), false));
        assertNull(OnThisDay.morningLine(Collections.emptyList(), false));
        assertEquals(4, OnThisDay.photoIds(Arrays.asList(one, five)).length);
    }

    @Test
    public void matchesOnThisDayOnly() {
        OnThisDayFeature f = new OnThisDayFeature();
        assertTrue(f.matches("on this day"));
        assertTrue(f.matches("show me my memories from this day"));
        assertTrue(f.matches("on this day last year"));
        assertTrue(f.matches("what was i doing this day last year"));
        assertTrue(f.matches("stop the on this day mentions"));
        assertFalse(f.matches("what happened on this day in history"));
        assertFalse(f.matches("who was born on this day"));
        assertFalse(f.matches("show me photos from this day last year")); // the photo search's
    }
}
