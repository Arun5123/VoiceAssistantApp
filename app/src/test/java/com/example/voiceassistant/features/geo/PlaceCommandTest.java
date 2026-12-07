package com.example.voiceassistant.features.geo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;

/** Place-reminder commands are understood, and everyday timed reminders are left alone. */
public class PlaceCommandTest {
    private static final Collection<String> NO_PLACES = Collections.emptySet();
    private static final Collection<String[]> NO_REMINDERS = Collections.emptyList();

    private static PlaceCommand p(String s) {
        return PlaceCommand.parse(s, NO_PLACES, NO_REMINDERS);
    }

    private static void add(String command, String task, String place, boolean arrive) {
        PlaceCommand c = p(command);
        assertEquals(command, PlaceCommand.Kind.ADD, c.kind);
        assertEquals(command, task, c.task);
        assertEquals(command, place, c.place);
        assertEquals(command, arrive, c.arrive);
    }

    @Test
    public void remindWhenReaching() {
        add("remind me to buy milk when I reach home", "buy milk", "home", true);
        add("remind me to buy milk when i get home", "buy milk", "home", true);
        add("please remind me to water the plants when i come home", "water the plants", "home", true);
        add("remind me to check the post when i'm back home", "check the post", "home", true);
        add("remind me to switch on the geyser when im at home", "switch on the geyser", "home", true);
        add("remind me to buy vegetables when I reach my house", "buy vegetables", "home", true);
        add("jarvis remind me to submit the report when i get to work", "submit the report", "office", true);
    }

    @Test
    public void remindWhenLeaving() {
        add("remind me to call amma when I leave the office", "call amma", "office", false);
        add("remind me to take my umbrella when i am leaving home", "take my umbrella", "home", false);
        add("remind me to lock the door when i leave", "lock the door", null, false);
        add("remind me to take lunch when i leave for the office", "take lunch", null, false);
        add("remind me to switch off the lights before leaving home", "switch off the lights", "home", false);
    }

    @Test
    public void placeFirstOrTaskAfter() {
        add("when I get to the office remind me to submit the report", "submit the report", "office", true);
        add("remind me when I reach home to buy milk", "buy milk", "home", true);
        add("once i reach the office remind me about the meeting", "the meeting", "office", true);
        add("on reaching home remind me to call ravi", "call ravi", "home", true);
        add("remind me when i reach home", "", "home", true);
    }

    @Test
    public void namedTownsAndSavedPlaces() {
        add("remind me to call ravi when i reach chennai", "call ravi", "chennai", true);
        add("remind me to buy flowers when i get to the temple", "buy flowers", "the temple".replace("the ", ""), true);
        add("remind me to return the book when i go to amma's house", "return the book", "amma's house", true);
        PlaceCommand saved = PlaceCommand.parse("remind me to pay rent when i get to ravis", Collections.singleton("ravis"), NO_REMINDERS);
        assertEquals(PlaceCommand.Kind.ADD, saved.kind);
        assertEquals("ravis", saved.place);
    }

    @Test
    public void leavesOrdinaryRemindersAlone() {
        assertEquals(PlaceCommand.Kind.NONE, p("remind me to call amma at 5 pm").kind);
        assertEquals(PlaceCommand.Kind.NONE, p("remind me to call amma when i get time").kind);
        assertEquals(PlaceCommand.Kind.NONE, p("remind me to rest when i get tired").kind);
        assertEquals(PlaceCommand.Kind.NONE, p("remind me to pay the bill when i get my salary").kind);
        assertEquals(PlaceCommand.Kind.NONE, p("remind me in 10 minutes").kind);
        assertEquals(PlaceCommand.Kind.NONE, p("remind me to stretch when i reach my goal").kind);
        assertEquals(PlaceCommand.Kind.NONE, p("remind me to rest when i reach 10000 steps").kind);
        assertEquals(PlaceCommand.Kind.NONE, p("remind me to read when i go to bed").kind);
        assertEquals(PlaceCommand.Kind.NONE, p("remind me to call when i get there").kind);
        assertEquals(PlaceCommand.Kind.NONE, p("what are my reminders").kind);
        assertEquals(PlaceCommand.Kind.NONE, p("take me home").kind);
        assertEquals(PlaceCommand.Kind.NONE, p("when should i leave for the office").kind);
        assertEquals(PlaceCommand.Kind.NONE, p("what time do i reach home").kind);
        assertEquals(PlaceCommand.Kind.NONE, p("cancel the milk reminder").kind); // no such place reminder
    }

