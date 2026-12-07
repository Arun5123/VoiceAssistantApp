package com.example.voiceassistant.features.geo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import com.example.voiceassistant.utils.Conversation;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/** The place-reminder conversations end to end, on a plain JVM (fake phone, scripted user). */
public class GeoFlowsTest {

    // ------------------------------------------------------------------ fakes

    /** A scripted user: records what Jarvis says and hands the next line to the pending question. */
    static final class Talk implements Conversation {
        private static final Pattern YES = Pattern.compile("\\b(?:yes|yeah|yep|ok|okay|sure|go ahead|do it|correct)\\b");
        private static final Pattern NO = Pattern.compile("\\b(?:no|nope|cancel|don't|dont|stop)\\b");
        final List<String> said = new ArrayList<>();
        Reply pending;
        boolean ended;
        boolean launched;

        boolean user(String text) {
            Reply p = pending;
            pending = null;
            return p != null && p.handle(text);
        }

        String last() {
            return said.isEmpty() ? "" : said.get(said.size() - 1);
        }

        @Override public Context context() { return null; }
        @Override public boolean tamil() { return false; }
        @Override public String t(String tamil, String english) { return english; }
        @Override public void reply(String text) { said.add(text); }
        @Override public void say(String text, boolean keep, Runnable after) { said.add(text); ended = !keep; if (after != null) after.run(); }
        @Override public void progress(String text, Runnable afterSpoken) { said.add(text); if (afterSpoken != null) afterSpoken.run(); }
        @Override public void ask(String question, Reply handler) { said.add(question); pending = handler; }
        @Override public void launchAndEnd(boolean ok, String message) { launched = ok; said.add(message); }
        @Override public String original() { return null; }
        @Override public boolean isYes(String r) { return !NO.matcher(r.toLowerCase()).find() && YES.matcher(r.toLowerCase()).find(); }
        @Override public boolean isNo(String r) { return NO.matcher(r.toLowerCase()).find(); }
    }

    static final class Phone implements GeoBackend {
        boolean fine = true;
        boolean background = true;
        double[] here = {13.08, 80.27, 20};
        SavedPlace lookup;
        String lastLookup;
        final Map<String, SavedPlace> places = new HashMap<>();
        final List<PlaceReminder> reminders = new ArrayList<>();
        final Map<String, Integer> snoozed = new HashMap<>();
        boolean settingsOpened;
        int ids;

        @Override public boolean hasFineLocation() { return fine; }
        @Override public boolean hasBackgroundLocation() { return background; }
        @Override public SavedPlace place(String key) { return places.get(key); }
        @Override public void savePlace(SavedPlace p) { places.put(p.key, p); }
        @Override public List<PlaceReminder> reminders() { return new ArrayList<>(reminders); }
        @Override public void addReminder(PlaceReminder r) { reminders.add(r); }
        @Override public void removeReminder(String id) { reminders.removeIf(r -> r.id.equals(id)); }
        @Override public void markFired(String id, long when) { }
        @Override public void snooze(PlaceReminder r, int minutes) { snoozed.put(r.id, minutes); }
        @Override public void currentLocation(Consumer<double[]> cb) { cb.accept(here); }
        @Override public void geocode(String q, Consumer<SavedPlace> cb) { lastLookup = q; cb.accept(lookup); }
        @Override public boolean openLocationSettings() { settingsOpened = true; return true; }
        @Override public long now() { return 1_000_000; }
        @Override public String newId() { return "r" + (++ids); }
    }

    private static SavedPlace home() {
        return new SavedPlace("home", "home", 13.0, 80.2, 10);
    }

    // ------------------------------------------------------------------ adding

    @Test
    public void addsForAKnownPlace() {
        Talk c = new Talk();
        Phone b = new Phone();
        b.places.put("home", home());
        GeoFlows.add(c, b, "buy milk", "home", true);
        assertEquals("Okay, I'll remind you to buy milk when you reach home.", c.last());
        assertEquals(1, b.reminders.size());
        assertEquals("home", b.reminders.get(0).placeKey);
        assertTrue(b.reminders.get(0).arrive);
    }

