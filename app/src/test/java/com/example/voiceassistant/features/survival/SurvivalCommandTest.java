package com.example.voiceassistant.features.survival;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class SurvivalCommandTest {
    private static void is(SurvivalCommand.Kind k, String... phrases) {
        for (String p : phrases) assertEquals(p, k, SurvivalCommand.parse(p));
    }

    @Test
    public void listening() {
        is(SurvivalCommand.Kind.LISTENING, "are you listening", "Are you listening?", "jarvis are you listening", "hey jarvis are you listening",
                "is jarvis listening", "are you still listening", "are you awake", "is the wake word working", "is hey jarvis working",
                "are you listening right now", "kekkutha", "nee kekkiriya");
    }

    @Test
    public void health() {
        is(SurvivalCommand.Kind.HEALTH, "jarvis health check", "run a health check", "give me a health check", "do a jarvis health check",
                "health check", "check yourself", "jarvis diagnostics", "service health");
    }

    @Test
    public void why() {
        is(SurvivalCommand.Kind.WHY_MAYBE, "why did you stop", "why are you not answering", "why did jarvis stop");
        is(SurvivalCommand.Kind.WHY, "why did you stop listening", "why were you not listening",
                "why were you off", "why did you stop working today", "when did you stop", "what killed you", "what happened to you",
                "yen nirutha");
    }

    @Test
    public void everythingElseStaysElsewhere() {
        for (String p : new String[]{"phone health check", "how's my phone", "check my phone", "are you sure", "are you there", "are you free tomorrow",
                "why did the market stop", "why did you call him", "why did you open youtube", "listening to music", "play music",
                "is it listening season", "health check of my phone", "how are you", "what's my heart rate", "why did you stop the music",
                "when did the train stop", "what happened to the market", "stop", "stop listening"}) {
            assertNull(p, SurvivalCommand.parse(p));
        }
    }
}
