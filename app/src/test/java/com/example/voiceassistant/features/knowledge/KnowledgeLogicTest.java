package com.example.voiceassistant.features.knowledge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class KnowledgeLogicTest {
    private static final List<String> MODI = Arrays.asList(
            "Narendra Damodardas Modi (born 17 September 1950) is an Indian politician who has served as the prime minister of India since 2014.",
            "Modi was the chief minister of Gujarat from 2001 to 2014 and is the Member of Parliament for Varanasi.",
            "He is a member of the Bharatiya Janata Party.",
            "He is India's third-longest-serving prime minister.",
            "Born and raised in Vadnagar, he completed his secondary education there.");

    @Test
    public void skipsTheLeadAlreadySpoken() {
        List<String> spoken = Collections.singletonList(
                "According to Wikipedia, narendra Damodardas Modi is an Indian politician who has served as the prime minister of India since 2014. Anything else?");
        assertEquals(1, ArticleReader.startAfterSpoken(MODI, spoken));
        List<String> both = Arrays.asList("Something else entirely.", MODI.get(0) + " " + MODI.get(1));
        assertEquals(2, ArticleReader.startAfterSpoken(MODI, both));
        assertEquals(0, ArticleReader.startAfterSpoken(MODI, Collections.singletonList("Modi is 76 years old.")));
        assertEquals(0, ArticleReader.startAfterSpoken(MODI, new ArrayList<>()));
    }

    @Test
    public void chunks() {
        assertEquals(3, ArticleReader.chunkEnd(MODI, 0));
        assertEquals(5, ArticleReader.chunkEnd(MODI, 3));
        assertEquals(5, ArticleReader.fullEnd(MODI, 0, 1500));
        assertEquals(1, ArticleReader.fullEnd(MODI, 0, 50)); // always at least one sentence
        assertEquals(2, ArticleReader.fullEnd(MODI, 0, 240));
        assertEquals("He is a member of the Bharatiya Janata Party. He is India's third-longest-serving prime minister.",
                ArticleReader.join(MODI, 2, 4));
    }

    @Test
    public void aqiLevels() {
        assertEquals(AirQuality.Level.GOOD, AirQuality.level(0));
        assertEquals(AirQuality.Level.GOOD, AirQuality.level(50));
        assertEquals(AirQuality.Level.MODERATE, AirQuality.level(51));
        assertEquals(AirQuality.Level.SENSITIVE, AirQuality.level(107));
        assertEquals(AirQuality.Level.UNHEALTHY, AirQuality.level(200));
        assertEquals(AirQuality.Level.VERY_UNHEALTHY, AirQuality.level(250));
        assertEquals(AirQuality.Level.HAZARDOUS, AirQuality.level(400));
    }

    @Test
    public void aqiReply() {
        String en = AirQuality.reply(107, 38.2, "Chennai", false, false);
        assertTrue(en, en.startsWith("The air quality index in Chennai is 107, which is unhealthy for sensitive groups."));
        assertTrue(en, en.contains("PM 2.5 is 38 micrograms"));
        assertTrue(AirQuality.reply(30, -1, null, true, false).startsWith("Yes, the air is clean. The air quality index near you is 30"));
        assertTrue(AirQuality.reply(180, 90, null, true, false).startsWith("Not really."));
        String ta = AirQuality.reply(75, 20, "Madurai", false, true);
        assertTrue(ta, ta.startsWith("Madurai பகுதியில் காற்றுத் தரக் குறியீடு 75"));
    }

    @Test
    public void historyReadingOrderSpreadsCenturies() {
        List<HistoryEvents.Event> feed = new ArrayList<>();
        int[] years = {2017, 2005, 2003, 1999, 1984, 1950, 1918, 1888, 1517};
        for (int y : years) feed.add(new HistoryEvents.Event(y, "Event of " + y));
        List<HistoryEvents.Event> order = HistoryEvents.readingOrder(feed);
        assertEquals(9, order.size());
        assertEquals(1517, order.get(0).year);
        assertEquals(1984, order.get(1).year);
        assertEquals(2017, order.get(2).year);
        assertEquals(2005, order.get(3).year);

        List<HistoryEvents.Event> small = HistoryEvents.readingOrder(Arrays.asList(
                new HistoryEvents.Event(2000, "B"), new HistoryEvents.Event(1900, "A"), new HistoryEvents.Event(0, " ")));
        assertEquals(2, small.size());
        assertEquals(1900, small.get(0).year);
    }

    @Test
    public void historyPhrasing() {
        assertEquals("In 1517, Martin Luther posted his theses.", HistoryEvents.line(1517, "Martin Luther posted his theses", false));
        assertEquals("1947 ஆம் ஆண்டு, சுதந்திரம்.", HistoryEvents.line(1947, "சுதந்திரம்.", true));
        assertEquals("On this day, October 31:", HistoryEvents.intro(10, 31, true, false, false));
        assertEquals("On August 15 in history:", HistoryEvents.intro(8, 15, false, false, false));
        assertEquals("இன்று, அக்டோபர் 31 அன்று வரலாற்றில்:", HistoryEvents.intro(10, 31, true, false, true));
    }
}
