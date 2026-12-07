package com.example.voiceassistant.assist;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

/** Batch-7 bug hunt in calendar, calls, jokes and voice notes. Pure JVM, Indian time. */
public class AssistBugsTest {
    private TimeZone saved;

    @Before
    public void india() {
        saved = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"));
    }

    @After
    public void restore() {
        TimeZone.setDefault(saved);
    }

    private static long at(int y, int m, int d, int h, int min) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(y, m, d, h, min, 0);
        return c.getTimeInMillis();
    }

    private static Calendar cal(long millis) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(millis);
        return c;
    }

    // ------------------------------------------------------------------ dates

    @Test
    public void bareHourOnANamedDayIsDaytime() {
        long now = at(2026, Calendar.NOVEMBER, 9, 10, 0);
        // Was 3 AM: "meeting tomorrow at 3" must be 3 PM.
        assertEquals(15, cal(DateParser.parseDateTime("meeting with ravi tomorrow at 3", now)).get(Calendar.HOUR_OF_DAY));
        assertEquals(9, cal(DateParser.parseDateTime("dentist tomorrow at 9", now)).get(Calendar.HOUR_OF_DAY));
        // Today, "at 4" said at 10 AM is 4 PM (the next one coming).
        Calendar today = cal(DateParser.parseDateTime("call at 4", now));
        assertEquals(9, today.get(Calendar.DAY_OF_MONTH));
        assertEquals(16, today.get(Calendar.HOUR_OF_DAY));
    }

    @Test
    public void namedDateStaysEvenWhenTimeHasPassed() {
        long now = at(2026, Calendar.DECEMBER, 18, 11, 0);
        Calendar c = cal(DateParser.parseDateTime("doctor on 18 december at 9 am", now));
        assertEquals(18, c.get(Calendar.DAY_OF_MONTH));
        assertEquals(2026, c.get(Calendar.YEAR));
        assertEquals(9, c.get(Calendar.HOUR_OF_DAY));
        // A weekday that is today and already past means next week.
        long fri = at(2026, Calendar.NOVEMBER, 13, 15, 0); // Friday afternoon
        assertEquals(20, cal(DateParser.parseDateTime("gym on friday at 9 am", fri)).get(Calendar.DAY_OF_MONTH));
    }

    @Test
    public void pastDateMeansNextYear() {
        long now = at(2026, Calendar.NOVEMBER, 9, 10, 0);
        Calendar jan = cal(DateParser.parseDay("on 5 january", now));
        assertEquals(2027, jan.get(Calendar.YEAR));
        assertEquals(Calendar.JANUARY, jan.get(Calendar.MONTH));
        assertEquals(5, jan.get(Calendar.DAY_OF_MONTH));
        Calendar dec = cal(DateParser.parseDay("mark on the calendar on 18 december", now));
        assertEquals(2026, dec.get(Calendar.YEAR));
        assertEquals(18, dec.get(Calendar.DAY_OF_MONTH));
        // Today counts as this year.
        assertEquals(2026, cal(DateParser.parseDay("9 november", now)).get(Calendar.YEAR));
    }

    @Test
    public void monthChangeDoesNotRollOver() {
        // On 31 October, "30 November" became 30 December (setting November on the 31st rolled over).
        long now = at(2026, Calendar.OCTOBER, 31, 10, 0);
        Calendar c = cal(DateParser.parseDay("party on 30 november", now));
        assertEquals(Calendar.NOVEMBER, c.get(Calendar.MONTH));
        assertEquals(30, c.get(Calendar.DAY_OF_MONTH));
        // 29 February: the next leap year.
        Calendar leap = cal(DateParser.parseDay("29 february", now));
        assertEquals(2028, leap.get(Calendar.YEAR));
        assertEquals(29, leap.get(Calendar.DAY_OF_MONTH));
        assertEquals(-1, DateParser.parseDay("31 february", now));
    }

    @Test
    public void explicitYearAndTamilMonths() {
        long now = at(2026, Calendar.NOVEMBER, 9, 10, 0);
        Calendar y = cal(DateParser.parseDay("wedding on 18 december 2027", now));
        assertEquals(2027, y.get(Calendar.YEAR));
        assertEquals("wedding", DateParser.stripDateWords("wedding on 18 december 2027"));
        Calendar ta = cal(DateParser.parseDay("டிசம்பர் 18 டாக்டர்", now));
        assertEquals(Calendar.DECEMBER, ta.get(Calendar.MONTH));
        assertEquals(18, ta.get(Calendar.DAY_OF_MONTH));
        // "18 marriage" is not 18 March.
        assertEquals(-1, DateParser.parseDay("my 18 marriage anniversary", now));
    }

    @Test
    public void answeringWhatTimeWithABareNumber() {
        long now = at(2026, Calendar.NOVEMBER, 9, 10, 0);
        long day = DateParser.parseDay("18 december", now);
        Calendar c = cal(DateParser.atTimeOnDay(day, "10", false, now));
        assertEquals(18, c.get(Calendar.DAY_OF_MONTH));
        assertEquals(10, c.get(Calendar.HOUR_OF_DAY));
        assertEquals(15, cal(DateParser.atTimeOnDay(day, "3", false, now)).get(Calendar.HOUR_OF_DAY));
        assertEquals(-1, DateParser.atTimeOnDay(day, "all day please", false, now));
    }

    @Test
    public void describesDaysAcrossYearsAndLeapYears() {
        // 31 Dec 2028 is day 366: the old 365-a-year arithmetic called 1 Jan 2029 "today".
        long now = at(2028, Calendar.DECEMBER, 31, 9, 0);
        assertEquals(1, CalendarFlow.daysFromToday(at(2029, Calendar.JANUARY, 1, 0, 0), now));
        assertEquals("tomorrow", CalendarFlow.describeDay(false, at(2029, Calendar.JANUARY, 1, 0, 0), now));
        assertEquals("today", CalendarFlow.describeDay(false, at(2028, Calendar.DECEMBER, 31, 23, 0), now));
        long nov = at(2026, Calendar.NOVEMBER, 9, 10, 0);
        assertEquals("Friday 18 December", CalendarFlow.describeDay(false, at(2026, Calendar.DECEMBER, 18, 0, 0), nov));
        assertEquals("Wednesday 20 October 2027", CalendarFlow.describeDay(false, at(2027, Calendar.OCTOBER, 20, 0, 0), nov));
    }

    // ------------------------------------------------------------------ calendar listing

    @Test
    public void allDayEventsStayOnTheirOwnDayInIndia() {
        long utcDec18 = 1797552000000L; // 18 Dec 2026 00:00 UTC (05:30 IST)
        Calendar check = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        check.setTimeInMillis(utcDec18);
        assertEquals(18, check.get(Calendar.DAY_OF_MONTH));
        long end = utcDec18 + 86_400_000L;
        long dec17 = at(2026, Calendar.DECEMBER, 17, 0, 0), dec18 = at(2026, Calendar.DECEMBER, 18, 0, 0),
                dec19 = at(2026, Calendar.DECEMBER, 19, 0, 0), dec20 = at(2026, Calendar.DECEMBER, 20, 0, 0);
        assertTrue(CalendarHelper.overlaps(utcDec18, end, true, dec18, dec19));
        // Was listed on the 19th too (the 18th's UTC day runs until 05:30 IST on the 19th).
        assertFalse(CalendarHelper.overlaps(utcDec18, end, true, dec19, dec20));
        assertFalse(CalendarHelper.overlaps(utcDec18, end, true, dec17, dec18));
        assertEquals(dec18, CalendarHelper.localMidnightOfUtcDay(utcDec18));
        // A timed event by its instants.
        long tenAm = at(2026, Calendar.DECEMBER, 18, 10, 0);
        assertTrue(CalendarHelper.overlaps(tenAm, tenAm + 3_600_000L, false, dec18, dec19));
        assertFalse(CalendarHelper.overlaps(tenAm, tenAm + 3_600_000L, false, dec19, dec20));
    }

    // ------------------------------------------------------------------ calls

    @Test
    public void refusalNeverAnswersTheCall() {
        assertEquals(CallAnnouncer.Choice.REJECT, CallAnnouncer.choice("don't answer", false, true));
        assertEquals(CallAnnouncer.Choice.REJECT, CallAnnouncer.choice("no don't pick up", false, true));
        assertEquals(CallAnnouncer.Choice.REJECT, CallAnnouncer.choice("do not answer it", false, false));
        assertEquals(CallAnnouncer.Choice.REJECT, CallAnnouncer.choice("எடுக்க வேண்டாம்", false, true));
        assertEquals(CallAnnouncer.Choice.REJECT, CallAnnouncer.choice("i'm busy, call back later", false, false));
        assertEquals(CallAnnouncer.Choice.ANSWER, CallAnnouncer.choice("answer it", false, false));
        assertEquals(CallAnnouncer.Choice.ANSWER, CallAnnouncer.choice("yes", true, false));
        assertEquals(CallAnnouncer.Choice.ANSWER, CallAnnouncer.choice("pick up", false, false));
        assertEquals(CallAnnouncer.Choice.OTHER, CallAnnouncer.choice("what's the weather", false, false));
    }

    @Test
    public void spokenNumberReadsDigits() {
        assertEquals("9 8 7 6 5 4 3 2 1 0", CallAnnouncer.spokenNumber("+91 98765 43210"));
    }

    // ------------------------------------------------------------------ jokes

    @Test
    public void jokeGuessMatchesWholeWordStarts() {
        JokeFlow.Joke golf = null, bear = null;
        for (JokeFlow.Joke j : JokeFlow.ENGLISH) {
            if (j.setup.contains("golfer")) golf = j;
            if (j.setup.contains("bear")) bear = j;
        }
        assertFalse(golf.guessed("i don't know the whole thing", null));
        assertTrue(golf.guessed("a hole in one", null));
        assertFalse(bear.guessed("that's an argument", null));
        assertTrue(bear.guessed("gummy bear", null));
        assertTrue(JokeFlow.ENGLISH[0].guessed("it lost its contacts", null));
    }

    // ------------------------------------------------------------------ voice notes

    @Test
    public void onlyRealVoiceNotesAreVoiceNotes() {
        assertTrue(WhatsAppVoice.isVoiceNoteText("🎤 Voice message (0:12)"));
        assertTrue(WhatsAppVoice.isVoiceNoteText("Ravi: 🎤 Voice message (1:05)"));
        assertTrue(WhatsAppVoice.isVoiceNoteText("Voice message"));
        assertTrue(WhatsAppVoice.isVoiceNoteText("🎵 Audio"));
        assertTrue(WhatsAppVoice.isVoiceNoteText("🎤 குரல் செய்தி (0:07)"));
        assertFalse(WhatsAppVoice.isVoiceNoteText("can you send me the audio file of the meeting"));
        assertFalse(WhatsAppVoice.isVoiceNoteText("உங்கள் குரல் நன்றாக இருந்தது"));
        assertFalse(WhatsAppVoice.isVoiceNoteText(null));
        assertEquals(0, WhatsAppVoice.seconds(null));
    }
}
