package com.example.voiceassistant.features.geo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Review fixes: phrases that were stolen or misread, Tamil answers, arrival rules, circle sizes, and safe confirmations. */
public class GeoReviewTest {
    private static final Collection<String> NO_PLACES = Collections.emptySet();
    private static final Collection<String[]> NO_REMINDERS = Collections.emptyList();

    private static PlaceCommand p(String s) {
        return PlaceCommand.parse(s, NO_PLACES, NO_REMINDERS);
    }

    private static void none(String s) {
        assertEquals(s, PlaceCommand.Kind.NONE, p(s).kind);
    }

    private static void add(String command, String task, String place, boolean arrive) {
        PlaceCommand c = p(command);
        assertEquals(command, PlaceCommand.Kind.ADD, c.kind);
        assertEquals(command, task, c.task);
        assertEquals(command, place, c.place);
        assertEquals(command, arrive, c.arrive);
    }

    // ------------------------------------------------------------------ parsing

    @Test
    public void eventsThingsAndNumbersAreNotPlaces() {
        none("remind me to share the slides when i get to the meeting");
        none("remind me to call ravi after i leave the meeting");
        none("remind me to celebrate when i reach one lakh");
        none("remind me to tell him when i get to know the result");
        none("remind me to plug the charger when i get to my car");
        none("remind me to call when i reach my destination");
        none("remind me to call amma when i leave the party");
        none("remind me to switch off the fan when i leave the room");
        none("remind me to wake up when i reach my stop");
        none("remind me to study when i get to class");
    }

    @Test
    public void workSentencesAreNotOfficeAddresses() {
        none("my work is done");
        none("my work is in progress");
        none("my office is far away");
        none("my work location is in progress");
        none("save my work as pdf");
        none("this is my work");
        none("save this as my work");
        assertEquals(PlaceCommand.Kind.SAVE_PLACE, p("save this place as work").kind);
        assertEquals(PlaceCommand.Kind.SAVE_PLACE, p("this is my office").kind);
        assertNull(p("my office is here").text);
        assertEquals("tidel park taramani", p("my office address is tidel park taramani").text);
        assertEquals("guindy station", p("my office is near guindy station").text);
        assertEquals("olympia tech park", p("set my office to olympia tech park").text);
        assertEquals("dlf it park", p("change my work address to dlf it park").text);
    }

    @Test
    public void taskKeepsItsWordsAndPlaceStopsAtTimeWords() {
        // "remind me tomorrow" used to leave "morrow to call the bank".
        add("remind me tomorrow when i reach the office to call the bank", "call the bank", "office", true);
        add("remind me tomorrow to call amma when i get to the office", "call amma", "office", true);
        add("remind me to buy milk when i reach home tomorrow", "buy milk", "home", true);
        // The place used to swallow "at night" / "on monday" and be looked up as "home at night".
        add("remind me to text ravi when i reach home at night", "text ravi at night", "home", true);
        add("remind me to call the bank when i get to work on monday", "call the bank on monday", "office", true);
        add("remind me to buy milk when i get home in the evening", "buy milk in the evening", "home", true);
        add("remind me at 5 pm to call amma when i reach home", "call amma at 5 pm", "home", true);
    }

    @Test
    public void finishingWorkIsLeavingTheOffice() {
        add("remind me to call amma when i get off work", "call amma", "office", false);
        add("remind me to call amma when i finish work", "call amma", "office", false);
    }

    @Test
    public void stillUnderstandsEverydayPlaceReminders() {
        add("remind me to call ravi when i reach anna nagar", "call ravi", "anna nagar", true);
        add("remind me to submit the form when i get to college", "submit the form", "college", true);
        add("remind me to drink water when i am in the office", "drink water", "office", true);
        add("remind me to call ravi when i leave the house", "call ravi", "home", false);
    }

