package com.example.voiceassistant.features.wishes;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.briefing.ContactDates;
import com.example.voiceassistant.models.Contact;

import org.junit.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class CelebrationsTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 10);

    private static ContactDates.Entry e(String id, String name, int kind, int month, int day, int year) {
        return new ContactDates.Entry(id, name, kind, month, day, year);
    }

    private static ContactDates.Upcoming u(ContactDates.Entry e) {
        return ContactDates.upcoming(e, TODAY);
    }

    @Test
    public void calendarTitles() {
        assertArrayEquals(new String[]{"Ravi Kumar", "b"}, Celebrations.fromCalendarTitle("Ravi Kumar's birthday"));
        assertArrayEquals(new String[]{"Priya", "b"}, Celebrations.fromCalendarTitle("Happy birthday Priya! 🎂"));
        assertArrayEquals(new String[]{"Karthik", "b"}, Celebrations.fromCalendarTitle("Birthday - Karthik"));
        assertArrayEquals(new String[]{"Anand", "a"}, Celebrations.fromCalendarTitle("Anand's wedding anniversary"));
        assertArrayEquals(new String[]{"அம்மா", "b"}, Celebrations.fromCalendarTitle("அம்மா பிறந்தநாள்"));
        assertNull(Celebrations.fromCalendarTitle("Team meeting"));
        assertNull(Celebrations.fromCalendarTitle("My birthday"));
        assertNull(Celebrations.fromCalendarTitle("Company anniversary"));
        assertNull(Celebrations.fromCalendarTitle("Work anniversary"));
    }

    @Test
    public void mergeDropsCalendarRepeats() {
        List<ContactDates.Entry> contacts = Collections.singletonList(e("1", "Ravi Kumar", ContactDates.BIRTHDAY, 11, 10, 1996));
        List<ContactDates.Entry> calendar = Arrays.asList(
                e("", "ravi kumar", ContactDates.BIRTHDAY, 11, 10, 0),
                e("", "Priya", ContactDates.BIRTHDAY, 11, 12, 0));
        List<ContactDates.Entry> merged = Celebrations.merge(contacts, calendar);
        assertEquals(2, merged.size());
        assertEquals("1", merged.get(0).contactId);
        assertEquals("Priya", merged.get(1).name);
    }

    @Test
    public void listReplies() {
        List<ContactDates.Upcoming> list = Arrays.asList(
                u(e("1", "Ravi Kumar", ContactDates.BIRTHDAY, 11, 10, 1996)),
                u(e("2", "Priya", ContactDates.BIRTHDAY, 11, 13, 0)));
        String text = Celebrations.listReply(list, ContactDates.BIRTHDAY, "this week", false, 6);
        assertTrue(text, text.startsWith("Birthdays this week: Ravi Kumar"));
        assertTrue(text, text.contains("turning 30"));
        assertTrue(text, text.contains("Priya"));
        assertFalse(text.toLowerCase().contains("sir"));
        assertEquals("No anniversaries today.", Celebrations.listReply(new ArrayList<>(), ContactDates.ANNIVERSARY, "today", false, 6));
        assertTrue(Celebrations.listReply(list, ContactDates.BIRTHDAY, "this week", true, 6).startsWith("இந்த வாரம்"));
    }

    @Test
    public void todayAndTomorrowLines() {
        List<ContactDates.Upcoming> today = Arrays.asList(
                u(e("1", "Ravi Kumar", ContactDates.BIRTHDAY, 11, 10, 0)),
                u(e("2", "Priya Anand", ContactDates.ANNIVERSARY, 11, 10, 0)));
        assertEquals("It's Ravi's birthday today, and Priya's anniversary.", Celebrations.todayLine(today, false));
        List<ContactDates.Upcoming> tomorrow = Collections.singletonList(u(e("3", "Karthik", ContactDates.BIRTHDAY, 11, 11, 0)));
        assertEquals("Heads-up: Karthik's birthday is tomorrow.", WishAlerts.tomorrowLine(tomorrow, false));
        assertEquals("It's Ravi's birthday today, and Priya's anniversary. Heads-up: Karthik's birthday is tomorrow.",
                WishAlerts.morningLead(today, tomorrow, false));
        assertTrue(WishAlerts.morningLead(today, tomorrow, true).contains("நாளை Karthik பிறந்தநாள்"));
        assertEquals("", WishAlerts.morningLead(new ArrayList<>(), new ArrayList<>(), false));
        assertEquals("James' birthday", Celebrations.possessive("James") + " birthday");
    }

    @Test
    public void morningWindow() {
        assertTrue(WishAlerts.inMorning(9));
        assertTrue(WishAlerts.inMorning(12));
        assertFalse(WishAlerts.inMorning(13));
        assertFalse(WishAlerts.inMorning(6));
    }

    @Test
    public void personsUseThePhoneContactWhenKnown() {
        Map<String, Contact> phones = new HashMap<>();
        phones.put("1", new Contact("1", "Ravi Kumar", "+91 98765 43210"));
        List<ContactDates.Upcoming> today = Arrays.asList(
                u(e("1", "Ravi Kumar", ContactDates.BIRTHDAY, 11, 10, 1996)),
                u(e("", "Priya", ContactDates.ANNIVERSARY, 11, 10, 0)),
                u(e("9", "No Phone", ContactDates.BIRTHDAY, 11, 10, 0)));
        List<WishFlow.Person> people = WishesFeature.persons(today, phones);
        assertEquals(3, people.size());
        assertEquals("Ravi Kumar", people.get(0).contact.getName());
        assertEquals(30, people.get(0).years);
        assertNull(people.get(1).contact);
        assertEquals("Priya", people.get(1).name);
        assertEquals(ContactDates.ANNIVERSARY, people.get(1).kind);
        assertNull(people.get(2).contact);
        assertEquals(1, WishesFeature.filter(today, ContactDates.ANNIVERSARY).size());
        assertEquals(3, WishesFeature.filter(today, -1).size());
    }
}
