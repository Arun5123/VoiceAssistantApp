package com.example.voiceassistant.features.learning;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.Test;

public class NewsSimplifierTest {
    @Test
    public void plainWords() {
        assertEquals("The Reserve Bank of India raises repo rate during rising prices worries.",
                NewsSimplifier.simplify("RBI hikes repo rate amid inflation worries - The Hindu"));
        assertEquals("The Supreme Court scolds state over delay in investigation.",
                NewsSimplifier.simplify("SC raps state over delay in probe | NDTV"));
        assertEquals("Chennai rains: IMD warns of heavy rain.",
                NewsSimplifier.simplify("Chennai rains LIVE updates: IMD warns of downpour").replace("the weather department", "IMD"));
    }

    @Test
    public void meetingHeldIsNotAnArrest() {
        assertTrue(!NewsSimplifier.simplify("Talks held in Delhi on water sharing").contains("arrest"));
        assertTrue(NewsSimplifier.simplify("Team wins third match in a row").contains("in a row"));
    }

    @Test
    public void pickAndSpeak() {
        List<String> picked = NewsSimplifier.pick(Arrays.asList("Top stories", "India wins the cricket series against Australia",
                "India wins the cricket series against Australia again", "Daily horoscope for all signs today",
                "Monsoon reaches Kerala two days early"), 3);
        assertEquals(2, picked.size());
        String s = NewsSimplifier.english(Arrays.asList("A.", "B."));
        assertEquals("Here's today's news in simple words. One: A. Two: B.", s);
    }

    @Test
    public void parseAi() {
        List<String> lines = NewsSimplifier.parseAi("1. The bank made loans more costly to slow prices.\n2) India won the cricket series today.", 2);
        assertEquals(2, lines.size());
        assertTrue(NewsSimplifier.parseAi("I can't help", 3).isEmpty());
    }
}