    @Test
    public void otherFeaturesPhrasesAreLeftAlone() {
        for (String s : Arrays.asList("remind me to drink water every hour", "remind me to take my bp tablet at 8 am every day",
                "remind me every monday to pay rent", "what are my reminders", "set home to anna nagar", "save this place as home",
                "my home is in tambaram", "when should i leave for the office", "take me to the office", "how far is home",
                "remind me to call amma tomorrow at 9", "remind me in 20 minutes to check the stove", "wake me up at 6",
                "set a reminder for my meeting at 4", "cancel my 5 pm reminder", "delete all reminders",
                "remind me to read when i get in bed", "remind me to take an umbrella when i go out")) {
            none(s);
        }
    }

    // ------------------------------------------------------------------ answers to "Done, or remind me again?"

    @Test
    public void tamilAnswersAreUnderstood() {
        // Java's \b fails after a Tamil vowel sign, so these never matched before.
        assertEquals(TriggerRules.Answer.DONE, TriggerRules.parse("முடிந்தது").answer);
        assertEquals(TriggerRules.Answer.DONE, TriggerRules.parse("ஆச்சு").answer);
        assertEquals(TriggerRules.Answer.AGAIN, TriggerRules.parse("பிறகு").answer);
        assertEquals(TriggerRules.Answer.AGAIN, TriggerRules.parse("இன்னும் இல்லை").answer);
        assertEquals(TriggerRules.Answer.AGAIN, TriggerRules.parse("மீண்டும் சொல்லு").answer);
        assertEquals(TriggerRules.Answer.DONE, TriggerRules.parse("done").answer);
        assertEquals(TriggerRules.Answer.AGAIN, TriggerRules.parse("not done yet").answer);
    }

    // ------------------------------------------------------------------ arrival rules

    private static List<PlaceReminder> milk() {
        return Arrays.asList(new PlaceReminder("1", "buy milk", "home", "home", true, 0, 0),
                new PlaceReminder("2", "lock up", "home", "home", false, 0, 0));
    }

    @Test
    public void enterWhileAlreadyInsideIsNotAnArrival() {
        long now = 100_000_000;
        long registered = now - 60 * 60_000L; // an hour ago: past any settle window
        assertTrue(TriggerRules.due(milk(), "home", true, now, registered, Boolean.TRUE).isEmpty());
        assertEquals("1", TriggerRules.due(milk(), "home", true, now, registered, Boolean.FALSE).get(0).id);
        // Known to be outside: a real arrival right after registering still counts.
        assertEquals(1, TriggerRules.due(milk(), "home", true, now, now - 10_000, Boolean.FALSE).size());
        // Unknown: the first few minutes are Android's initial report.
        assertTrue(TriggerRules.due(milk(), "home", true, now, now - 3 * 60_000L, null).isEmpty());
        assertEquals(1, TriggerRules.due(milk(), "home", true, now, now - TriggerRules.SETTLE_MS - 1, null).size());
        // Leaving always counts.
        assertEquals("2", TriggerRules.due(milk(), "home", false, now, now - 10_000, Boolean.TRUE).get(0).id);
    }

    @Test
    public void insideAtUsesDistanceAccuracyAndAge() {
        double lat = 13.0827, lon = 80.2707;
        assertEquals(Boolean.TRUE, TriggerRules.insideAt(lat + 0.0003, lon, 20, 60_000, lat, lon, 150)); // ~33 m
        assertEquals(Boolean.FALSE, TriggerRules.insideAt(lat + 0.01, lon, 20, 60_000, lat, lon, 150)); // ~1.1 km
        assertNull("edge of the circle", TriggerRules.insideAt(lat + 0.0012, lon, 50, 60_000, lat, lon, 150)); // ~133 m ± 50
        assertNull("old fix", TriggerRules.insideAt(lat, lon, 10, TriggerRules.FIX_MAX_AGE_MS + 1, lat, lon, 150));
        assertEquals(111_195, TriggerRules.distanceMetres(0, 0, 1, 0), 50);
    }

