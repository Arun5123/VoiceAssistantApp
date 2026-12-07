package com.example.voiceassistant.features.health;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import com.example.voiceassistant.answers.QueryRewriter;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.FeatureRegistry;
import com.example.voiceassistant.utils.TextMatcher;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/** Routing against the registered features: coach phrases reach health, other phrases stay where they were. */
public class CoachRoutingTest {
    private static String prepare(String spoken) {
        String normalized = TextMatcher.normalize(spoken.replaceAll("(?<=\\d),(?=\\d)", "")).replace(" dot ", ".");
        return QueryRewriter.clean(normalized);
    }

    private static String owner(String spoken) {
        String c = prepare(spoken);
        List<Feature> early = new ArrayList<>();
        List<Feature> normal = new ArrayList<>();
        for (Feature f : FeatureRegistry.all()) (f.overridesBuiltIns() ? early : normal).add(f);
        early.addAll(normal);
        for (Feature f : early) if (f.matches(c)) return f.getClass().getSimpleName();
        return "<none>";
    }

    @Test
    public void coachPhrasesReachHealth() {
        String[] mine = {
                "How did I sleep?",
                "How late was I on my phone this week?",
                "My bedtime is 11",
                "Remind me to wind down at 11",
                "Stop the wind down reminder",
                "How much screen time today?",
                "How much screen time this week?",
                "Set my step goal to 8000",
                "Set my step goal to 8,000",
                "What's my step goal?",
                "How many steps this week?",
                "How many steps today?",
                "Stop step reminders",
        };
        for (String s : mine) {
            String o = owner(s);
            assertEquals(s, true, o.equals("HealthReminderFeature") || o.equals("HealthFeature"));
        }
    }

    @Test
    public void othersKeepTheirPhrases() {
        String[] notMine = {
                "remind me to call Amma at 11",
                "set an alarm for 6",
                "what time is it",
                "turn on do not disturb",
                "I have 30 tablets of Metformin",
        };
        for (String s : notMine) {
            String o = owner(s);
            assertFalse(s + " -> " + o, o.equals("HealthReminderFeature") || o.equals("HealthFeature"));
        }
    }
}
