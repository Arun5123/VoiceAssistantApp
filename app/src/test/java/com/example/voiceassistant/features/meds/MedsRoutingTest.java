package com.example.voiceassistant.features.meds;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import com.example.voiceassistant.answers.QueryRewriter;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.FeatureRegistry;
import com.example.voiceassistant.utils.TextMatcher;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * Routing against the app's registered features, with MedsFeature placed in the early pass right
 * after RecurringReminderFeature (its integration spec): the medicine phrases reach MedsFeature, and
 * the reminder, health and list phrases still reach their owners.
 */
public class MedsRoutingTest {

    /** Same steps as SpeechProcessor before routing (see RoutingTest.prepare). */
    private static String prepare(String spoken) {
        String normalized = TextMatcher.normalize(spoken.replaceAll("(?<=\\d),(?=\\d)", "")).replace(" dot ", ".");
        return QueryRewriter.clean(normalized);
    }

    private static List<Feature> order() {
        List<Feature> early = new ArrayList<>();
        List<Feature> normal = new ArrayList<>();
        for (Feature f : FeatureRegistry.all()) {
            if (f instanceof MedsFeature) continue;
            (f.overridesBuiltIns() ? early : normal).add(f);
            if (f.getClass().getSimpleName().equals("RecurringReminderFeature")) early.add(new MedsFeature());
        }
        early.addAll(normal);
        return early;
    }

    private static String owner(String spoken) {
        String c = prepare(spoken);
        for (Feature f : order()) if (f.matches(c)) return f.getClass().getSimpleName();
        return "<none>";
    }

    @Test
    public void medicinePhrasesReachMeds() {
        String[] mine = {
                "Add my BP tablet at 8 am every day",
                "I take vitamin D at 9 pm daily",
                "add my metformin tablet at 8 a.m. and 8 p.m.",
                "List my medicines",
                "what medicines do I take",
                "Remove the vitamin D medicine",
                "Did I take my medicines today?",
                "Did I take my BP tablet",
                "I took my BP tablet",
                "I've taken my medicines",
                "How regular have I been with my medicines this week?",
                "did I miss any medicines this week",
        };
        for (String s : mine) assertEquals(s, "MedsFeature", owner(s));
    }

    @Test
    public void refillPhrasesReachMeds() {
        String[] mine = {
                "I have 30 tablets of Metformin",
                "I have 30 Metformin tablets left",
                "I refilled Metformin, 60 tablets",
                "I bought 60 tablets of Metformin",
                "How many Metformin tablets are left?",
                "When do I need to refill my Metformin?",
                "My pharmacy is Apollo, 98765 43210",
                "Who is my pharmacy?",
                "Message the pharmacy",
                "Order my Metformin tablets",
        };
        for (String s : mine) assertEquals(s, "MedsFeature", owner(s));
    }

    @Test
    public void otherPhrasesKeepTheirOwners() {
        assertEquals("RecurringReminderFeature", owner("remind me to take my BP tablet every day at 8 am"));
        String cancel = owner("cancel the BP tablet reminder");
        assertFalse(cancel, cancel.equals("MedsFeature"));
        assertEquals("ListsFeature", owner("add milk and bread to my shopping list"));
        String[] notMine = {"how often should I take vitamin D", "remind me to drink water every hour",
                "what's the weather today", "add paracetamol to my shopping list", "I had a long day"};
        for (String s : notMine) assertFalse(s, owner(s).equals("MedsFeature"));
    }
}
