package com.example.voiceassistant.features.vault;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import com.example.voiceassistant.answers.QueryRewriter;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.FeatureRegistry;
import com.example.voiceassistant.utils.TextMatcher;

import org.junit.Test;

/** The vault's phrases reach it first, and it leaves other features' phrases alone. */
public class VaultRoutingTest {

    /** Same steps as SpeechProcessor before routing (see RoutingTest.prepare). */
    private static String prepare(String spoken) {
        String normalized = TextMatcher.normalize(spoken.replaceAll("(?<=\\d),(?=\\d)", "")).replace(" dot ", ".");
        return QueryRewriter.clean(normalized);
    }

    private static String first(String spoken) {
        String command = prepare(spoken);
        for (boolean early : new boolean[] {true, false}) {
            for (Feature f : FeatureRegistry.all()) {
                if (f.overridesBuiltIns() != early) continue;
                if (f.matches(command)) return f.getClass().getSimpleName();
            }
        }
        return null;
    }

    @Test
    public void vaultPhrases() {
        String[] mine = {
                "Save my Aadhaar", "Scan my PAN card", "Save my driving licence", "Save my passport",
                "Save my car insurance policy", "Save the warranty card for my fridge", "Scan my Aadhaar card and save it",
                "What's my PAN number?", "What is my Aadhaar number?", "Read the full number on my Aadhaar",
                "When does my car insurance expire?", "Is my laptop still under warranty?", "When does my passport expire?",
                "What documents have I saved?", "Delete my passport details", "What's my health insurance premium?",
                "My car insurance expires on 14 March 2027", "Remember my PAN number is ABCPK1234F",
        };
        for (String s : mine) assertEquals(s + " -> " + prepare(s), "VaultFeature", first(s));
    }

    @Test
    public void othersStayWithTheirOwners() {
        String[] notMine = {
                "scan this to pdf", "remember my car is parked on level 2 slot 14", "what's my blood group",
                "when is my insurance premium due", "how to apply for a passport", "what's the weather today",
                "remember my passport is in the cupboard", "add milk to my shopping list", "what time is it",
        };
        for (String s : notMine) assertNotEquals(s, "VaultFeature", first(s));
    }
}
