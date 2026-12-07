package com.example.voiceassistant.features.geo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

/** Place names, spoken text, and when an alert counts. */
public class GeoLogicTest {
    private static PlaceReminder r(String id, String task, String place, boolean arrive, long fired) {
        return new PlaceReminder(id, task, place, PlaceNames.label(place), arrive, 0, fired);
    }

    @Test
    public void placeKeysAndLabels() {
        assertEquals("home", PlaceNames.key("my house"));
        assertEquals("home", PlaceNames.key("the Home"));
        assertEquals("office", PlaceNames.key("work"));
        assertEquals("office", PlaceNames.key("my workplace"));
        assertEquals("gym", PlaceNames.key("the gym today"));
        assertEquals("home", PlaceNames.label("home"));
        assertEquals("the office", PlaceNames.label("office"));
        assertEquals("the gym", PlaceNames.label("gym"));
        assertEquals("Amma's house", PlaceNames.label("amma's house"));
        assertEquals("Anna Nagar", PlaceNames.label("anna nagar"));
        assertTrue(PlaceNames.isGeneric("gym"));
        assertTrue(PlaceNames.isGeneric("home"));
        assertFalse(PlaceNames.isGeneric("chennai"));
    }

    @Test
    public void spokenText() {
        assertEquals("call your mom", GeoText.second("call my mom"));
        assertEquals("when you reach home", GeoText.when("home", true));
        assertEquals("when you leave the office", GeoText.when("office", false));
        assertEquals("You've reached home.", GeoText.event("home", "home", true));
        assertEquals("You're leaving the office.", GeoText.event("office", "the office", false));
        assertEquals("Reminder: buy milk.", GeoText.tasks(Arrays.asList(r("1", "buy milk", "home", true, 0))));
        assertEquals("Reminders: buy milk, and water the plants.", GeoText.tasks(Arrays.asList(
                r("1", "buy milk", "home", true, 0), r("2", "water the plants", "home", true, 0))));
        assertEquals("Anna Nagar, Chennai, Tiruvallur", GeoText.shortName("Anna Nagar, Chennai, Tiruvallur, Tamil Nadu, 600040, India"));
        assertEquals("", GeoText.accuracyNote(40, false));
        assertTrue(GeoText.accuracyNote(320, false).contains("300 metres"));
    }

    @Test
    public void dueOnlyForTheRightDirectionAndPlace() {
        List<PlaceReminder> all = Arrays.asList(r("1", "buy milk", "home", true, 0), r("2", "lock up", "home", false, 0),
                r("3", "call amma", "office", false, 0));
        long now = 10_000_000;
        assertEquals("1", TriggerRules.due(all, "home", true, now, 1).get(0).id);
        assertEquals(1, TriggerRules.due(all, "home", true, now, 1).size());
        assertEquals("2", TriggerRules.due(all, "home", false, now, 1).get(0).id);
        assertEquals("3", TriggerRules.due(all, "office", false, now, 1).get(0).id);
        assertTrue(TriggerRules.due(all, "office", true, now, 1).isEmpty());
    }

    @Test
    public void ignoresTheEnterRightAfterRegisteringAndJitter() {
        List<PlaceReminder> all = Arrays.asList(r("1", "buy milk", "home", true, 0));
        long now = 10_000_000;
        assertTrue("already inside when the alert was booked", TriggerRules.due(all, "home", true, now, now - 5_000).isEmpty());
        assertEquals(1, TriggerRules.due(all, "home", true, now, now - TriggerRules.SETTLE_MS - 1).size());
        List<PlaceReminder> justFired = Arrays.asList(r("1", "buy milk", "home", true, now - 60_000));
        assertTrue(TriggerRules.due(justFired, "home", true, now, 1).isEmpty());
    }

    @Test
    public void answersToDoneOrAgain() {
        assertEquals(TriggerRules.Answer.DONE, TriggerRules.parse("done").answer);
        assertEquals(TriggerRules.Answer.DONE, TriggerRules.parse("yes I bought it").answer);
        assertEquals(TriggerRules.Answer.AGAIN, TriggerRules.parse("remind me again").answer);
        assertEquals(TriggerRules.Answer.AGAIN, TriggerRules.parse("not done yet").answer);
        assertEquals(TriggerRules.Answer.AGAIN, TriggerRules.parse("later").answer);
        TriggerRules.Reply ten = TriggerRules.parse("remind me in 10 minutes");
        assertEquals(TriggerRules.Answer.SNOOZE, ten.answer);
        assertEquals(10, ten.minutes);
        assertEquals(30, TriggerRules.parse("after half an hour").minutes);
        assertEquals(60, TriggerRules.parse("in an hour").minutes);
        assertEquals(15, TriggerRules.parse("in fifteen minutes").minutes);
        assertEquals(25, TriggerRules.parse("in twenty five mins").minutes);
        assertEquals(5, TriggerRules.parse("in a few minutes").minutes);
        assertEquals(TriggerRules.Answer.UNKNOWN, TriggerRules.parse("hmm").answer);
    }
}
