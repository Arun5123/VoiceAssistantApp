package com.example.voiceassistant.features.briefing;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;

public class BriefingTextTest {
    @Test
    public void greetingsAndDates() {
        assertEquals("Good morning!", BriefingText.greeting(7, false));
        assertEquals("Good afternoon!", BriefingText.greeting(13, false));
        assertEquals("Good evening!", BriefingText.greeting(20, false));
        assertEquals("காலை வணக்கம்!", BriefingText.greeting(7, true));
        assertEquals("Today is Friday, 30 October.", BriefingText.datePhrase(LocalDate.of(2026, 10, 30), false));
        assertEquals("இன்று அக்டோபர் 30, வெள்ளிக்கிழமை.", BriefingText.datePhrase(LocalDate.of(2026, 10, 30), true));
    }

    @Test
    public void clocks() {
        assertEquals("4 PM", BriefingText.clock(16, 0, false));
        assertEquals("10:30 AM", BriefingText.clock(10, 30, false));
        assertEquals("12 AM", BriefingText.clock(0, 0, false));
        assertEquals("12 PM", BriefingText.clock(12, 0, false));
        assertEquals("மாலை 4 மணி", BriefingText.clock(16, 0, true));
        assertEquals("காலை 10:30 மணிக்கு", BriefingText.at(10, 30, true));
    }

    @Test
    public void sections() {
        assertEquals("Coming up today: Team meeting at 10:30 AM and Diwali, all day.",
                BriefingText.events(Arrays.asList(new BriefingText.Item("Team meeting", 10, 30),
                        new BriefingText.Item("Diwali", -1, 0)), false, 3));
        assertEquals("Coming up today: A at 9 AM, B at 10 AM and C at 11 AM, and 1 more.",
                BriefingText.events(Arrays.asList(new BriefingText.Item("A", 9, 0), new BriefingText.Item("B", 10, 0),
                        new BriefingText.Item("C", 11, 0), new BriefingText.Item("D", 12, 0)), false, 3));
        assertNull(BriefingText.events(Collections.emptyList(), false, 3));
        assertEquals("Reminder: call the bank at 5 PM.",
                BriefingText.reminders(Collections.singletonList(new BriefingText.Item("call the bank", 17, 0)), false, 3));
        assertEquals("It's Ravi's birthday today.", BriefingText.celebrations(Collections.singletonList("Ravi"), Collections.emptyList(), false));
        assertEquals("It's the birthday of Ravi and Priya today. It's Kumar's anniversary today.",
                BriefingText.celebrations(Arrays.asList("Ravi", "Priya"), Collections.singletonList("Kumar"), false));
        assertNull(BriefingText.celebrations(Collections.emptyList(), Collections.emptyList(), false));
    }

    @Test
    public void fitKeepsWithinBudget() {
        String out = BriefingText.fit(Arrays.asList("one two three", null, "four five six seven", "eight"), 5);
        assertEquals("one two three eight", out);
        assertTrue(BriefingText.words(out) <= 5);
    }

    @Test
    public void weatherUsable() {
        assertTrue(BriefingText.usableWeather("It's currently 30 degrees and sunny in Chennai."));
        assertFalse(BriefingText.usableWeather("Which city? For example, say: weather in Chennai."));
        assertFalse(BriefingText.usableWeather(null));
    }
}
