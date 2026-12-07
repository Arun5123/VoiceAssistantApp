package com.example.voiceassistant.features.briefing;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class ContactDatesTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 10, 30); // a Friday

    @Test
    public void parsesFormats() {
        assertArrayEquals(new int[]{0, 5, 14}, ContactDates.parse("--05-14"));
        assertArrayEquals(new int[]{1990, 5, 14}, ContactDates.parse("1990-05-14"));
        assertArrayEquals(new int[]{1990, 5, 14}, ContactDates.parse("1990-05-14T00:00:00.000Z"));
        assertArrayEquals(new int[]{1990, 5, 14}, ContactDates.parse("19900514"));
        assertArrayEquals(new int[]{1990, 5, 14}, ContactDates.parse("14/05/1990"));
        assertArrayEquals(new int[]{1990, 5, 14}, ContactDates.parse("05/14/1990"));
        assertArrayEquals(new int[]{0, 5, 14}, ContactDates.parse("1604-05-14")); // Google's "no year"
        assertArrayEquals(new int[]{0, 2, 29}, ContactDates.parse("--02-29"));
        assertNull(ContactDates.parse("2020-02-30"));
        assertNull(ContactDates.parse("next tuesday"));
        assertNull(ContactDates.parse(null));
    }

    @Test
    public void nextOccurrence() {
        assertEquals(LocalDate.of(2026, 10, 30), ContactDates.nextOccurrence(10, 30, TODAY));
        assertEquals(LocalDate.of(2027, 5, 14), ContactDates.nextOccurrence(5, 14, TODAY));
        assertEquals(LocalDate.of(2027, 2, 28), ContactDates.nextOccurrence(2, 29, TODAY));
        assertEquals(LocalDate.of(2028, 2, 29), ContactDates.nextOccurrence(2, 29, LocalDate.of(2027, 3, 1)));
    }

    @Test
    public void upcomingAndAge() {
        ContactDates.Upcoming u = ContactDates.upcoming(entry("Ravi Kumar", ContactDates.BIRTHDAY, 10, 31, 1990), TODAY);
        assertEquals(1, u.days);
        assertEquals(36, u.years);
        assertEquals(-1, ContactDates.upcoming(entry("Priya", ContactDates.BIRTHDAY, 10, 31, 0), TODAY).years);
    }

    @Test
    public void withinSortsAndFilters() {
        List<ContactDates.Entry> all = Arrays.asList(
                entry("Zara", ContactDates.BIRTHDAY, 11, 3, 0),
                entry("Ravi", ContactDates.BIRTHDAY, 10, 30, 1990),
                entry("Kumar", ContactDates.ANNIVERSARY, 10, 30, 2010),
                entry("Anand", ContactDates.BIRTHDAY, 12, 25, 0));
        List<ContactDates.Upcoming> week = ContactDates.within(all, TODAY, 0, 6, ContactDates.BIRTHDAY);
        assertEquals(2, week.size());
        assertEquals("Ravi", week.get(0).entry.name);
        assertEquals("Zara", week.get(1).entry.name);
        assertEquals(2, ContactDates.within(all, TODAY, 0, 0, -1).size());
    }

    @Test
    public void spokenReplies() {
        List<ContactDates.Upcoming> list = ContactDates.within(Arrays.asList(
                entry("Ravi", ContactDates.BIRTHDAY, 10, 30, 1990),
                entry("Zara", ContactDates.BIRTHDAY, 11, 3, 0)), TODAY, 0, 6, ContactDates.BIRTHDAY);
        assertEquals("Birthdays this week: Ravi today, turning 36; Zara on Tuesday, 3 November.",
                ContactDates.listReply(list, ContactDates.BIRTHDAY, "this week", false, 6));
        assertEquals("No birthdays in your contacts today.",
                ContactDates.listReply(Collections.emptyList(), ContactDates.BIRTHDAY, "today", false, 6));
        assertTrue(ContactDates.listReply(list, ContactDates.BIRTHDAY, "இந்த வாரம்", true, 6).startsWith("இந்த வாரம் பிறந்தநாட்கள்: Ravi - இன்று (36 வயது)"));

        ContactDates.Upcoming may = ContactDates.upcoming(entry("Priya", ContactDates.BIRTHDAY, 5, 14, 1990), TODAY);
        assertEquals("Priya's birthday is on 14 May, in 196 days. Turning 37.", ContactDates.personReply(may, false));
        ContactDates.Upcoming today = ContactDates.upcoming(entry("Kumar", ContactDates.ANNIVERSARY, 10, 30, 2010), TODAY);
        assertEquals("It's Kumar's anniversary today! That's 16 years together.", ContactDates.personReply(today, false));
    }

    @Test
    public void wishes() {
        assertEquals("Ravi", ContactDates.firstName("Ravi Kumar"));
        assertEquals("Ravi", ContactDates.firstName("S. Ravi"));
        assertEquals("Happy birthday Ravi! Wishing you a wonderful year ahead.",
                ContactDates.wishText("Ravi Kumar", ContactDates.BIRTHDAY));
        assertTrue(ContactDates.wishText("Kumar", ContactDates.ANNIVERSARY).startsWith("Happy anniversary Kumar!"));
    }

    private static ContactDates.Entry entry(String name, int kind, int month, int day, int year) {
        return new ContactDates.Entry(name.toLowerCase(), name, kind, month, day, year);
    }
}
