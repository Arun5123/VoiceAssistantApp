package com.example.voiceassistant.answers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.time.LocalDate;

public class ConversationMemoryTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 3); // a Tuesday
    private static final long NOW = 1_000_000L;

    @Test
    public void nextDayFollowsTheDayTalkedAbout() {
        ConversationMemory m = new ConversationMemory();
        m.remember("what's the weather tomorrow", TODAY, NOW);
        assertEquals("what's the weather on 5 november", m.resolve("and the next day?", TODAY, NOW + 5000));
        assertEquals("what's the weather today", m.resolve("what about today", TODAY, NOW + 5000));
    }

    @Test
    public void addsADayWhenTheFirstRequestHadNone() {
        ConversationMemory m = new ConversationMemory();
        m.remember("what's on my calendar", TODAY, NOW);
        assertEquals("what's on my calendar tomorrow", m.resolve("and tomorrow", TODAY, NOW + 1000));
        assertEquals("what's on my calendar on 6 november", m.resolve("what about friday?", TODAY, NOW + 1000));
    }

    @Test
    public void onlyDatedRequestsAndOnlyForAWhile() {
        ConversationMemory m = new ConversationMemory();
        m.remember("call ravi", TODAY, NOW);
        assertNull(m.resolve("and tomorrow", TODAY, NOW + 1000));
        m.remember("rahu kalam today", TODAY, NOW);
        assertNull(m.resolve("and tomorrow", TODAY, NOW + ConversationMemory.WINDOW_MS + 1));
        assertNull(m.resolve("tell me a joke", TODAY, NOW + 1000));
        assertEquals("rahu kalam tomorrow", m.resolve("and tomorrow", TODAY, NOW + 1000));
    }

    @Test
    public void weatherForADayFindsTheCityAndTheDay() {
        assertNull(QueryParsers.weatherCity("what is the weather on 6 november"));
        assertEquals("madurai", QueryParsers.weatherCity("what is the weather in madurai on friday"));
        assertEquals(3, QueryParsers.dayOffset("what is the weather on 6 november", TODAY));
        assertEquals(1, QueryParsers.dayOffset("weather tomorrow", TODAY));
        assertEquals(3, QueryParsers.dayOffset("what's the weather on friday", TODAY));
        assertEquals(0, QueryParsers.dayOffset("weather on 30 november", TODAY)); // beyond the forecast: today
    }
}
