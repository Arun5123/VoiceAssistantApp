package com.example.voiceassistant.features.persona;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class PersonaTest {
    private static String type(String c) {
        PersonaIntent i = PersonaIntent.parse(c);
        return i == null ? "-" : i.type + (i.type == PersonaIntent.Type.SET ? ":" + i.persona + ":" + i.on : "");
    }

    @Test
    public void personaPhrases() {
        assertEquals("SET:1:true", type("i'm a developer"));
        assertEquals("SET:1:true", type("i am a software developer"));
        assertEquals("SET:1:true", type("i work as a programmer"));
        assertEquals("SET:1:true", type("i write code for a living"));
        assertEquals("SET:2:true", type("i'm a trader"));
        assertEquals("SET:2:true", type("i trade stocks"));
        assertEquals("SET:4:true", type("keep it simple"));
        assertEquals("SET:4:true", type("i can't read or write"));
        assertEquals("SET:1:false", type("i'm not a developer anymore"));
        assertEquals("SET:2:false", type("turn off the trader profile"));
        assertEquals("SHOW", type("what am i set up as"));
        // other sentences are left alone
        assertEquals("-", type("i'm a bit sad"));
        assertEquals("-", type("i am a teacher"));
        assertEquals("-", type("i am an engineer"));
        assertEquals("-", type("i'm a good cook"));
        assertEquals("SET:4:true", type("make it simple"));
        assertEquals("-", type("make it simple and short"));
        assertEquals("-", type("i trade"));
        assertEquals("-", type("remember that i'm a developer"));
    }

    @Test
    public void helpPhrases() {
        assertEquals("HELP_ALL", type("what can you do"));
        assertEquals("HELP_ALL", type("what can you do for me"));
        assertEquals("HELP_ALL", type("help"));
        assertEquals("HELP_TOPIC", type("what can you do for trading"));
        assertEquals("HELP_TOPIC", type("what can you do with money"));
        assertEquals("HELP_TOPIC", type("help with my bills"));
        assertEquals("-", type("help with my homework"));
        assertEquals("-", type("help me send a message"));
        assertEquals("-", type("what can you do on the lock screen"));
        assertEquals("-", type("what can you do for the lock screen"));
        assertEquals("NEW", type("show me something new"));
        assertEquals("NEW", type("what else can you do"));
        assertEquals("TIP", type("tip of the day"));
        assertEquals("TIP", type("give me a tip"));
        assertEquals("TOUR", type("give me a tour"));
        assertEquals("TOUR", type("show me around"));
        assertEquals("TOUR", type("get started"));
        assertEquals("HOWTO", type("how do i ask you to log my work"));
        assertEquals("HOWTO", type("what do i say to make you add a task"));
        assertEquals("-", type("what do i say to my boss"));
        assertEquals("-", type("what do you know about messi"));
        assertEquals("-", type("what can you do about the rain"));
        assertEquals("HELP_TOPIC", type("what can you do for my boss"));
        assertEquals("HELP_TOPIC", type("what can you do about money"));
        assertEquals("-", type("how do i get to the airport"));
        assertEquals("-", type("how do i send money"));
        assertEquals("-", type("what's new"));
    }

    @Test
    public void topicsFindAreas() {
        assertEquals(Catalogue.Area.TRADE, Catalogue.areaFor("trading"));
        assertEquals(Catalogue.Area.TRADE, Catalogue.areaFor("the stock market"));
        assertEquals(Catalogue.Area.DEV, Catalogue.areaFor("developers"));
        assertEquals(Catalogue.Area.EASY, Catalogue.areaFor("simple mode"));
        assertEquals(Catalogue.Area.MONEY, Catalogue.areaFor("money"));
        assertEquals(Catalogue.Area.HEALTH, Catalogue.areaFor("my health"));
        assertEquals(Catalogue.Area.FRIEND, Catalogue.areaFor("friendship"));
        assertNull(Catalogue.areaFor("quantum physics"));
    }

    @Test
    public void howToSearchFindsPhrases() {
        List<Catalogue.Entry> r = Catalogue.search("log my work", 2);
        assertFalse(r.isEmpty());
        assertEquals("Log work: fixed the login bug", r.get(0).phrase);
        assertEquals("Add task: review Ravi's PR, high priority, by Friday", Catalogue.search("add a task", 1).get(0).phrase);
        assertEquals("Tell me when Reliance crosses 3000", Catalogue.search("set a price alert", 1).get(0).phrase);
        assertEquals("Add my BP tablet at 8 am every day", Catalogue.search("add my medicine", 1).get(0).phrase);
        assertTrue(Catalogue.search("book a flight to mars", 2).isEmpty());
        assertTrue(Catalogue.search("the", 2).isEmpty());
        assertTrue(PersonaText.howTo(Catalogue.search("xyzzy", 2), false).contains("couldn't find"));
    }

    @Test
    public void catalogueShape() {
        assertTrue(Catalogue.ALL.size() > 100);
        for (Catalogue.Area a : Catalogue.Area.values()) assertTrue(a.name(), Catalogue.in(a).size() >= 3);
        Set<String> seen = new HashSet<>();
        for (Catalogue.Entry e : Catalogue.ALL) {
            assertTrue("duplicate " + e.phrase, seen.add(e.phrase.toLowerCase()));
            assertFalse(e.phrase.toLowerCase().contains(" sir"));
        }
        // persona areas come first when on
        assertEquals(Catalogue.Area.TRADE, Catalogue.areas(Persona.TRADER).get(0));
        assertEquals(Catalogue.Area.DAY, Catalogue.areas(0).get(0));
        assertEquals(Catalogue.Area.EASY, Catalogue.areas(0).get(Catalogue.areas(0).size() - 1));
    }

    @Test
    public void tipsAndSomethingNew() {
        long day = 20_400;
        assertEquals(Picks.tipForDay(0, day).phrase, Picks.tipForDay(0, day).phrase);
        assertTrue(!Picks.tipForDay(0, day).phrase.equals(Picks.tipForDay(0, day + 1).phrase) || !Picks.tipForDay(0, day + 1).phrase.equals(Picks.tipForDay(0, day + 2).phrase));
        for (long d = day; d < day + 200; d++) assertTrue(Picks.tipForDay(0, d).area.persona == 0);
        boolean trade = false;
        for (long d = day; d < day + 300; d++) trade |= Picks.tipForDay(Persona.TRADER, d).area == Catalogue.Area.TRADE;
        assertTrue(trade);
        Set<Integer> seen = new HashSet<>();
        int n = Picks.candidates(Persona.DEVELOPER).size();
        for (int i = 0; i < n; i++) {
            int idx = Picks.nextNew(Persona.DEVELOPER, seen, 5);
            assertTrue(idx >= 0);
            assertTrue(seen.add(idx));
        }
        assertEquals(-1, Picks.nextNew(Persona.DEVELOPER, seen, 5));
        assertEquals("1,2,3", PersonaFeature.writeSeen(new java.util.TreeSet<>(java.util.Arrays.asList(1, 2, 3))));
        assertEquals(3, PersonaFeature.readSeen("4,5,x,6").size());
    }

    @Test
    public void tourAnswers() {
        assertEquals(Persona.DEVELOPER, PersonaIntent.tourMask("developer"));
        assertEquals(Persona.DEVELOPER | Persona.TRADER, PersonaIntent.tourMask("developer and trader"));
        assertEquals(Persona.SIMPLE, PersonaIntent.tourMask("keep it simple"));
        assertEquals(0, PersonaIntent.tourMask("none"));
        assertEquals(0, PersonaIntent.tourMask("just me"));
        assertEquals(7, PersonaIntent.tourMask("all of them"));
        assertEquals(-1, PersonaIntent.tourMask("what is the weather"));
        assertEquals(1, PersonaIntent.tourStep("next"));
        assertEquals(1, PersonaIntent.tourStep("yes please"));
        assertEquals(0, PersonaIntent.tourStep("stop"));
        assertEquals(0, PersonaIntent.tourStep("that's enough"));
        assertEquals(-1, PersonaIntent.tourStep("call ravi"));
    }

    @Test
    public void textsAreBilingualAndPolite() {
        String[] all = {PersonaText.overview(0, true, false), PersonaText.overview(Persona.TRADER, false, true), PersonaText.topic(Catalogue.Area.TRADE, 0, false),
                PersonaText.topic(Catalogue.Area.TRADE, 1, true), PersonaText.tip(Catalogue.ALL.get(0), true), PersonaText.something(Catalogue.ALL.get(3), true),
                PersonaText.personaOn(Persona.DEVELOPER, true), PersonaText.personaOn(Persona.TRADER, true), PersonaText.personaOn(Persona.SIMPLE, true),
                PersonaText.show(0, false, true), PersonaText.show(3, true, true), PersonaText.tourStart(true), PersonaText.tourEveryone(true),
                PersonaText.tourFriend(Persona.TRADER, true), PersonaText.tourEnd(true), PersonaText.unknownTopic("x", 0, true), PersonaText.personaOff(Persona.TRADER, true)};
        for (String s : all) {
            assertNotNull(s);
            assertFalse(s, s.toLowerCase().matches("(?s).*\\bsir\\b.*"));
        }
        assertTrue(all[1].matches("(?s).*[\\u0B80-\\u0BFF].*"));
        assertTrue(all[6].matches("(?s).*[\\u0B80-\\u0BFF].*"));
        assertTrue(PersonaText.overview(0, true, false).contains("give me a tour"));
        assertFalse(PersonaText.overview(0, false, false).contains("give me a tour"));
        assertTrue(PersonaText.topic(Catalogue.Area.TRADE, 0, false).endsWith("Want more?"));
        assertFalse(PersonaText.hasMore(Catalogue.Area.TRADE, 10));
        assertTrue(PersonaText.show(3, true, false).contains("developer, trader and simple mode"));
    }
}
