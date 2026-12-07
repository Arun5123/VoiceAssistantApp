package com.example.voiceassistant.features.meds;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.meds.MedsFakesTest.Clock;
import com.example.voiceassistant.features.meds.MedsFakesTest.MemoryRepo;
import com.example.voiceassistant.features.meds.MedsFakesTest.TestConversation;

import org.junit.Test;

import java.util.List;

public class MedsTimeTest {

    private static String times(String s) {
        StringBuilder sb = new StringBuilder();
        for (int[] t : MedsTime.parseTimes(s)) sb.append(sb.length() == 0 ? "" : ",").append(t[0]).append(':').append(t[1]);
        return sb.toString();
    }

    @Test
    public void clockTimes() {
        assertEquals("8:0", times("my bp tablet at 8 am every day"));
        assertEquals("21:0", times("vitamin d at 9 pm daily"));
        assertEquals("20:30", times("at 8:30 pm"));
        assertEquals("20:30", times("at 8.30 p.m"));
        assertEquals("7:15", times("at 7 15 am"));
        assertEquals("21:0", times("at 21:00"));
        assertEquals("0:0", times("at 12 am"));
        assertEquals("12:0", times("at 12 pm"));
    }

    @Test
    public void twoDoses() {
        assertEquals("8:0,20:0", times("at 8 am and 8 pm"));
        assertEquals("8:0,20:0", times("8 am and 8 pm"));
    }

    @Test
    public void numberWords() {
        assertEquals("8:0", times("at eight am"));
        assertEquals("20:30", times("eight thirty pm"));
        assertEquals("21:0", times("at nine at night"));
    }

    @Test
    public void bareHourGuess() {
        assertEquals("8:0", times("at 8 every day"));
        assertEquals("20:0", times("at 8 every night"));
        assertEquals("14:0", times("at 2"));
        assertEquals("7:0", times("at 7 in the morning"));
    }

    @Test
    public void partsOfDay() {
        assertEquals("8:0", times("every morning"));
        assertEquals("21:0", times("after dinner"));
        assertEquals("9:0", times("after breakfast"));
        assertEquals("21:0", times("at bedtime"));
        assertEquals("", times("vitamin d"));
        assertEquals("", times("in 10 minutes"));
    }

    @Test
    public void omegaThreeIsNotATime() {
        assertEquals("21:0", times("omega 3 at 9 pm"));
    }

    @Test
    public void speak() {
        assertEquals("8 AM", MedsTime.speak(8, 0));
        assertEquals("9:30 PM", MedsTime.speak(21, 30));
        assertEquals("12 noon", MedsTime.speak(12, 0));
        assertEquals("12 midnight", MedsTime.speak(0, 0));
        assertEquals("காலை 8 மணி", MedsTime.speakTa(8, 0));
        assertEquals("இரவு 9:30 மணி", MedsTime.speakTa(21, 30));
    }

    @Test
    public void days() {
        long now = Clock.wed(10, 0);
        int today = MedsTime.dayKey(now);
        assertEquals(20261028, today);
        assertEquals(20261027, MedsTime.minusDays(today, 1));
        assertEquals(20260930, MedsTime.minusDays(20261001, 1));
        assertEquals("today", MedsTime.dayName(today, today, false));
        assertEquals("yesterday", MedsTime.dayName(20261027, today, false));
        assertEquals("Monday", MedsTime.dayName(20261026, today, false));
        assertEquals(Clock.wed(8, 0), MedsTime.at(today, 8, 0));
    }

    @Test
    public void nextAt() {
        assertEquals(Clock.wed(21, 0), MedsTime.nextAt(Clock.wed(10, 0), 21, 0));
        assertEquals(Clock.at(2026, 10, 29, 8, 0), MedsTime.nextAt(Clock.wed(10, 0), 8, 0));
        assertEquals(Clock.at(2026, 10, 29, 8, 0), MedsTime.nextAt(Clock.wed(8, 0), 8, 0));
        List<int[]> none = MedsTime.parseTimes(null);
        assertTrue(none.isEmpty());
    }
}