    @Test
    public void asksWhereHomeIsAndUsesHere() {
        Talk c = new Talk();
        Phone b = new Phone();
        GeoFlows.add(c, b, "buy milk", "home", true);
        assertTrue(c.last(), c.last().startsWith("Where is home?"));
        assertTrue(c.user("here"));
        assertNotNull(b.places.get("home"));
        assertEquals(13.08, b.places.get("home").lat, 1e-9);
        assertEquals("Okay, I'll remind you to buy milk when you reach home.", c.last());
    }

    @Test
    public void looksUpTheOfficeAndConfirms() {
        Talk c = new Talk();
        Phone b = new Phone();
        b.lookup = new SavedPlace("", "Guindy, Chennai", 13.0, 80.21, 0);
        GeoFlows.add(c, b, "call amma", "office", false);
        assertTrue(c.last().startsWith("Where is your office?"));
        assertTrue(c.user("guindy chennai"));
        assertEquals("guindy chennai", b.lastLookup);
        assertEquals("I found Guindy, Chennai. Is that your office?", c.last());
        assertTrue(c.user("yes"));
        assertEquals("office", b.places.get("office").key);
        assertEquals("Okay, I'll remind you to call amma when you leave the office.", c.last());
    }

    @Test
    public void wrongLookupAsksAgainThenGivesUpPolitely() {
        Talk c = new Talk();
        Phone b = new Phone();
        b.lookup = new SavedPlace("", "Guindy, Chennai", 13.0, 80.21, 0);
        GeoFlows.add(c, b, "call amma", "office", false);
        c.user("guindy");
        assertTrue(c.user("no"));
        assertEquals("Okay, tell me the area and city again.", c.last());
        c.user("tidel park chennai");
        assertTrue(c.user("no"));
        assertTrue(c.last(), c.last().contains("save this place as office"));
        assertTrue(b.reminders.isEmpty());
    }

    @Test
    public void asksForAMissingTaskAndAMissingPlace() {
        Talk c = new Talk();
        Phone b = new Phone();
        b.places.put("home", home());
        GeoFlows.add(c, b, "", null, false);
        assertEquals("Sure. What should I remind you about when you leave?", c.last());
        assertTrue(c.user("to lock the door"));
        assertEquals("When you leave where: home or the office?", c.last());
        assertTrue(c.user("home"));
        assertEquals("Okay, I'll remind you to lock the door when you leave home.", c.last());
    }

    @Test
    public void unrelatedAnswerRunsAsANewCommand() {
        Talk c = new Talk();
        Phone b = new Phone();
        GeoFlows.add(c, b, "buy milk", "home", true);
        assertFalse(c.user("what's the weather today"));
        assertTrue(b.reminders.isEmpty());
    }

    @Test
    public void withoutPermissionExplainsAndOffersSettings() {
        Talk c = new Talk();
        Phone b = new Phone();
        b.fine = false;
        GeoFlows.add(c, b, "buy milk", "home", true);
        assertTrue(c.last(), c.last().contains("Allow all the time"));
        assertTrue(c.user("yes"));
        assertTrue(b.settingsOpened);
        assertTrue(c.launched);
        assertTrue(b.reminders.isEmpty());
    }

    @Test
    public void withoutBackgroundLocationSavesThenOffersSettings() {
        Talk c = new Talk();
        Phone b = new Phone();
        b.background = false;
        b.places.put("home", home());
        GeoFlows.add(c, b, "buy milk", "home", true);
        assertEquals(1, b.reminders.size());
        assertTrue(c.last(), c.last().contains("Shall I open the settings page?"));
        assertTrue(c.user("no thanks"));
        assertFalse(b.settingsOpened);
    }

    @Test
    public void duplicateIsNotAddedTwice() {
        Talk c = new Talk();
        Phone b = new Phone();
        b.places.put("home", home());
        GeoFlows.add(c, b, "buy milk", "home", true);
        GeoFlows.add(c, b, "buy milk", "home", true);
        assertEquals(1, b.reminders.size());
        assertTrue(c.last().startsWith("You already have that one"));
    }

    // ------------------------------------------------------------------ listing, cancelling, saving

