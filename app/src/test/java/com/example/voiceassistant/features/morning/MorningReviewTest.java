package com.example.voiceassistant.features.morning;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.assist.SmallTalk;
import com.example.voiceassistant.features.language.LanguageCommands;
import com.example.voiceassistant.features.tamil.TamilWisdomFeature;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

/** Reviewer's checks: replies that aren't answers, stop words, multi-day events, routing guards. */
public class MorningReviewTest {
    private static final TimeZone IST = TimeZone.getTimeZone("Asia/Kolkata");
    private static final TimeZone UTC = TimeZone.getTimeZone("UTC");
    private final List<String> ran = new ArrayList<>();

    private static long at(int year, int month, int day, int hour, int minute, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz);
        c.clear();
        c.set(year, month - 1, day, hour, minute, 0);
        return c.getTimeInMillis();
    }

    private MorningFlow.Plan plan(boolean askSleep, boolean offerKural) {
        MorningFlow.Plan p = new MorningFlow.Plan();
        p.name = "Arun";
        p.tz = IST;
        p.agenda = ready -> ready.accept(new ArrayList<>());
        p.runner = ran::add;
        p.askSleep = askSleep;
        p.offerKural = offerKural;
        return p;
    }

    // ------------------------------------------------------------------ sleep answers

    @Test
    public void justWokeUpIsNotABadNight() {
        assertEquals(MorningText.Sleep.WELL, MorningText.sleep("yes i just woke up"));
        assertEquals(MorningText.Sleep.WELL, MorningText.sleep("slept well woke up early"));
        assertEquals(MorningText.Sleep.BADLY, MorningText.sleep("i woke up many times"));
        assertEquals(MorningText.Sleep.BADLY, MorningText.sleep("slept but kept waking up"));
    }

    @Test
    public void positiveAnswersWithANoInThem() {
        assertEquals(MorningText.Sleep.WELL, MorningText.sleep("no complaints"));
        assertEquals(MorningText.Sleep.WELL, MorningText.sleep("never better"));
        assertEquals(MorningText.Sleep.WELL, MorningText.sleep("couldn't be better"));
        assertEquals(MorningText.Sleep.OKAY, MorningText.sleep("not so bad"));
        assertEquals(MorningText.Sleep.BADLY, MorningText.sleep("no i slept only 3 hours"));
    }

    @Test
    public void stopDuringTheSleepQuestionEndsQuietly() {
        MorningFlowTest.ScriptedConversation c = new MorningFlowTest.ScriptedConversation();
        MorningFlow.start(c, plan(true, true));
        assertTrue(c.user("stop"));
        assertEquals("Okay. Have a lovely day, Arun!", c.last());
        assertTrue(c.ended);
        assertFalse(c.last().contains("sorry"));
    }

    // ------------------------------------------------------------------ the offers

    @Test
    public void anotherRequestIsNotAYesToTheWeather() {
        String[] others = {"tell me a joke", "read my notifications", "call ravi", "what's the time",
                "play some music", "yes but first call amma", "will it rain in chennai", "what's the weather in delhi"};
        for (String other : others) {
            ran.clear();
            MorningFlowTest.ScriptedConversation c = new MorningFlowTest.ScriptedConversation();
            MorningFlow.start(c, plan(false, true));
            assertFalse(other, c.user(other));
            assertTrue(other, ran.isEmpty());
        }
    }

    @Test
    public void plainYesesStillRunTheWeather() {
        String[] yeses = {"yes", "yes please", "sure go ahead", "tell me", "okay tell me the weather",
                "tell me the forecast", "go on"};
        for (String yes : yeses) {
            ran.clear();
            MorningFlowTest.ScriptedConversation c = new MorningFlowTest.ScriptedConversation();
            MorningFlow.start(c, plan(false, true));
            assertTrue(yes, c.user(yes));
            assertEquals(yes, Arrays.asList(MorningFlow.WEATHER_COMMAND), ran);
        }
        // SpeechProcessor's own yes words ("do it", "do that") are never taken for a new request.
        for (String yes : new String[]{"do it", "do that", "read it out", "yes please go ahead"}) {
            assertFalse(yes, MorningFlow.isOtherRequest(yes));
        }
    }

    @Test
    public void readMyMessagesIsNotAYesToTheKural() {
        MorningFlowTest.ScriptedConversation c = new MorningFlowTest.ScriptedConversation();
        MorningFlow.start(c, plan(false, true));
        assertTrue(c.user("no thanks"));
        assertEquals("Okay. Shall I read today's Thirukkural?", c.last());
        assertFalse(c.user("read my messages"));
        assertTrue(ran.isEmpty());

        c = new MorningFlowTest.ScriptedConversation();
        MorningFlow.start(c, plan(false, true));
        c.user("no");
        assertTrue(c.user("read it"));
        assertEquals(Arrays.asList(MorningFlow.KURAL_COMMAND), ran);
    }

    @Test
    public void thatsAllEndsWithoutTheKuralOffer() {
        MorningFlowTest.ScriptedConversation c = new MorningFlowTest.ScriptedConversation();
        MorningFlow.start(c, plan(false, true));
        assertTrue(c.user("that's all"));
        assertEquals("Okay. Have a lovely day, Arun!", c.last());
        assertTrue(c.ended);
        assertTrue(ran.isEmpty());
    }

    @Test
    public void stopWordsAreWholeReplies() {
        assertTrue(MorningFlow.enough("stop"));
        assertTrue(MorningFlow.enough("okay stop it"));
        assertTrue(MorningFlow.enough("that's all thanks"));
        assertTrue(MorningFlow.enough("போதும்"));
        assertFalse(MorningFlow.enough("couldn't stop coughing"));
        assertFalse(MorningFlow.enough("no thanks"));
        assertFalse(MorningFlow.enough("not now"));
    }

    @Test
    public void flowsAlwaysEnd() {
        // Every path either waits for one answer or has closed the conversation.
        String[][] scripts = {{"yes", "no", "no"}, {"badly", "not now", "later"}, {"so so", "no", "yes"}, {"fine", "yes"}};
        for (String[] script : scripts) {
            MorningFlowTest.ScriptedConversation c = new MorningFlowTest.ScriptedConversation();
            MorningFlow.start(c, plan(true, true));
            for (String line : script) assertTrue(Arrays.toString(script) + " / " + line, c.user(line));
            assertFalse(Arrays.toString(script), c.waiting());
        }
    }

    // ------------------------------------------------------------------ the day

    @Test
    public void multiDayAllDayEventCoveringTodayIsKept() {
        long now = at(2026, 11, 3, 6, 0, IST);
        List<MorningText.Event> events = Arrays.asList(
                new MorningText.Event("Trip to Ooty", at(2026, 11, 2, 0, 0, UTC), at(2026, 11, 6, 0, 0, UTC), true),
                new MorningText.Event("Ended yesterday", at(2026, 11, 1, 0, 0, UTC), at(2026, 11, 3, 0, 0, UTC), true),
                new MorningText.Event("Starts tomorrow", at(2026, 11, 4, 0, 0, UTC), at(2026, 11, 5, 0, 0, UTC), true));
        List<MorningText.Event> today = MorningText.todays(events, now, IST);
        assertEquals(1, today.size());
        assertEquals("Trip to Ooty", today.get(0).title);
    }

    @Test
    public void earlyMorningInIndiaDropsYesterdaysOneDayEvent() {
        // 5:10 AM IST is still the previous day in UTC.
        long now = at(2026, 11, 3, 5, 10, IST);
        List<MorningText.Event> events = Arrays.asList(
                new MorningText.Event("Yesterday", at(2026, 11, 2, 0, 0, UTC), at(2026, 11, 3, 0, 0, UTC), true),
                new MorningText.Event("Today", at(2026, 11, 3, 0, 0, UTC), at(2026, 11, 4, 0, 0, UTC), true));
        List<MorningText.Event> today = MorningText.todays(events, now, IST);
        assertEquals(1, today.size());
        assertEquals("Today", today.get(0).title);
    }

    @Test
    public void tamilDayText() {
        List<MorningText.Event> events = Arrays.asList(
                new MorningText.Event("Standup", at(2026, 11, 3, 10, 0, IST), false),
                new MorningText.Event("Dentist", at(2026, 11, 3, 16, 30, IST), false));
        assertEquals("இன்றைய நாள்: காலை 10 மணிக்கு Standup; பிறகு மாலை 4:30 மணிக்கு Dentist.",
                MorningText.day(events, IST, true));
        assertEquals("12:30 AM", MorningText.time(at(2026, 11, 3, 0, 30, IST), IST, false));
    }

    // ------------------------------------------------------------------ routing

    @Test
    public void goodMorningReachesTheFeature() {
        // Nothing that runs before the early features takes a bare "good morning".
        assertFalse(SmallTalk.isSmallTalk("good morning"));
        assertNull(LanguageCommands.parse("good morning"));
        assertTrue(MorningFeature.matches("காலை வணக்கம்", 8));
        assertTrue(MorningFeature.matches("morning", 6));
        assertFalse(MorningFeature.matches("good morning to ravi", 8));
    }

    @Test
    public void theCommandsTheFlowRunsAreRealCommands() {
        assertTrue(new TamilWisdomFeature().matches(MorningFlow.KURAL_COMMAND));
        assertFalse(MorningFeature.matches(MorningFlow.KURAL_COMMAND, 8));
        assertFalse(MorningFeature.matches(MorningFlow.WEATHER_COMMAND, 8));
    }

    @Test
    public void moreToggles() {
        assertEquals(Boolean.FALSE, MorningFeature.toggle("turn the morning check in off"));
        assertEquals(Boolean.TRUE, MorningFeature.toggle("morning greetings on"));
        assertEquals(Boolean.FALSE, MorningFeature.toggle("disable the good morning greeting"));
        assertNull(MorningFeature.toggle("stop sending good morning wishes to ravi"));
        assertFalse(MorningFeature.matches("stop sending good morning wishes to ravi", 8));
        assertNull(MorningFeature.toggle("turn off the morning alarm"));
        assertNull(MorningFeature.toggle("stop the morning brief"));
    }
}
