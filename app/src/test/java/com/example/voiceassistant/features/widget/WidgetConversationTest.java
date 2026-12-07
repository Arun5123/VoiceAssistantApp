package com.example.voiceassistant.features.widget;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.appwidget.AppWidgetManager;

import com.example.voiceassistant.assist.FakeConversation;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.shadows.ShadowAppWidgetManager;

/**
 * "Add the Jarvis widget" on Robolectric with the real AppWidgetManager: pinning (the launcher's
 * own dialog places it), a launcher that can't pin, an existing widget (asks before adding
 * another), refresh, and unrelated replies.
 */
@RunWith(RobolectricTestRunner.class)
public class WidgetConversationTest {
    private Application app;
    private FakeConversation c;
    private ShadowAppWidgetManager widgets;
    private final WidgetFeature feature = new WidgetFeature();

    @Before
    public void setUp() {
        app = RuntimeEnvironment.getApplication();
        c = new FakeConversation(app);
        widgets = shadowOf(AppWidgetManager.getInstance(app));
    }

    private void say(String command) {
        assertTrue(command, feature.matches(command));
        feature.handle(c, command);
    }

    @Test
    public void addAsksTheLauncherToPinIt() {
        widgets.setRequestPinAppWidgetSupported(true);
        say("add the jarvis widget to my home screen");
        assertEquals("Okay! Your phone will show the widget now. Tap Add, or drag it where you want it.", c.last());
        assertFalse(c.waiting());
    }

    @Test
    public void launcherThatCantPinGetsDirections() {
        widgets.setRequestPinAppWidgetSupported(false);
        say("put jarvis on my home screen");
        assertTrue(c.last(), c.last().startsWith("Your home screen doesn't let me add it directly."));
    }

    @Test
    public void existingWidgetNoKeepsItUpToDate() {
        widgets.setRequestPinAppWidgetSupported(true);
        widgets.createWidget(JarvisWidgetProvider.class, com.example.voiceassistant.R.layout.widget_jarvis);
        say("add the jarvis widget to my home screen");
        assertEquals("The Jarvis widget is already on your home screen. Shall I add another one?", c.last());
        assertTrue(c.user("no"));
        assertEquals("Okay, I'll keep the one you have up to date.", c.last());
    }

    @Test
    public void existingWidgetYesOrRepeatedCommandPins() {
        widgets.setRequestPinAppWidgetSupported(true);
        widgets.createWidget(JarvisWidgetProvider.class, com.example.voiceassistant.R.layout.widget_jarvis);
        say("add the jarvis widget to my home screen");
        assertTrue(c.user("add the jarvis widget"));
        assertTrue(c.last(), c.last().startsWith("Okay! Your phone will show the widget now."));
    }

    @Test
    public void unrelatedReplyRunsAsANewCommand() {
        widgets.createWidget(JarvisWidgetProvider.class, com.example.voiceassistant.R.layout.widget_jarvis);
        say("add the jarvis widget to my home screen");
        assertFalse(c.user("what's the weather"));
    }

    @Test
    public void refreshWithoutAWidgetOffersOne() {
        say("refresh my widget");
        assertEquals("There's no Jarvis widget on your home screen yet. Shall I add one?", c.last());
        assertTrue(c.user("no"));
        assertEquals("Okay.", c.last());

        widgets.createWidget(JarvisWidgetProvider.class, com.example.voiceassistant.R.layout.widget_jarvis);
        say("refresh my widget");
        assertEquals("Done, the widget is up to date.", c.last());
    }

    @Test
    public void removeExplainsHow() {
        say("remove the widget");
        assertEquals("I can't remove widgets myself. Long-press the Jarvis widget and tap Remove.", c.last());
    }
}
