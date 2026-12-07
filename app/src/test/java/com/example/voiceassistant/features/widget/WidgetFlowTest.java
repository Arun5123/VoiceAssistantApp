package com.example.voiceassistant.features.widget;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** The spoken widget conversations with a scripted user and a fake home screen: nothing is placed for real. */
public class WidgetFlowTest {
    /** A home screen that records what was asked of it. */
    static final class FakeHome implements WidgetFlow.Home {
        boolean canPin = true;
        boolean pinWorks = true;
        int count;
        int pins;
        int refreshes;

        @Override public boolean canPin() { return canPin; }
        @Override public int count() { return count; }
        @Override public boolean pin() { pins++; return pinWorks; }
        @Override public void refresh() { refreshes++; }
    }

    @Test
    public void addsWhenNoneYet() {
        FakeHome home = new FakeHome();
        ScriptedConversation c = new ScriptedConversation();
        WidgetFlow.start(c, home, WidgetFlow.Kind.ADD);
        assertEquals(1, home.pins);
        assertEquals("Okay! Your phone will show the widget now. Tap Add, or drag it where you want it.", c.last());
        assertFalse(c.waiting());
    }

    @Test
    public void launcherWithoutPinningGetsDirections() {
        FakeHome home = new FakeHome();
        home.canPin = false;
        ScriptedConversation c = new ScriptedConversation();
        WidgetFlow.start(c, home, WidgetFlow.Kind.ADD);
        assertEquals(0, home.pins);
        assertTrue(c.last(), c.last().contains("Long-press an empty spot on the home screen, tap Widgets"));
    }

    @Test
    public void refusedPinGetsDirections() {
        FakeHome home = new FakeHome();
        home.pinWorks = false;
        ScriptedConversation c = new ScriptedConversation();
        WidgetFlow.start(c, home, WidgetFlow.Kind.ADD);
        assertEquals(1, home.pins);
        assertTrue(c.last(), c.last().startsWith("Your home screen doesn't let me add it directly."));
    }

    @Test
    public void alreadyThereAsksBeforeAddingAnother() {
        FakeHome home = new FakeHome();
        home.count = 1;
        ScriptedConversation c = new ScriptedConversation();
        WidgetFlow.start(c, home, WidgetFlow.Kind.ADD);
        assertEquals("The Jarvis widget is already on your home screen. Shall I add another one?", c.last());
        assertEquals(0, home.pins);
        assertTrue(c.user("add another one"));
        assertEquals(1, home.pins);
    }

    @Test
    public void alreadyThereNoKeepsIt() {
        FakeHome home = new FakeHome();
        home.count = 1;
        ScriptedConversation c = new ScriptedConversation();
        WidgetFlow.start(c, home, WidgetFlow.Kind.ADD);
        assertTrue(c.user("no thanks"));
        assertEquals(0, home.pins);
        assertEquals(1, home.refreshes);
        assertEquals("Okay, I'll keep the one you have up to date.", c.last());
    }

    @Test
    public void unrelatedAnswerRunsAsANewCommand() {
        FakeHome home = new FakeHome();
        home.count = 2;
        ScriptedConversation c = new ScriptedConversation();
        WidgetFlow.start(c, home, WidgetFlow.Kind.ADD);
        assertFalse(c.user("add milk to my shopping list"));
        assertEquals(0, home.pins);
    }

    @Test
    public void refreshWithAWidget() {
        FakeHome home = new FakeHome();
        home.count = 1;
        ScriptedConversation c = new ScriptedConversation();
        WidgetFlow.start(c, home, WidgetFlow.Kind.REFRESH);
        assertEquals(1, home.refreshes);
        assertEquals("Done, the widget is up to date.", c.last());
    }

    @Test
    public void refreshWithoutAWidgetOffersToAdd() {
        FakeHome home = new FakeHome();
        ScriptedConversation c = new ScriptedConversation();
        WidgetFlow.start(c, home, WidgetFlow.Kind.REFRESH);
        assertEquals("There's no Jarvis widget on your home screen yet. Shall I add one?", c.last());
        assertTrue(c.user("yes please"));
        assertEquals(1, home.pins);

        ScriptedConversation c2 = new ScriptedConversation();
        WidgetFlow.start(c2, home, WidgetFlow.Kind.REFRESH);
        assertTrue(c2.user("no"));
        assertEquals("Okay.", c2.last());
        assertEquals(1, home.pins);
    }

    @Test
    public void removeExplainsHow() {
        FakeHome home = new FakeHome();
        home.count = 1;
        ScriptedConversation c = new ScriptedConversation();
        WidgetFlow.start(c, home, WidgetFlow.Kind.REMOVE);
        assertEquals("I can't remove widgets myself. Long-press the Jarvis widget and tap Remove.", c.last());
        assertEquals(0, home.pins);
    }

    @Test
    public void tamilReplies() {
        FakeHome home = new FakeHome();
        ScriptedConversation c = new ScriptedConversation();
        c.tamil = true;
        WidgetFlow.start(c, home, WidgetFlow.Kind.ADD);
        assertTrue(c.last(), c.last().startsWith("சரி!"));
    }

    static final class ScriptedConversation implements Conversation {
        private static final Pattern YES = TextMatcher.keywords("yes", "yeah", "yep", "ok", "okay", "sure", "go ahead", "ஆம்", "சரி");
        private static final Pattern NO = TextMatcher.keywords("no", "nope", "cancel", "don't", "dont", "வேண்டாம்", "இல்லை");

        final List<String> said = new ArrayList<>();
        boolean tamil;
        private Reply pending;
        private String original;

        boolean user(String text) {
            original = text;
            Reply p = pending;
            pending = null;
            return p != null && p.handle(text);
        }

        String last() {
            return said.isEmpty() ? "" : said.get(said.size() - 1);
        }

        boolean waiting() {
            return pending != null;
        }

        @Override public Context context() { return null; }
        @Override public boolean tamil() { return tamil; }
        @Override public String t(String ta, String english) { return tamil ? ta : english; }
        @Override public void reply(String text) { said.add(text); }

        @Override
        public void say(String text, boolean keepConversation, Runnable after) {
            said.add(text);
            if (after != null) after.run();
        }

        @Override
        public void progress(String text, Runnable afterSpoken) {
            said.add(text);
            if (afterSpoken != null) afterSpoken.run();
        }

        @Override
        public void ask(String question, Reply handler) {
            said.add(question);
            pending = handler;
        }

        @Override public void launchAndEnd(boolean launched, String message) { said.add(message); }
        @Override public String original() { return original; }
        @Override public boolean isYes(String reply) { return !TextMatcher.contains(reply, NO) && TextMatcher.contains(reply, YES); }
        @Override public boolean isNo(String reply) { return TextMatcher.contains(reply, NO); }
    }
}
