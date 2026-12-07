package com.example.voiceassistant.features.habits;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

public class HabitFeatureTest {
    private final HabitFeature f = new HabitFeature();

    @Test
    public void matchesHabitCommands() {
        assertTrue(f.matches("track a new habit walking"));
        assertTrue(f.matches("my habits"));
        assertTrue(f.matches("how are my habits going"));
        assertTrue(f.matches("habit tracker"));
        assertTrue(f.matches("stop tracking the reading habit"));
    }

    @Test
    public void leavesGeneralHabitQuestionsAlone() {
        assertFalse(f.matches("what is the meaning of habit"));
        assertFalse(f.matches("how to break a bad habit"));
        assertFalse(f.matches("atomic habits book summary"));
        assertFalse(f.matches("habits of successful people"));
        assertFalse(f.matches("translate habit to tamil"));
    }

    @Test
    public void summarySpeaksTheReplyLanguage() {
        LocalDate today = LocalDate.of(2026, 11, 9);
        Map<String, TreeSet<String>> habits = new TreeMap<>();
        habits.put("walking", new TreeSet<>(java.util.Arrays.asList("2026-11-08", "2026-11-09")));
        habits.put("reading", new TreeSet<>());
        assertEquals("Done today: walking (2-day streak). Still to do: reading.", HabitFeature.summary(habits, today, false));
        String ta = HabitFeature.summary(habits, today, true);
        assertTrue(ta.startsWith("இன்று செய்தவை: walking (2 நாள் தொடர்)."));
        assertFalse(ta.contains("Still to do"));
    }
}
