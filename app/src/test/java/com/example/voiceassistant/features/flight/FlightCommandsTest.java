package com.example.voiceassistant.features.flight;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.answers.QueryRewriter;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.FeatureRegistry;
import com.example.voiceassistant.utils.TextMatcher;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/** The recorder's phrases, as the router hands them over (normalised and cleaned), and the phrases they must leave alone. */
public class FlightCommandsTest {
    /** What the router passes to features: TextMatcher.normalize then QueryRewriter.clean (the wake word is cut off). */
    static String routed(String spoken) {
        return QueryRewriter.clean(TextMatcher.normalize(spoken));
    }

    private static FlightCommands.Kind kind(String spoken) {
        FlightCommands.Command c = FlightCommands.parse(routed(spoken));
        return c == null ? null : c.kind;
    }

    @Test
    public void whatWentWrong() {
        for (String s : new String[]{"What went wrong today?", "Jarvis, what went wrong today", "what went wrong", "any errors today",
                "what mistakes did you make today", "were there any problems today", "இன்று என்ன தவறு நடந்தது?", "inniki enna thappu aachu"}) {
            assertEquals(s, FlightCommands.Kind.WHAT_WENT_WRONG, kind(s));
        }
    }

    @Test
    public void flags() {
        for (String s : new String[]{"That was wrong", "that's wrong", "that is wrong", "no, that's wrong", "wrong answer", "you got that wrong",
                "that is not correct", "அது தவறு", "adhu thappu"}) {
            assertEquals(s, FlightCommands.Kind.FLAG_WRONG, kind(s));
        }
        for (String s : new String[]{"That was annoying", "that's so annoying", "that was irritating", "you are annoying", "அது எரிச்சல்"}) {
            assertEquals(s, FlightCommands.Kind.FLAG_ANNOYING, kind(s));
        }
    }

    @Test
    public void eveningLog() {
        FlightCommands.Command c = FlightCommands.parse(routed("Jarvis, log: it didn't hear me at market open"));
        assertNotNull(c);
        assertEquals(FlightCommands.Kind.NOTE, c.kind);
        assertTrue(c.text, c.text.contains("didn't hear me at market open"));
        for (String s : new String[]{"log a problem: the alarm didn't ring", "log feedback: replies are too long",
                "log for jarvis: it called the wrong Ravi", "log you misheard my mother's name"}) {
            assertEquals(s, FlightCommands.Kind.NOTE, kind(s));
        }
    }

    @Test
    public void weeklyWipeAndDebug() {
        for (String s : new String[]{"weekly usage report", "give me the usage report", "how did you do this week",
                "which features did I use this week", "weekly jarvis summary"}) {
            assertEquals(s, FlightCommands.Kind.WEEKLY, kind(s));
        }
        for (String s : new String[]{"wipe all logs", "delete all your logs", "clear the flight recorder", "erase usage data"}) {
            assertEquals(s, FlightCommands.Kind.WIPE, kind(s));
        }
        assertEquals(FlightCommands.Kind.DEBUG_ON, kind("turn on debug text"));
        assertEquals(FlightCommands.Kind.DEBUG_ON, kind("keep my words for 24 hours"));
        assertEquals(FlightCommands.Kind.DEBUG_OFF, kind("turn off debug text"));
        assertEquals(FlightCommands.Kind.DEBUG_OFF, kind("stop keeping my words"));
    }

    /** Other features' phrases and ordinary questions stay with their owners. */
    @Test
    public void leavesOtherPhrasesAlone() {
        for (String s : new String[]{"what went wrong with the titanic", "log work: fixed the login bug", "log trade: bought 50 tata power at 410",
                "log 500 for lunch", "log my day", "log my water", "clear my notes", "delete all notes", "clear all alarms",
                "that's a wrong number", "my boss is annoying", "work is annoying", "is that wrong", "what is wrong with my phone",
                "what's my weekly spending", "how was my week", "delete my call log", "clear call logs", "log in to facebook",
                "log out", "show me the logs of my calls", "it's wrong to lie", "i am annoyed", "that was spam"}) {
            assertNull(s, kind(s));
        }
    }

    /**
     * The registry line goes right after SurvivalFeature (see NEEDS-recorder.md): nothing before it may take these phrases,
     * and the recorder must not take a phrase any feature before it already owns. Lists which other features also match
     * (informational: those come after the recorder and lose the phrase to it).
     */
    @Test
    public void onlyTheEmergencyFeaturesComeBefore() {
        List<String> before = java.util.Arrays.asList("safety_sos", "torch_sos", "survival");
        String[] mine = {"what went wrong today", "that was wrong", "that's wrong", "that was annoying", "log: it didn't hear me at market open",
                "weekly usage report", "wipe all logs", "turn on debug text", "turn off debug text"};
        for (String s : mine) {
            String c = routed(s);
            List<String> others = new ArrayList<>();
            for (Feature f : FeatureRegistry.all()) {
                try {
                    if (f.matches(c)) others.add(f.id());
                } catch (RuntimeException ignored) {
                    // a feature that needs Android to match
                }
            }
            for (String b : before) assertFalse(s + " also matches " + b, others.contains(b));
            if (!others.isEmpty()) System.out.println("FlightCommandsTest: \"" + s + "\" also matches " + others);
        }
        assertTrue(new FlightFeature().matches(routed("what went wrong today")));
        assertTrue(new FlightFeature().overridesBuiltIns());
    }
}
