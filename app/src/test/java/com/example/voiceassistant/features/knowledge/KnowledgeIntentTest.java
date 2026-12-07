package com.example.voiceassistant.features.knowledge;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.knowledge.KnowledgeIntent.Kind;

import org.junit.Test;

public class KnowledgeIntentTest {
    private static Kind kind(String c) {
        return KnowledgeIntent.parse(c).kind;
    }

    @Test
    public void tellMeMore() {
        for (String c : new String[]{"tell me more", "more about that", "read more", "go on", "tell me more about it",
                "okay tell me more please", "keep going", "i want to know more", "tell me a bit more about him",
                "give me more details", "jarvis tell me more"}) {
            KnowledgeIntent i = KnowledgeIntent.parse(c);
            assertEquals(c, Kind.MORE, i.kind);
            assertNull(c, i.topic);
        }
    }

    @Test
    public void tellMeMoreAboutTopic() {
        KnowledgeIntent i = KnowledgeIntent.parse("tell me more about the chola dynasty");
        assertEquals(Kind.MORE, i.kind);
        assertEquals("the chola dynasty", i.topic);
        assertEquals(Kind.NONE, kind("tell me more about yourself"));
        assertEquals(Kind.NONE, kind("tell me more about you"));
    }

    @Test
    public void fullArticle() {
        assertEquals(Kind.FULL_ARTICLE, kind("read the full article"));
        assertEquals(Kind.FULL_ARTICLE, kind("read me the whole article please"));
        assertEquals(Kind.FULL_ARTICLE, kind("read the rest"));
        KnowledgeIntent i = KnowledgeIntent.parse("read the full article about chennai");
        assertEquals(Kind.FULL_ARTICLE, i.kind);
        assertEquals("chennai", i.topic);
        assertNull(KnowledgeIntent.parse("read the full article about it").topic);
    }

    @Test
    public void notStolen() {
        for (String c : new String[]{"go on a trip", "who is the prime minister of india", "tell me a joke",
                "what's the weather", "read my notes", "more volume", "remind me on this day next year",
                "what day is it", "what time is it", "turn on the air conditioner", "book an air ticket",
                "what is history", "show my call history", "continue", "what happened today",
                "open the calendar", "message ravi tell me more", "read my messages",
                "do i have any events on this day", "what is air pollution", "what are the causes of air pollution",
                "search air quality in delhi", "what does aqi stand for", "how to reduce air pollution"}) {
            assertEquals(c, Kind.NONE, kind(c));
        }
    }

    @Test
    public void onThisDay() {
        for (String c : new String[]{"what happened on this day", "this day in history", "today in history",
                "on this day", "what happened today in history", "historical events today", "events on this day in history",
                "tell me about this day in history"}) {
            KnowledgeIntent i = KnowledgeIntent.parse(c);
            assertEquals(c, Kind.ON_THIS_DAY, i.kind);
            assertEquals(c, 0, i.month);
        }
    }

    @Test
    public void onASpecificDate() {
        KnowledgeIntent i = KnowledgeIntent.parse("what happened on 15th august in history");
        assertEquals(Kind.ON_THIS_DAY, i.kind);
        assertEquals(8, i.month);
        assertEquals(15, i.day);
        i = KnowledgeIntent.parse("what happened on january 26");
        assertEquals(Kind.ON_THIS_DAY, i.kind);
        assertEquals(1, i.month);
        assertEquals(26, i.day);
        assertEquals(Kind.NONE, kind("remind me on 15 august"));
        assertEquals(Kind.NONE, kind("what happened on 31 february"));
    }

    @Test
    public void dates() {
        assertArrayEquals(new int[]{12, 25}, KnowledgeIntent.findDate("december 25th"));
        assertArrayEquals(new int[]{3, 1}, KnowledgeIntent.findDate("1st of march"));
        assertNull(KnowledgeIntent.findDate("april 31"));
        assertTrue(KnowledgeIntent.validDay(2, 29));
        assertFalse(KnowledgeIntent.validDay(2, 30));
    }

    @Test
    public void airQualityCities() {
        assertCity("how is the air quality in chennai", "Chennai");
        assertCity("aqi in chennai", "Chennai");
        assertCity("what is the aqi in new delhi today", "New Delhi");
        assertCity("chennai air quality", "Chennai");
        assertCity("what's madurai's aqi", "Madurai");
        assertCity("air quality index of coimbatore right now", "Coimbatore");
        assertCity("air pollution in bangalore", "Bangalore");
        assertCity("how's the air quality", null);
        assertCity("what is the air quality here", null);
        assertCity("how is the air outside", null);
        assertCity("air quality near me", null);
        assertCity("how is the air quality at home", KnowledgeIntent.HOME);
    }

    @Test
    public void airYesNo() {
        KnowledgeIntent i = KnowledgeIntent.parse("is the air clean today");
        assertEquals(Kind.AIR_QUALITY, i.kind);
        assertTrue(i.yesNo);
        assertNull(i.topic);
        assertFalse(KnowledgeIntent.parse("how is the air quality in chennai").yesNo);
        assertEquals(Kind.AIR_QUALITY, kind("what is the pm2.5 level"));
        assertEquals(Kind.AIR_QUALITY, kind("what is the aqi"));
    }

    private static void assertCity(String command, String city) {
        KnowledgeIntent i = KnowledgeIntent.parse(command);
        assertEquals(command, Kind.AIR_QUALITY, i.kind);
        assertEquals(command, city, i.topic);
    }
}