    @Test
    public void listsAndCancelsWithAYes() {
        Talk c = new Talk();
        Phone b = new Phone();
        b.reminders.add(new PlaceReminder("a", "buy milk", "home", "home", true, 0, 0));
        b.reminders.add(new PlaceReminder("b", "call amma", "office", "the office", false, 0, 0));
        GeoFlows.list(c, b, null);
        assertEquals("You have 2 place reminders: when you reach home, buy milk; and when you leave the office, call amma.", c.last());

        GeoFlows.cancel(c, b, "milk");
        assertEquals("Cancel the reminder to buy milk when you reach home?", c.last());
        assertTrue(c.user("no"));
        assertEquals(2, b.reminders.size());

        GeoFlows.cancel(c, b, "milk");
        assertTrue(c.user("yes"));
        assertEquals(1, b.reminders.size());
        assertEquals("b", b.reminders.get(0).id);
    }

    @Test
    public void cancelAllAsksFirst() {
        Talk c = new Talk();
        Phone b = new Phone();
        b.reminders.add(new PlaceReminder("a", "buy milk", "home", "home", true, 0, 0));
        b.reminders.add(new PlaceReminder("b", "call amma", "office", "the office", false, 0, 0));
        GeoFlows.cancelAll(c, b);
        assertEquals("Cancel all 2 place reminders?", c.last());
        assertTrue(c.user("yes"));
        assertTrue(b.reminders.isEmpty());
    }

    @Test
    public void emptyListSuggestsAnExample() {
        Talk c = new Talk();
        GeoFlows.list(c, new Phone(), null);
        assertTrue(c.last().contains("remind me to buy milk when I reach home"));
    }

    @Test
    public void savesThisPlaceAsOfficeAndAsksBeforeReplacing() {
        Talk c = new Talk();
        Phone b = new Phone();
        GeoFlows.savePlace(c, b, "office", null);
        assertNotNull(b.places.get("office"));
        assertTrue(c.last(), c.last().startsWith("Saved. That's your office now."));

        b.here = new double[]{12.9, 80.1, 400};
        GeoFlows.savePlace(c, b, "office", null);
        assertEquals("You've already saved the office. Shall I replace it with where you are now?", c.last());
        assertTrue(c.user("yes"));
        assertEquals(12.9, b.places.get("office").lat, 1e-9);
        assertTrue(c.last(), c.last().contains("accurate to about 400 metres"));
    }

    // ------------------------------------------------------------------ the moment it fires

    private static List<PlaceReminder> milk() {
        return Arrays.asList(new PlaceReminder("a", "buy milk", "home", "home", true, 0, 0));
    }

    @Test
    public void arrivalAsksDoneOrAgain() {
        Talk c = new Talk();
        Phone b = new Phone();
        b.reminders.addAll(milk());
        GeoFlows.trigger(c, b, milk(), false);
        assertEquals("You've reached home. Reminder: buy milk. Done, or remind me again?", c.last());
        assertTrue(c.user("done"));
        assertTrue(b.reminders.isEmpty());
        assertTrue(c.ended);
    }

    @Test
    public void againKeepsItForNextTime() {
        Talk c = new Talk();
        Phone b = new Phone();
        b.reminders.addAll(milk());
        GeoFlows.trigger(c, b, milk(), false);
        assertTrue(c.user("remind me again"));
        assertEquals("Okay, I'll remind you again next time you reach home.", c.last());
        assertEquals(1, b.reminders.size());
    }

    @Test
    public void snoozeInMinutes() {
        Talk c = new Talk();
        Phone b = new Phone();
        b.reminders.addAll(milk());
        GeoFlows.trigger(c, b, milk(), false);
        assertTrue(c.user("remind me in 10 minutes"));
        assertEquals(Integer.valueOf(10), b.snoozed.get("a"));
        assertEquals("Okay, I'll remind you again in 10 minutes.", c.last());
    }

    @Test
    public void unclearAnswerIsAskedAgainNotSearched() {
        Talk c = new Talk();
        Phone b = new Phone();
        b.reminders.addAll(milk());
        GeoFlows.trigger(c, b, milk(), false);
        assertTrue(c.user("hmm"));
        assertEquals("Sorry, I didn't get that. Is it done, or shall I remind you again?", c.last());
        assertTrue(c.user("hmm"));
        assertEquals(1, b.reminders.size());
        assertTrue(c.last().startsWith("Okay, I'll remind you again next time"));
    }

    @Test
    public void snoozedReminderSkipsThePlaceLine() {
        Talk c = new Talk();
        GeoFlows.trigger(c, new Phone(), milk(), true);
        assertEquals("Reminder: buy milk. Done, or remind me again?", c.last());
        assertNull(c.original());
    }
}
