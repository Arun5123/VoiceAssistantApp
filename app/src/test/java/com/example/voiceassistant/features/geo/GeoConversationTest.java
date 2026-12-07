package com.example.voiceassistant.features.geo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.Application;
import android.content.Intent;
import android.provider.Settings;

import com.example.voiceassistant.assist.FakeConversation;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.List;

/**
 * Place reminders on Robolectric with the real store and Android backend: add, the arrival
 * question (done / again / snooze), cancelling (asks first), an unrelated reply, and no location
 * permission. Nothing is looked up on the network: home is saved beforehand.
 */
@RunWith(RobolectricTestRunner.class)
public class GeoConversationTest {
    private Application app;
    private FakeConversation c;
    private final GeoFeature feature = new GeoFeature();

    @Before
    public void setUp() {
        app = RuntimeEnvironment.getApplication();
        c = new FakeConversation(app);
    }

    private void allowLocation() {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_BACKGROUND_LOCATION);
        GeoStore.savePlace(app, new SavedPlace("home", "home", 13.05, 80.25, 20));
    }

    private void say(String command) {
        assertTrue(command, feature.matches(command));
        feature.handle(c, command);
    }

    @Test
    public void addsAReminderForHome() {
        allowLocation();
        say("remind me to buy milk when i reach home");
        assertEquals("Okay, I'll remind you to buy milk when you reach home.", c.last());
        List<PlaceReminder> saved = GeoStore.reminders(app);
        assertEquals(1, saved.size());
        assertEquals("buy milk", saved.get(0).task);
        assertTrue(saved.get(0).arrive);
    }

    @Test
    public void asksForTheTaskAndTakesCallAmmaAsTheTask() {
        allowLocation();
        say("remind me when i reach home");
        assertTrue(c.last(), c.waiting());
        assertTrue(c.user("call amma"));
        assertEquals("Okay, I'll remind you to call amma when you reach home.", c.last());
        assertEquals(1, GeoStore.reminders(app).size());
    }

    @Test
    public void arrivalDoneTicksItOff() {
        allowLocation();
        say("remind me to buy milk when i reach home");
        AndroidGeoBackend b = new AndroidGeoBackend(app);
        GeoFlows.trigger(c, b, GeoStore.reminders(app), false);
        assertEquals("You've reached home. Reminder: buy milk. Done, or remind me again?", c.last());
        assertTrue(c.user("done"));
        assertEquals("Great, ticked off!", c.last());
        assertTrue(GeoStore.reminders(app).isEmpty());
    }

    @Test
    public void arrivalLaterKeepsItAndSnoozeBooksAnAlarm() {
        allowLocation();
        say("remind me to buy milk when i reach home");
        AndroidGeoBackend b = new AndroidGeoBackend(app);
        GeoFlows.trigger(c, b, GeoStore.reminders(app), false);
        assertTrue(c.user("remind me again"));
        assertTrue(c.last(), c.last().startsWith("Okay, I'll remind you again next time"));
        assertEquals(1, GeoStore.reminders(app).size());

        GeoFlows.trigger(c, b, GeoStore.reminders(app), false);
        assertTrue(c.user("in 10 minutes"));
        assertEquals("Okay, I'll remind you again in 10 minutes.", c.last());
        assertEquals(1, GeoStore.reminders(app).size());
        assertEquals(1, GeoStore.snoozes(app).size());
    }

    @Test
    public void arrivalUnrelatedReplyRunsAsANewCommand() {
        allowLocation();
        say("remind me to buy milk when i reach home");
        GeoFlows.trigger(c, new AndroidGeoBackend(app), GeoStore.reminders(app), false);
        assertFalse(c.user("what's the weather today"));
        assertEquals(1, GeoStore.reminders(app).size());
    }

    @Test
    public void cancelAsksFirstAndNoKeepsIt() {
        allowLocation();
        say("remind me to buy milk when i reach home");
        say("cancel the milk reminder");
        assertTrue(c.last(), c.waiting());
        assertTrue(c.user("no don't cancel it"));
        assertEquals("Okay, I'll keep it.", c.last());
        assertEquals(1, GeoStore.reminders(app).size());

        say("cancel the milk reminder");
        assertTrue(c.user("yes"));
        assertEquals("Done, it's cancelled.", c.last());
        assertTrue(GeoStore.reminders(app).isEmpty());
    }

    @Test
    public void withoutLocationItExplainsAndOffersSettings() {
        say("remind me to buy milk when i reach home");
        assertTrue(c.last(), c.last().contains("I need your precise location"));
        assertTrue(c.user("no"));
        assertTrue(c.last(), c.last().startsWith("Okay. You can allow it later"));
        assertTrue(GeoStore.reminders(app).isEmpty());
        assertEquals(null, shadowOf(app).getNextStartedActivity());
    }

    @Test
    public void withoutLocationYesOpensTheAppSettingsPage() {
        say("remind me to buy milk when i reach home");
        assertTrue(c.user("yes"));
        Intent opened = shadowOf(app).getNextStartedActivity();
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, opened.getAction());
    }

    @Test
    public void withoutLocationUnrelatedReplyRunsAsANewCommand() {
        say("remind me to buy milk when i reach home");
        assertFalse(c.user("play some music"));
    }

    @Test
    public void foregroundOnlyLocationSavesThenOffersSettings() {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION);
        GeoStore.savePlace(app, new SavedPlace("home", "home", 13.05, 80.25, 20));
        say("remind me to buy milk when i reach home");
        assertEquals(1, GeoStore.reminders(app).size());
        assertTrue(c.last(), c.last().contains("Allow all the time"));
        assertTrue(c.user("not now"));
        assertEquals(1, GeoStore.reminders(app).size());
    }
}
