package com.example.voiceassistant.features.morning;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;
import java.util.regex.Pattern;

/** The whole morning conversation with a scripted user: nothing is sent, called or run for real. */
public class MorningFlowTest {
    private static final TimeZone IST = TimeZone.getTimeZone("Asia/Kolkata");
    private final List<String> ran = new ArrayList<>();

    private MorningFlow.Plan plan(List<MorningText.Event> events) {
        MorningFlow.Plan p = new MorningFlow.Plan();
        p.name = "Arun";
        p.tz = IST;
        p.agenda = ready -> ready.accept(events);
        p.runner = ran::add;
        return p;
    }

    private static List<MorningText.Event> standup() {
        Calendar c = Calendar.getInstance(IST);
        c.clear();
        c.set(2026, Calendar.OCTOBER, 31, 10, 0, 0);
        return Arrays.asList(new MorningText.Event("Team standup", c.getTimeInMillis(), false));
    }

    @Test
    public void sleptWellThenDayThenWeather() {
        ScriptedConversation c = new ScriptedConversation();
        MorningFlow.start(c, plan(standup()));
        assertEquals("Good morning, Arun! Did you sleep well?", c.last());
        assertTrue(c.user("yes slept like a log"));
        assertEquals("Wonderful! A good night's sleep makes the whole day better. Here's your day: at 10 AM, Team standup. "
                + "Shall I tell you the weather?", c.last());
        assertTrue(c.user("yes please"));
        assertEquals(Arrays.asList(MorningFlow.WEATHER_COMMAND), ran);
        assertFalse(c.waiting());
    }

    @Test
    public void badNightGetsSympathyAndAnEarlyNight() {
        ScriptedConversation c = new ScriptedConversation();
        MorningFlow.start(c, plan(new ArrayList<>()));
        assertTrue(c.user("not really, kept waking up"));
        assertTrue(c.last(), c.last().startsWith("Oh, I'm sorry to hear that, Arun."));
        assertTrue(c.last(), c.last().contains("early night tonight"));
        assertTrue(c.last(), c.last().contains("Your calendar is free today"));
    }

    @Test
    public void unrelatedAnswerRunsAsACommand() {
        ScriptedConversation c = new ScriptedConversation();
        MorningFlow.start(c, plan(standup()));
        assertFalse(c.user("call ravi"));
        assertTrue(ran.isEmpty());
    }

    @Test
    public void noWeatherThenKuralOffer() {
        ScriptedConversation c = new ScriptedConversation();
        MorningFlow.start(c, plan(standup()));
        c.user("so so");
        assertTrue(c.last(), c.last().startsWith("Okay. Hopefully the day perks you up."));
        assertTrue(c.user("no thanks"));
        assertEquals("Okay. Shall I read today's Thirukkural?", c.last());
        assertTrue(c.user("sure"));
        assertEquals(Arrays.asList(MorningFlow.KURAL_COMMAND), ran);
    }

    @Test
    public void declineEverythingEndsKindly() {
        ScriptedConversation c = new ScriptedConversation();
        MorningFlow.start(c, plan(standup()));
        c.user("yes");
        c.user("not now");
        assertTrue(c.user("no"));
        assertEquals("Alright. Have a lovely day, Arun!", c.last());
        assertTrue(c.ended);
        assertTrue(ran.isEmpty());
    }

    @Test
    public void alreadyGreetedSkipsSleepAndKural() {
        ScriptedConversation c = new ScriptedConversation();
        MorningFlow.Plan p = plan(standup());
        p.askSleep = false;
        p.offerKural = false;
        MorningFlow.start(c, p);
        assertEquals("Good morning, Arun! Here's your day: at 10 AM, Team standup. Shall I tell you the weather?", c.last());
        assertTrue(c.user("no"));
        assertEquals("Okay. Have a lovely day, Arun!", c.last());
        assertTrue(c.ended);
    }

    @Test
    public void weatherWordCountsAsYes() {
        ScriptedConversation c = new ScriptedConversation();
        MorningFlow.Plan p = plan(standup());
        p.askSleep = false;
        MorningFlow.start(c, p);
        assertTrue(c.user("tell me the forecast"));
        assertEquals(Arrays.asList(MorningFlow.WEATHER_COMMAND), ran);
    }

    @Test
    public void noCalendarPermissionSaysWhichButton() {
        ScriptedConversation c = new ScriptedConversation();
        MorningFlow.Plan p = plan(null);
        p.askSleep = false;
        MorningFlow.start(c, p);
        assertTrue(c.last(), c.last().contains("Tap 'Allow feature permissions' in Jarvis Settings"));
    }

    @Test
    public void withoutARunnerJustTheDay() {
        ScriptedConversation c = new ScriptedConversation();
        MorningFlow.Plan p = plan(standup());
        p.runner = null;
        p.name = "";
        MorningFlow.start(c, p);
        assertEquals("Good morning! Did you sleep well?", c.last());
        c.user("fine");
        assertEquals("Wonderful! A good night's sleep makes the whole day better. Here's your day: at 10 AM, Team standup. "
                + "Have a lovely day!", c.last());
        assertTrue(c.ended);
    }

    /** A scripted user for pure-JVM conversation tests (no Context): records what Jarvis says. */
    static final class ScriptedConversation implements Conversation {
        private static final Pattern YES = TextMatcher.keywords("yes", "yeah", "yep", "ok", "okay", "sure", "go ahead", "ஆம்", "சரி");
        private static final Pattern NO = TextMatcher.keywords("no", "nope", "cancel", "don't", "dont", "வேண்டாம்", "இல்லை");

        final List<String> said = new ArrayList<>();
        boolean ended;
        private Reply pending;
        private String original;

        /** The user says {@code text}; false when nothing was waiting or the flow passed it on. */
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
        @Override public boolean tamil() { return false; }
        @Override public String t(String tamil, String english) { return english; }
        @Override public void reply(String text) { said.add(text); }

        @Override
        public void say(String text, boolean keepConversation, Runnable after) {
            said.add(text);
            ended = !keepConversation;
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
