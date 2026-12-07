package com.example.voiceassistant.features.followups;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Deadlines in English, Tanglish and Tamil, against a fixed "now": Wednesday 11 Nov 2026, 10:00. */
public class DueParserTest {
    static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 11, 10, 0);

    private static LocalDateTime at(String text) {
        Due d = DueParser.parse(text, NOW);
        assertNotNull("no due in: " + text, d);
        return d.at;
    }

    private static void assertEquals(Object want, Object got) {
        org.junit.Assert.assertEquals(want, got);
    }

    private static LocalDateTime day(int month, int day, int hour, int minute) {
        return LocalDateTime.of(2026, month, day, hour, minute);
    }

    @Test
    public void todayAndTonight() {
        assertEquals(day(11, 11, 19, 0), at("I'll send it today"));
        assertEquals(day(11, 11, 21, 0), at("will call tonight"));
        assertEquals(day(11, 11, 19, 0), at("this evening"));
        assertEquals(day(11, 11, 19, 0), at("by EOD"));
        assertEquals(day(11, 11, 19, 0), at("inniku anupuren"));
        assertEquals(day(11, 11, 19, 0), at("இன்னைக்கு அனுப்புறேன்"));
    }

    @Test
    public void tomorrowInEveryLanguage() {
        for (String s : new String[]{"tomorrow", "tmrw", "by tmr", "naalaiku", "nalaikku", "நாளைக்கு", "நாளை"}) {
            assertEquals(day(11, 12, 19, 0), at("send " + s), s);
        }
        assertEquals(day(11, 12, 12, 0), at("tomorrow morning"));
        assertEquals(day(11, 12, 17, 0), at("tomorrow 5 pm"));
        assertEquals(day(11, 12, 17, 0), at("tomorrow evening at 5"));
        assertEquals(day(11, 13, 19, 0), at("day after tomorrow"));
        assertEquals(day(11, 13, 19, 0), at("நாளை மறுநாள்"));
    }

    @Test
    public void weekdays() {
        assertEquals(day(11, 13, 19, 0), at("by Friday"));
        assertEquals(day(11, 13, 19, 0), at("on friday"));
        assertEquals(day(11, 13, 19, 0), at("by fri"));
        assertEquals(day(11, 13, 19, 0), at("velli kulla"));
        assertEquals(day(11, 13, 19, 0), at("வெள்ளிக்குள்"));
        assertEquals(day(11, 16, 19, 0), at("monday"));
        assertEquals(day(11, 16, 19, 0), at("next monday"), "next monday is already next week");
        assertEquals(day(11, 20, 19, 0), at("next friday"));
        assertEquals(day(11, 11, 19, 0), at("by wednesday"));
        assertEquals(day(11, 14, 19, 0), at("saturday"));
        assertEquals(day(11, 15, 11, 0), at("sunday 11 am"));
    }

    private static void assertEquals(LocalDateTime want, LocalDateTime got, String why) {
        org.junit.Assert.assertEquals(why, want, got);
    }

    @Test
    public void shortWeekdayNamesNeedAPreposition() {
        assertNull(DueParser.parse("we sat together", NOW));
        assertNull(DueParser.parse("the sun is hot", NOW));
    }

    @Test
    public void daysOfTheMonth() {
        assertEquals(day(12, 5, 19, 0), at("payment by 5th"));
        assertEquals(day(11, 15, 19, 0), at("by 15th"));
        assertEquals(day(11, 30, 19, 0), at("on the 31st"));
        assertEquals(day(11, 20, 19, 0), at("20th November"));
        assertEquals(day(12, 2, 19, 0), at("on Dec 2"));
        assertEquals(day(11, 25, 19, 0), at("25/11"));
        assertEquals(day(12, 5, 19, 0), at("5aam thethi"));
        assertEquals(day(11, 18, 19, 0), at("18 தேதி"));
        org.junit.Assert.assertEquals(LocalDate.of(2027, 1, 3), at("3rd jan").toLocalDate());
    }

    @Test
    public void weeksAndMonths() {
        assertEquals(day(11, 20, 19, 0), at("next week"));
        assertEquals(day(11, 20, 19, 0), at("adutha vaaram"));
        assertEquals(day(11, 20, 19, 0), at("அடுத்த வாரம்"));
        assertEquals(day(11, 13, 19, 0), at("this week"));
        assertEquals(day(11, 13, 19, 0), at("by end of the week"));
        assertEquals(day(11, 14, 19, 0), at("by the weekend"));
        assertEquals(day(11, 30, 19, 0), at("month end"));
        assertEquals(day(12, 7, 19, 0), at("next month"));
    }

    @Test
    public void relativeTimes() {
        assertEquals(day(11, 13, 19, 0), at("in 2 days"));
        assertEquals(day(11, 11, 11, 0), at("in an hour"));
        assertEquals(day(11, 11, 10, 30), at("in half an hour"));
        assertEquals(day(11, 11, 10, 20), at("within 20 minutes"));
        assertEquals(day(11, 18, 19, 0), at("in a week"));
        assertEquals(day(11, 14, 19, 0), at("3 naal la"));
        assertTrue(DueParser.parse("in 2 hours", NOW).timed);
    }

    @Test
    public void clockTimes() {
        assertEquals(day(11, 11, 17, 0), at("by 5 pm"));
        assertEquals(day(11, 11, 17, 0), at("by 5"));
        assertEquals(day(11, 11, 18, 30), at("at 6:30"));
        assertEquals(day(11, 11, 18, 30), at("at 6.30 pm"));
        assertEquals(day(11, 11, 17, 0), at("5 manikku"));
        assertEquals(day(11, 11, 16, 0), at("4 மணிக்கு"));
        assertEquals(day(11, 12, 9, 0), at("at 9 am"), "9 am has passed today, so tomorrow");
        Due d = DueParser.parse("by 5 pm", NOW);
        assertTrue(d.timed);
        org.junit.Assert.assertEquals(day(11, 11, 17, 30), d.checkAt());
    }

    @Test
    public void partsOfTheDay() {
        assertEquals(day(11, 11, 19, 0), at("evening"));
        assertEquals(day(11, 11, 19, 0), at("saayangalam"));
        assertEquals(day(11, 11, 15, 0), at("afternoon"));
        assertEquals(day(11, 11, 12, 0), at("by noon"));
    }

    @Test
    public void vagueTimes() {
        Due later = DueParser.parse("will call later", NOW);
        assertNotNull(later);
        assertTrue(later.vague);
        org.junit.Assert.assertEquals(day(11, 11, 13, 0), later.at);
        org.junit.Assert.assertEquals(day(11, 11, 11, 0), at("asap"));
        org.junit.Assert.assertEquals(day(11, 11, 13, 0), at("apram anupuren"));
    }

    @Test
    public void todayAfterTheEveningGivesTwoHours() {
        LocalDateTime late = LocalDateTime.of(2026, 11, 11, 20, 15);
        Due d = DueParser.parse("I'll send it today", late);
        org.junit.Assert.assertEquals(LocalDateTime.of(2026, 11, 11, 22, 15), d.at);
    }

    @Test
    public void noTimeAtAll() {
        assertNull(DueParser.parse("I'll send the document", NOW));
        assertNull(DueParser.parse("thanks da", NOW));
        assertNull(DueParser.parse("", NOW));
        assertNull(DueParser.parse(null, NOW));
        assertFalse(DueParser.parse("by friday", NOW).timed);
    }

    @Test
    public void nextWeekdayRule() {
        LocalDate monday = LocalDate.of(2026, 11, 9);
        org.junit.Assert.assertEquals(LocalDate.of(2026, 11, 20), DueParser.onWeekday(monday, DayOfWeek.FRIDAY, true));
        LocalDate saturday = LocalDate.of(2026, 11, 14);
        org.junit.Assert.assertEquals(LocalDate.of(2026, 11, 20), DueParser.onWeekday(saturday, DayOfWeek.FRIDAY, true));
        org.junit.Assert.assertEquals(LocalDate.of(2026, 11, 16), DueParser.onWeekday(monday, DayOfWeek.MONDAY, true));
    }
}