    @Test
    public void snoozesTakenTogetherComeUpTogether() {
        Map<String, Long> s = new HashMap<>();
        s.put("a", 1_000_000L);
        s.put("b", 1_000_500L);
        s.put("c", 9_000_000L);
        List<String> g = TriggerRules.snoozeGroup(s, "a");
        assertEquals(2, g.size());
        assertTrue(g.contains("a") && g.contains("b"));
        assertTrue("already delivered", TriggerRules.snoozeGroup(s, "zzz").isEmpty());
    }

    // ------------------------------------------------------------------ circle sizes

    @Test
    public void circleFitsThePlace() {
        assertEquals(150f, new SavedPlace("home", "home", 13, 80, 10).radius(), 0.01);
        assertEquals(400f, new SavedPlace("home", "home", 13, 80, 400).radius(), 0.01);
        assertEquals(500f, new SavedPlace("home", "home", 13, 80, 3000).radius(), 0.01);
        // Chennai's box is roughly 31 km by 16 km: an 8 km circle, not 150 m around its middle.
        float chennai = SavedPlace.areaRadius(12.95, 13.23, 80.16, 80.31);
        assertTrue(String.valueOf(chennai), chennai > 7000 && chennai < 9000);
        assertEquals(chennai, new SavedPlace("chennai", "Chennai", 13.08, 80.27, 0, chennai).radius(), 0.01);
        assertEquals("a building is a spot", 0f, SavedPlace.areaRadius(13.0, 13.001, 80.0, 80.001), 0.01);
        assertEquals(20_000f, new SavedPlace("tn", "Tamil Nadu", 11, 78, 0, SavedPlace.areaRadius(8, 13.5, 76, 80.3)).radius(), 0.01);
        assertEquals(chennai, new SavedPlace("", "Chennai", 13, 80, 0, chennai).withKey("chennai", "Chennai").area, 0.01);
    }

    @Test
    public void precisionNoteForAreasAndVagueFixes() {
        assertTrue(GeoText.precisionNote(new SavedPlace("chennai", "Chennai", 13, 80, 0, 8000), false).contains("about 8 km"));
        assertTrue(GeoText.precisionNote(new SavedPlace("x", "X", 13, 80, 0, 600), false).contains("about 600 metres"));
        assertTrue(GeoText.precisionNote(new SavedPlace("office", "the office", 13, 80, 320), false).contains("300 metres"));
        assertEquals("", GeoText.precisionNote(new SavedPlace("office", "the office", 13, 80, 20), false));
        assertFalse(GeoText.precisionNote(new SavedPlace("chennai", "Chennai", 13, 80, 0, 8000), true).isEmpty());
    }

    // ------------------------------------------------------------------ conversations

    @Test
    public void callAmmaAsTheTaskIsNotRunAsACall() {
        GeoFlowsTest.Talk c = new GeoFlowsTest.Talk();
        GeoFlowsTest.Phone b = new GeoFlowsTest.Phone();
        b.places.put("home", new SavedPlace("home", "home", 13, 80, 10));
        GeoFlows.add(c, b, "", "home", true);
        assertTrue("taken as the task, not handed to the router", c.user("call amma"));
        assertEquals("Okay, I'll remind you to call amma when you reach home.", c.last());

        GeoFlowsTest.Talk c2 = new GeoFlowsTest.Talk();
        GeoFlows.add(c2, b, "", "home", true);
        assertTrue(c2.user("remind me to send the report"));
        assertEquals("send the report", b.reminders.get(1).task);

        GeoFlowsTest.Talk c3 = new GeoFlowsTest.Talk();
        GeoFlows.add(c3, b, "", "home", true);
        assertFalse("a question still runs as a new command", c3.user("what's the time"));
    }

