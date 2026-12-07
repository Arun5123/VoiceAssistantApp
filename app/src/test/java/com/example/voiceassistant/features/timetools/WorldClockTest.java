package com.example.voiceassistant.features.timetools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.Instant;
import java.time.ZoneId;

public class WorldClockTest {
    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
    // 30 Oct 2026 10:00 UTC = 15:30 IST; London is still on BST (+1) until 25 Oct... (ends 25 Oct 2026)
    private static final Instant NOW = Instant.parse("2026-10-30T10:00:00Z");

    private static WorldClock.Request p(String s) {
        return WorldClock.parse(s);
    }

    @Test
    public void allZonesAreValid() {
        for (String z : PlaceZones.zones()) ZoneId.of(z);
        assertTrue(PlaceZones.size() > 200);
    }

    @Test
    public void timeInKnownPlaces() {
        WorldClock.Request r = p("what time is it in london");
        assertEquals(WorldClock.Kind.NOW, r.kind);
        assertEquals("Europe/London", r.a.zone);
        assertEquals("London", r.a.label);
        assertEquals("Asia/Dubai", p("what's the time in dubai").a.zone);
        assertEquals("America/New_York", p("what time is it in new york right now").a.zone);
        assertEquals("Asia/Singapore", p("current time in singapore").a.zone);
        assertEquals("Australia/Sydney", p("time in sydney").a.zone);
        assertEquals("America/Los_Angeles", p("time in california").a.zone);
        assertEquals("California", p("time in california").a.label);
        assertEquals("Texas", p("what time is it in texas").a.label);
        assertEquals("Europe/London", p("london time").a.zone);
        assertEquals("Asia/Tokyo", p("what's the tokyo time now").a.zone);
        assertEquals("USA", p("what time is it in the us").a.label);
    }

    @Test
    public void unknownPlaceNeedsLookup() {
        WorldClock.Request r = p("what time is it in reykjavik");
        assertNotNull(r);
        assertTrue(r.a.needsLookup());
        assertEquals("reykjavik", r.a.query);
        assertTrue(WorldClock.sameName("sao paulo", "São Paulo"));
        assertTrue(!WorldClock.sameName("heaven", "Heavener"));
    }

    @Test
    public void leavesOtherCommandsAlone() {
        assertNull(p("what time is it"));
        assertNull(p("what time is it now"));
        assertNull(p("remind me at 5 pm london time to call ravi"));
        assertNull(p("set an alarm for 6 am"));
        assertNull(p("what time is the match today"));
        assertNull(p("what time in the morning should i wake up"));
        assertNull(p("spend time in ooty"));
        assertNull(p("what time is it for you"));
        assertNull(p("weather in london"));
        assertNull(p("what time is it here"));
    }

    @Test
    public void difference() {
        WorldClock.Request r = p("time difference between india and usa");
        assertEquals(WorldClock.Kind.DIFFERENCE, r.kind);
        assertEquals("Asia/Kolkata", r.a.zone);
        assertEquals("America/New_York", r.b.zone);
        Phrase ans = WorldClock.answer(r, NOW, INDIA);
        assertEquals("India is 9 hours 30 minutes ahead of USA. (I used Eastern time.)", ans.english);

        WorldClock.Request j = p("how many hours ahead is japan");
        assertEquals("Asia/Tokyo", j.a.zone);
        assertTrue(j.b.home);
        assertEquals("Japan is 3 hours 30 minutes ahead of India.", WorldClock.answer(j, NOW, INDIA).english);

        WorldClock.Request l = p("what is the time difference with london");
        assertEquals("London is 5 hours 30 minutes behind India.", WorldClock.answer(l, NOW, INDIA).english);
    }

    @Test
    public void nowAnswer() {
        Phrase a = WorldClock.answer(p("what time is it in london"), NOW, INDIA);
        assertEquals("It's 10:00 AM in London. That's 5 hours 30 minutes behind India.", a.english);
        assertTrue(a.tamil.contains("காலை 10:00"));
        // 30 Oct 15:00 UTC is Saturday 02:00 in Sydney (AEDT, +11) while India is still on Friday.
        Phrase s = WorldClock.answer(p("time in sydney"), Instant.parse("2026-10-30T15:00:00Z"), INDIA);
        assertEquals("It's 2:00 AM on Saturday in Sydney. That's 5 hours 30 minutes ahead of India.",
                s.english);
        Phrase chennai = WorldClock.answer(p("time in chennai"), NOW, INDIA);
        assertEquals("It's 3:30 PM in Chennai.", chennai.english);
    }

    @Test
    public void zoneQuestion() {
        WorldClock.Request r = p("what time zone is dubai in");
        assertEquals(WorldClock.Kind.ZONE, r.kind);
        assertEquals("Dubai is in the Asia/Dubai time zone, which is UTC plus 4 hours right now.",
                WorldClock.answer(r, NOW, INDIA).english);
    }

    @Test
    public void conversion() {
        WorldClock.Request r = p("what is 9 pm india time in london");
        assertEquals(WorldClock.Kind.CONVERT, r.kind);
        assertEquals("Asia/Kolkata", r.a.zone);
        assertEquals("Europe/London", r.b.zone);
        assertEquals(21, r.hour);
        assertEquals("9:00 PM in India is 3:30 PM in London.", WorldClock.answer(r, NOW, INDIA).english);

        WorldClock.Request h = p("what time is it in new york when it is 9 am here");
        assertTrue(h.a.home);
        assertEquals("America/New_York", h.b.zone);
        assertEquals("9:00 AM in India is 11:30 PM the previous day in New York.",
                WorldClock.answer(h, NOW, INDIA).english);

        WorldClock.Request t = p("what is 9 am in tokyo");
        assertEquals("Asia/Tokyo", t.a.zone);
        assertTrue(t.b.home);
    }

    @Test
    public void clockText() {
        assertEquals(21, ClockText.find("at 9 pm").hour);
        assertEquals(21, ClockText.find("at 9 p.m").hour);
        assertEquals(30, ClockText.find("9:30 am").minute);
        assertEquals(19, ClockText.find("7 in the evening").hour);
        assertEquals(0, ClockText.find("midnight").hour);
        assertEquals(0, ClockText.find("12 am").hour);
        assertEquals(12, ClockText.find("12 pm").hour);
        assertNull(ClockText.find("5 hours ahead"));
        assertNull(ClockText.find("45 days from 2027"));
    }
}
