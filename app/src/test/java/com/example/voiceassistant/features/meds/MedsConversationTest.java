package com.example.voiceassistant.features.meds;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.AlarmManager;
import android.app.Application;
import android.app.NotificationManager;
import android.content.Intent;

import com.example.voiceassistant.assist.FakeConversation;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.shadows.ShadowAlarmManager;

import java.util.ArrayList;
import java.util.List;

/**
 * The medicine tracker on Robolectric with the real store and alarms: adding (and its daily
 * alarm), the time question, removing (asks first), the dose-time question (taken / later / skip /
 * unrelated) and the "not marked" fallback without notification permission.
 */
@RunWith(RobolectricTestRunner.class)
public class MedsConversationTest {
    private Application app;
    private FakeConversation c;
    private final MedsFeature feature = new MedsFeature();

    @Before
    public void setUp() {
        app = RuntimeEnvironment.getApplication();
        c = new FakeConversation(app);
    }

    private void say(String command) {
        assertTrue(command, feature.matches(command));
        feature.handle(c, command);
    }

    /** The medicine tracker's own alarms (the app books others at start). */
    private int alarms() {
        int n = 0;
        for (ShadowAlarmManager.ScheduledAlarm a : shadowOf(app.getSystemService(AlarmManager.class)).getScheduledAlarms()) {
            Intent i = a.operation == null ? null : shadowOf(a.operation).getSavedIntent();
            if (i != null && i.getComponent() != null && i.getComponent().getClassName().equals(MedsReceiver.class.getName())) n++;
        }
        return n;
    }

    @Test
    public void addingBooksTheDailyQuestion() {
        say("add my bp tablet at 8 am every day");
        assertTrue(c.last(), c.last().startsWith("Done. Every day at"));
        assertEquals(1, new MedsStore(app).load().doses.size());
        assertEquals(1, alarms());
        say("list my medicines");
        assertTrue(c.last(), c.last().toLowerCase().contains("bp tablet"));
    }

    @Test
    public void asksTheTimeWhenMissing() {
        say("add my iron tablet");
        assertTrue(c.last(), c.last().startsWith("What time do you take your"));
        assertTrue(c.user("after dinner"));
        assertTrue(c.last(), c.last().startsWith("Done. Every day at"));
        assertEquals(1, new MedsStore(app).load().doses.size());
    }

    @Test
    public void timeQuestionNoAddsNothingAndUnrelatedRunsAsCommand() {
        say("add my iron tablet");
        assertTrue(c.user("no"));
        assertEquals("Okay, I haven't added it.", c.last());
        assertTrue(new MedsStore(app).load().doses.isEmpty());

        say("add my iron tablet");
        assertFalse(c.user("what's the weather"));
        assertTrue(new MedsStore(app).load().doses.isEmpty());
    }

    @Test
    public void removeAsksFirst() {
        say("add my bp tablet at 8 am every day");
        say("remove the bp tablet medicine");
        assertTrue(c.waiting());
        assertTrue(c.user("no"));
        assertEquals("Okay, I've kept it.", c.last());
        assertEquals(1, new MedsStore(app).load().doses.size());
        say("remove the bp tablet medicine");
        assertTrue(c.user("yes"));
        assertTrue(c.last(), c.last().startsWith("Done, I've removed your"));
        assertTrue(new MedsStore(app).load().doses.isEmpty());
        assertEquals(0, alarms());
    }

    /** Records what the dose-time question decided. */
    private static final class Answers implements MedsPrompt.Actions {
        final List<String> done = new ArrayList<>();
        @Override public void taken() { done.add("taken"); }
        @Override public void later(int minutes) { done.add("later " + minutes); }
        @Override public void skip() { done.add("skip"); }
        @Override public void giveUp() { done.add("give up"); }
    }

    @Test
    public void doseTimeYesMarksTaken() {
        Answers a = new Answers();
        MedsPrompt.ask(c, "BP tablet", false, a);
        assertEquals("Time for your BP tablet. Have you taken it?", c.last());
        assertTrue(c.user("yes"));
        assertEquals(List.of("taken"), a.done);
        assertEquals("Great, I've marked it as taken.", c.last());
    }

    @Test
    public void doseTimeNotYetAsksAgainLaterAndSecondNoGivesUp() {
        Answers a = new Answers();
        MedsPrompt.ask(c, "BP tablet", false, a);
        assertTrue(c.user("not yet"));
        assertEquals("Okay, I'll ask again in 15 minutes.", c.last());
        MedsPrompt.ask(c, "BP tablet", true, a);
        assertTrue(c.user("no"));
        assertEquals(List.of("later 15", "give up"), a.done);
    }

    @Test
    public void doseTimeSkipAndUnrelated() {
        Answers a = new Answers();
        MedsPrompt.ask(c, "BP tablet", false, a);
        assertTrue(c.user("skip it today"));
        assertEquals(List.of("skip"), a.done);
        MedsPrompt.ask(c, "BP tablet", false, a);
        assertFalse(c.user("what is the capital of france please"));
        assertEquals(List.of("skip"), a.done);
    }

    @Test
    public void tookItIsLoggedAndStatusSaysSo() {
        say("add my bp tablet at 8 am every day");
        say("i took my bp tablet");
        assertTrue(c.last(), c.last().contains("marked"));
        say("did i take my bp tablet");
        assertFalse(c.last(), c.last().contains("Have you taken it"));
    }

    @Test
    public void withoutNotificationPermissionTheFallbackIsQuiet() {
        say("add my bp tablet at 8 am every day");
        Dose d = new MedsStore(app).load().doses.get(0);
        // Jarvis isn't running (can't talk) and notifications aren't allowed: no crash, nothing posted.
        Intent i = new Intent(app, MedsReceiver.class)
                .putExtra(MedsAlarms.EXTRA_ID, d.id)
                .putExtra(MedsAlarms.EXTRA_STEP, MedsAlarms.STEP_NOTIFY);
        new MedsReceiver().onReceive(app, i);
        NotificationManager nm = app.getSystemService(NotificationManager.class);
        assertTrue(shadowOf(nm).getAllNotifications().isEmpty());
        assertNull(shadowOf(app).getNextStartedActivity());
    }
}
