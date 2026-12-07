package com.example.voiceassistant.features.wishes;

import static org.junit.Assert.assertEquals;

import com.example.voiceassistant.answers.QueryRewriter;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.FeatureRegistry;
import com.example.voiceassistant.utils.TextMatcher;

import org.junit.Test;

/** The wishes and voice-note phrases reach their feature first, in registry order, and others don't. */
public class WishRoutingTest {

    /** Same steps as SpeechProcessor (and RoutingTest) before routing. */
    private static String prepare(String spoken) {
        return QueryRewriter.clean(TextMatcher.normalize(spoken).replace(" dot ", "."));
    }

    private static String first(String spoken) {
        String command = prepare(spoken);
        for (boolean early : new boolean[]{true, false}) {
            for (Feature f : FeatureRegistry.all()) {
                if (f.overridesBuiltIns() == early && f.matches(command)) return f.getClass().getSimpleName();
            }
        }
        return null;
    }

    private static void route(String owner, String... phrases) {
        for (String p : phrases) assertEquals(p + " -> " + prepare(p), owner, first(p));
    }

    @Test
    public void wishes() {
        route("WishesFeature", "Whose birthday is today?", "Any birthdays this week?", "Any anniversaries this month?",
                "Send Ravi a birthday wish", "Send a birthday wish", "Write an anniversary message for Amma in Tamil",
                "Draft a birthday wish for my wife on WhatsApp", "Turn off birthday alerts", "Are birthday alerts on?");
        route("BirthdayFeature", "When is Ravi's birthday?");
    }

    @Test
    public void voiceNotes() {
        route("VoiceNoteFeature", "Send a birthday wish voice note to Arun on WhatsApp",
                "Send Amma a good-night voice message on Telegram",
                "Send Ravi a voice note in your voice saying I'll be late");
    }

    @Test
    public void othersUntouched() {
        for (String p : new String[]{"send a voice message to Ravi", "play my voice notes", "what is the meaning of anniversary"}) {
            String owner = first(p);
            if ("WishesFeature".equals(owner) || "VoiceNoteFeature".equals(owner)) {
                throw new AssertionError(p + " was taken by " + owner);
            }
        }
    }
}
