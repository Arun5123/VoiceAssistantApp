package com.example.voiceassistant.features.understand;

import static org.junit.Assert.assertEquals;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.FeatureRegistry;

import org.junit.Test;

/** BUG-29: "forget what I taught you" belongs to the learning store, not the memory book. */
public class ForgetTaughtTest {
    /** As the router does it: the early pass (overridesBuiltIns) first, then the normal pass. */
    private static String owner(String s) {
        for (Feature f : FeatureRegistry.all()) if (f.overridesBuiltIns() && f.matches(s)) return f.id();
        for (Feature f : FeatureRegistry.all()) if (!f.overridesBuiltIns() && f.matches(s)) return f.id();
        return "none";
    }

    @Test
    public void learnedPhraseForgetsGoToUnderstand() {
        for (String s : new String[]{"forget what i taught you", "forget my learned phrases", "forget everything i taught you",
                "clear what you learned", "forget the phrases i taught you", "reset my learned phrases", "forget all i taught you",
                // round-6 review: "have taught" / "i've taught" were left to the memory book ("nothing saved about what you have taught you").
                "forget what i have taught you", "forget everything i have taught you", "forget what i've taught you",
                "forget what ive taught you", "forget what you have learned", "forget what you've learned", "clear what i had taught you"}) {
            assertEquals(s, "understand", owner(s));
        }
    }

    @Test
    public void memoryKeepsItsForgets() {
        for (String s : new String[]{"forget that my locker number is 42", "forget my locker number", "forget that my wifi password is abc"}) {
            assertEquals(s, "memory", owner(s));
        }
    }

    private static String idOfMemory() { return "memory"; }
}