    @Test
    public void noWithAYesWordNeverDeletes() {
        GeoFlowsTest.Talk c = new GeoFlowsTest.Talk();
        GeoFlowsTest.Phone b = new GeoFlowsTest.Phone();
        b.reminders.add(new PlaceReminder("a", "buy milk", "home", "home", true, 0, 0));
        b.reminders.add(new PlaceReminder("b", "call amma", "office", "the office", false, 0, 0));
        GeoFlows.cancel(c, b, "milk");
        assertTrue(c.user("no don't delete it"));
        assertEquals(2, b.reminders.size());
        assertEquals("Okay, I'll keep it.", c.last());

        GeoFlows.cancel(c, b, "milk");
        assertTrue(c.user("never cancel it"));
        assertEquals(2, b.reminders.size());

        GeoFlows.cancelAll(c, b);
        assertTrue(c.user("not all of them, keep them"));
        assertEquals(2, b.reminders.size());
    }

    @Test
    public void notRightDoesNotSaveTheLookup() {
        GeoFlowsTest.Talk c = new GeoFlowsTest.Talk();
        GeoFlowsTest.Phone b = new GeoFlowsTest.Phone();
        b.lookup = new SavedPlace("", "Guindy, Chennai", 13.0, 80.21, 0);
        GeoFlows.add(c, b, "call amma", "office", false);
        c.user("guindy");
        assertTrue(c.user("that's not right"));
        assertNull(b.places.get("office"));
        assertEquals("Okay, tell me the area and city again.", c.last());
    }

    @Test
    public void dontOpenDoesNotOpenSettings() {
        GeoFlowsTest.Talk c = new GeoFlowsTest.Talk();
        GeoFlowsTest.Phone b = new GeoFlowsTest.Phone();
        b.fine = false;
        GeoFlows.add(c, b, "buy milk", "home", true);
        assertTrue(c.user("don't open it"));
        assertFalse(b.settingsOpened);
        assertTrue(c.ended);
    }

    @Test
    public void keepingTheSavedPlace() {
        GeoFlowsTest.Talk c = new GeoFlowsTest.Talk();
        GeoFlowsTest.Phone b = new GeoFlowsTest.Phone();
        b.places.put("office", new SavedPlace("office", "the office", 12.0, 80.0, 10));
        GeoFlows.savePlace(c, b, "office", null);
        assertTrue(c.user("no, don't replace it"));
        assertEquals(12.0, b.places.get("office").lat, 1e-9);
    }

    @Test
    public void aTownIsWatchedAsAnAreaAndSaysSo() {
        GeoFlowsTest.Talk c = new GeoFlowsTest.Talk();
        GeoFlowsTest.Phone b = new GeoFlowsTest.Phone();
        b.lookup = new SavedPlace("", "Chennai, Tamil Nadu", 13.08, 80.27, 0, 8000);
        GeoFlows.add(c, b, "call ravi", "chennai", true);
        assertEquals("chennai", b.lastLookup);
        assertEquals("I found Chennai, Tamil Nadu. Is that Chennai?", c.last());
        assertTrue(c.user("yes"));
        assertEquals(8000f, b.places.get("chennai").radius(), 0.01);
        assertTrue(c.last(), c.last().startsWith("Okay, I'll remind you to call ravi when you reach Chennai."));
        assertTrue(c.last(), c.last().contains("within about 8 km"));
    }

    @Test
    public void unclearArrivalAnswerEndsAfterOneReAsk() {
        GeoFlowsTest.Talk c = new GeoFlowsTest.Talk();
        GeoFlowsTest.Phone b = new GeoFlowsTest.Phone();
        List<PlaceReminder> due = Collections.singletonList(new PlaceReminder("a", "buy milk", "home", "home", true, 0, 0));
        b.reminders.addAll(due);
        GeoFlows.trigger(c, b, due, false);
        assertTrue(c.user("umm"));
        assertTrue(c.user("err"));
        assertTrue("conversation closed, no loop", c.ended);
        assertNull(c.pending);
        assertEquals(1, b.reminders.size());
    }
}
