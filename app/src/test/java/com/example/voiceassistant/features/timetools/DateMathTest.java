package com.example.voiceassistant.features.timetools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;

public class DateMathTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 10, 30); // a Friday

    private static DateMath.Query q(String s) {
        return DateMath.parse(s, TODAY);
    }

    private static String en(String s) {
        DateMath.Query q = q(s);
        assertNotNull("no parse: " + s, q);
        Phrase p = DateMath.answer(q, TODAY);
        assertNotNull("no answer: " + s, p);
        return p.english;
    }

    @Test
    public void weekdayOfDate() {
        assertEquals("15 August 2027 is a Sunday.", en("what day is 15 august 2027"));
        assertEquals("26 January 1950 was a Thursday.", en("what day was 26 january 1950"));
        assertEquals("25 December 2026 is a Friday.", en("which day is december 25th 2026"));
        assertEquals("15 August 2027 is a Sunday.", en("what day of the week is 15/08/2027"));
        assertEquals("Tomorrow is Saturday, 31 October 2026.", en("what day is tomorrow"));
        assertEquals("Next Friday is 6 November 2026.", en("what date is next friday"));
    }

    @Test
    public void builtInDateStaysBuiltIn() {
        assertNull(q("what day is today"));
        assertNull(q("what's the date"));
        assertNull(q("what's the date today"));
        assertNull(q("what day is it"));
    }

    @Test
    public void offsets() {
        assertEquals("45 days from today is Monday, 14 December 2026.", en("what's the date 45 days from today"));
        assertEquals("100 days ago was Wednesday, 22 July 2026.", en("what was the date 100 days ago"));
        assertEquals("3 weeks from today is Friday, 20 November 2026.", en("what day will it be in three weeks"));
        assertEquals("45 days from today is Monday, 14 December 2026.", en("what is forty five days from today"));
        assertEquals("90 days after 1 January 2027 is Thursday, 1 April 2027.",
                en("what's the date 90 days after 1 january 2027"));
        assertEquals("1 month from today is Monday, 30 November 2026.", en("what's the date a month from now"));
    }

    @Test
    public void between() {
        assertEquals("There are 25 days between 1 January 2026 and 26 January 2026, or 26 if you count both days.",
                en("how many days between 1 january and 26 january"));
        assertEquals("There are 56 days between 30 October 2026 and 25 December 2026, or 57 if you count both days.",
                en("how many days are there from today to christmas"));
        assertTrue(en("how many weeks between 1 january 2027 and 1 march 2027").contains("8 weeks and 3 days"));
    }

    @Test
    public void countdowns() {
        assertEquals("There are 56 days to go until Christmas. It falls on Friday, 25 December 2026.",
                en("how many days until christmas"));
        assertEquals("There are 56 days to go until 25 December 2026. It falls on Friday, 25 December 2026.",
                en("how many days until 25 december"));
        assertTrue(en("how many days until new year").startsWith("There are 63 days to go until New Year"));
        assertTrue(en("how many days left for pongal").contains("Friday, 15 January 2027"));
        assertTrue(en("how many more days for deepavali").startsWith("There are 9 days to go until Diwali"));
        assertTrue(en("how many days until independence day").contains("15 August 2027"));
        assertTrue(en("how many days until republic day").contains("26 January 2027"));
        assertTrue(en("how many days until tamil new year").contains("14 April 2027"));
        assertTrue(en("how many weeks until christmas").contains("8 weeks"));
        assertTrue(en("countdown to vinayagar chathurthi").contains("4 September 2027"));
        assertTrue(en("how many days until ramzan").contains("moon sighting"));
        assertTrue(en("how many days until halloween").startsWith("Halloween is tomorrow"));
    }

    @Test
    public void unknownYearIsAdmitted() {
        DateMath.Query qq = q("how many days until diwali 2040");
        assertNotNull(qq);
        assertNull(DateMath.answer(qq, TODAY));
        assertEquals("Sorry, I don't have a confirmed date for Diwali in 2040 yet.",
                DateMath.unknownOccasion(qq.occasion(), 2040).english);
        assertNull(DateMath.answer(q("when is karthigai deepam"), TODAY));
    }

    @Test
    public void since() {
        assertEquals("It's been 302 days since 1 January 2026. That was Thursday, 1 January 2026.",
                en("how many days since 1 january"));
        assertTrue(en("how long has it been since diwali").contains("20 October 2025"));
        assertTrue(en("how many days ago was 15 august 2025").startsWith("It's been 441 days"));
        assertEquals("It's been 79 years, 2 months and 15 days since the first Independence Day on 15 August 1947.",
                en("how many years since independence"));
    }

    @Test
    public void when() {
        assertEquals("Diwali is on Sunday, 8 November 2026, 9 days from now.", en("when is diwali"));
        assertEquals("Pongal is on Friday, 15 January 2027, 77 days from now.", en("when is pongal"));
        assertTrue(en("what day is christmas 2027").startsWith("Christmas is on Saturday, 25 December 2027"));
        assertTrue(en("when is mother's day next year").contains("9 May 2027"));
        assertTrue(en("when is good friday").contains("26 March 2027"));
    }

    @Test
    public void age() {
        assertEquals("You'll turn 35 in 2030, so you'll be 34 or 35 depending on your birthday.",
                en("how old will i be in 2030 if i was born in 1995"));
        assertEquals("You'll turn 35 in 2030, so you'll be 34 or 35 depending on your birthday.",
                en("if i was born in 1995 how old will i be in 2030"));
        assertEquals("You're 36 years old: 36 years, 7 months and 15 days.",
                en("how old am i if i was born on 15 march 1990"));
        assertTrue(en("how old am i if i was born in 1995").startsWith("You turn 31 this year"));
        assertTrue(en("how old is my son if he was born in 2015").startsWith("They turn 11 this year"));
    }

    @Test
    public void notOurs() {
        assertNull(q("remind me in 10 days to pay rent"));
        assertNull(q("what's the weather 3 days from now"));
        assertNull(q("what happened 100 years ago"));
        assertNull(q("tell me about republic day"));
        assertNull(q("why is diwali celebrated"));
        assertNull(q("add a meeting on 15 august"));
        assertNull(q("remember that diwali is on 8 november"));
        assertNull(q("note down christmas shopping on 20 december"));
        assertNull(q("how long has it been"));
        assertNull(q("set a timer for 5 minutes"));
        assertNull(q("what is the capital of france"));
        assertNull(q("how many days are there in a year"));
    }

    @Test
    public void numberWordsAndDates() {
        assertEquals("45 days", NumberWords.toDigits("forty five days"));
        assertEquals("1 week from now", NumberWords.toDigits("a week from now"));
        assertEquals("105", NumberWords.toDigits("one hundred and five"));
        assertEquals("2 weeks", NumberWords.toDigits("a fortnight"));
        assertEquals(2, DateText.findAll("between pongal and diwali", TODAY).size());
        assertEquals(LocalDate.of(2026, 11, 6),
                DateText.resolve(DateText.findAll("next friday", TODAY).get(0), TODAY, true));
        assertTrue(DateText.findAll("may i know", TODAY).isEmpty());
    }

    @Test
    public void occasionsData() {
        assertEquals(LocalDate.of(2026, 4, 5), Occasions.easter(2026));
        assertEquals(LocalDate.of(2027, 3, 28), Occasions.easter(2027));
        assertEquals(LocalDate.of(2027, 1, 14), Occasions.dateIn(Occasions.get("bhogi"), 2027));
        assertNull(Occasions.dateIn(Occasions.get("diwali"), 2040));
        String ics = "BEGIN:VCALENDAR\r\nBEGIN:VEVENT\r\nDTSTART;VALUE=DATE:20401104\r\nSUMMARY:Diwali/Deepavali\r\n"
                + "END:VEVENT\r\nBEGIN:VEVENT\r\nDTSTART;VALUE=DATE:20261231\r\nSUMMARY:Diwali/Deepavali\r\nEND:VEVENT\r\n"
                + "END:VCALENDAR\r\n";
        assertEquals(1, Occasions.addFromIcs(ics));
        assertEquals(LocalDate.of(2040, 11, 4), Occasions.dateIn(Occasions.get("diwali"), 2040));
        // Verified dates are never overwritten by the feed.
        assertEquals(LocalDate.of(2026, 11, 8), Occasions.dateIn(Occasions.get("diwali"), 2026));
    }
}
