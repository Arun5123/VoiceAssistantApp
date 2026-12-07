package com.example.voiceassistant.features.safety;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.content.Intent;
import android.os.Looper;

import com.example.voiceassistant.assist.FakeConversation;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.time.Duration;

/**
 * The SOS conversation on Robolectric. No SMS permission and no telephony are granted, so nothing
 * can ever be texted: the send path ends in the Messages app with the text ready (an intent only).
 */
@RunWith(RobolectricTestRunner.class)
public class SosConversationTest {
    private Application app;
    private FakeConversation c;
    private final SosFeature sos = new SosFeature();

    @Before
    public void setUp() {
        app = RuntimeEnvironment.getApplication();
        app.getSharedPreferences(SafetyStore.PREFS, 0).edit().clear().commit();
        app.getSharedPreferences("location_cache", 0).edit().clear().commit();
        c = new FakeConversation(app);
    }

    @After
    public void tearDown() {
        // Leave no countdown running for the next test.
        if (c.waiting()) c.user("cancel");
        idle(Duration.ofMinutes(5));
    }

    private static void idle(Duration d) {
        shadowOf(Looper.getMainLooper()).idleFor(d);
    }

    @Test public void noContactsOffers112() {
        assertTrue(sos.matches("send sos"));
        sos.handle(c, "send sos");
        assertTrue(c.last().contains("haven't added any emergency contacts"));
        assertTrue(c.user("no"));
        assertEquals("Okay. Please stay safe.", c.last());
        assertFalse(c.last().toLowerCase().contains("sir"));
    }

    @Test public void cancelDuringCountdownSendsNothing() {
        SafetyStore.addContact(app, "Amma", "+91 98765 43210");
        sos.handle(c, "emergency");
        assertTrue(c.last(), c.last().startsWith("Sending an emergency message to Amma in 10 seconds."));
        assertTrue(c.user("cancel"));
        assertTrue(c.last(), c.last().startsWith("Okay, I've cancelled it. Nothing was sent."));
        int said = c.said.size();
        idle(Duration.ofSeconds(30));
        assertEquals(said, c.said.size());
        assertNull(shadowOf(app).getNextStartedActivity());
    }

    @Test public void unclearReplyKeepsCountingAndSecondSosDoesNotRestart() {
        SafetyStore.addContact(app, "Amma", "9876543210");
        sos.handle(c, "sos");
        assertTrue(c.user("what"));
        assertTrue(c.last(), c.last().startsWith("Sending in "));
        // "sos" said again after the wake word reaches the same countdown.
        assertTrue(sos.matches("sos"));
        sos.handle(c, "sos");
        assertTrue(c.last(), c.last().startsWith("Sending in "));
        assertTrue(sos.matches("cancel"));
        sos.handle(c, "cancel");
        assertTrue(c.last().contains("cancelled"));
    }

    @Test public void withoutSmsPermissionOpensMessagesWithSavedLocation() {
        SafetyStore.addContact(app, "Amma", "9876543210");
        // Location is off: only the location Jarvis saved an hour ago is left.
        LocationCache.save(app, new LocationFix(13.0827, 80.2707, 20f, System.currentTimeMillis() - 3_600_000L));
        sos.handle(c, "sos");
        assertTrue(c.user("send now"));
        idle(Duration.ofSeconds(10));
        assertTrue(c.last(), c.last().startsWith("The emergency text is ready in Messages."));
        Intent i = shadowOf(app).getNextStartedActivity();
        assertNotNull(i);
        assertEquals(Intent.ACTION_SENDTO, i.getAction());
        String body = i.getStringExtra("sms_body");
        assertTrue(body, body.contains("Last known location: https://maps.google.com/?q=13.082700,80.270700"));
        // Nothing was texted by Jarvis, so "I'm safe" is not taken as an SOS follow-up.
        assertFalse(sos.matches("i'm safe"));
    }
}
