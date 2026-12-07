package com.example.voiceassistant.features.phonehealth;

import static org.junit.Assert.assertEquals;

import com.example.voiceassistant.answers.QueryRewriter;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.FeatureRegistry;
import com.example.voiceassistant.utils.TextMatcher;

import org.junit.Test;

/**
 * Phone health phrases reach PhoneHealthFeature first, in registry order, and device/phone phrases
 * stay where they were. Needs the updated registry: run with fkx.sh including FeatureRegistry.java.
 */
public class PhoneHealthRoutingTest {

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

    @Test
    public void healthPhrases() {
        for (String p : new String[]{"How's my phone?", "check my phone", "phone health check", "clean my phone", "free up space",
                "my phone is full", "what's draining my battery", "which apps use the most battery", "which apps don't I use",
                "unused apps", "clear all app caches", "clear cache", "clean my downloads", "duplicate WhatsApp photos",
                "empty the cleanup bin", "restore the files you cleaned", "speed up my phone"}) {
            assertEquals(p + " -> " + prepare(p), "PhoneHealthFeature", first(p));
        }
    }

    @Test
    public void othersUntouched() {
        for (String p : new String[]{"battery health", "battery temperature", "how much storage is left", "how much RAM",
                "clear the cache of chrome", "uninstall candy crush", "phone info", "battery", "what's my screen time today",
                "clear my shopping list"}) {
            String owner = first(p);
            if ("PhoneHealthFeature".equals(owner)) throw new AssertionError(p + " was taken by PhoneHealthFeature");
        }
    }
}