    @Test
    public void listing() {
        assertEquals(PlaceCommand.Kind.LIST, p("what are my place reminders").kind);
        assertEquals(PlaceCommand.Kind.LIST, p("show my location reminders").kind);
        assertEquals(PlaceCommand.Kind.LIST, p("place reminders").kind);
        PlaceCommand home = p("any reminders for home");
        assertEquals(PlaceCommand.Kind.LIST, home.kind);
        assertEquals("home", home.place);
        assertEquals("office", p("what reminders do i have when i reach the office").place);
    }

    @Test
    public void cancelling() {
        Collection<String[]> reminders = Arrays.asList(new String[]{"buy milk", "home"}, new String[]{"call amma", "office"});
        PlaceCommand c = PlaceCommand.parse("cancel the milk reminder", NO_PLACES, reminders);
        assertEquals(PlaceCommand.Kind.CANCEL, c.kind);
        assertEquals("milk", c.text);
        assertEquals(PlaceCommand.Kind.CANCEL, PlaceCommand.parse("delete the reminder to call amma", NO_PLACES, reminders).kind);
        assertEquals(PlaceCommand.Kind.NONE, PlaceCommand.parse("cancel the gym reminder", NO_PLACES, reminders).kind);
        assertEquals(PlaceCommand.Kind.CANCEL_ALL, p("delete all place reminders").kind);
        assertEquals(PlaceCommand.Kind.CANCEL_ALL, p("cancel my location reminders").kind);
        assertEquals(PlaceCommand.Kind.CANCEL, p("cancel the home place reminder").kind);
    }

    @Test
    public void scoring() {
        assertTrue(PlaceCommand.score("milk", "buy milk", "home") > 0);
        assertTrue(PlaceCommand.score("home", "buy milk", "home") > 0);
        assertEquals(0, PlaceCommand.score("bread", "buy milk", "home"));
        assertTrue(PlaceCommand.score("call amma", "call amma", "office") > PlaceCommand.score("amma", "call amma", "office"));
    }

    @Test
    public void savingPlaces() {
        PlaceCommand office = p("save this place as office");
        assertEquals(PlaceCommand.Kind.SAVE_PLACE, office.kind);
        assertEquals("office", office.place);
        assertNull(office.text);
        assertEquals("office", p("set my current location as my work").place);
        assertEquals("gym", p("this is my gym").place);
        PlaceCommand at = p("my office is in guindy chennai");
        assertEquals(PlaceCommand.Kind.SAVE_PLACE, at.kind);
        assertEquals("guindy chennai", at.text);
        assertNull(p("set my office location to here").text);
        // Home belongs to the places feature (navigation home address).
        assertEquals(PlaceCommand.Kind.NONE, p("save this place as home").kind);
        assertEquals(PlaceCommand.Kind.NONE, p("this is my phone").kind);
        assertEquals(PlaceCommand.Kind.NONE, p("save this as a note").kind);
        assertEquals("gym", p("save this as my gym").place);
        assertEquals("ravi's house", p("save this location as ravi's house").place);
    }

    @Test
    public void hereAnswers() {
        assertTrue(PlaceCommand.isHere("here"));
        assertTrue(PlaceCommand.isHere("I'm here now"));
        assertTrue(PlaceCommand.isHere("this place"));
        assertTrue(PlaceCommand.isHere("I am at home now"));
        assertFalse(PlaceCommand.isHere("anna nagar chennai"));
    }

    @Test
    public void cleanTask() {
        assertEquals("buy milk", PlaceCommand.cleanTask("to buy milk please"));
        assertEquals("call amma", PlaceCommand.cleanTask("I need to call amma"));
    }
}
