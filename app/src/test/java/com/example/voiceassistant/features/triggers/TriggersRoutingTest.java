package com.example.voiceassistant.features.triggers;

import static org.junit.Assert.assertEquals;

import com.example.voiceassistant.answers.QueryRewriter;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.FeatureRegistry;
import com.example.voiceassistant.utils.TextMatcher;

import org.junit.Test;

/** The batch-9 trigger and IR phrases reach their features, and the neighbours' phrases stay theirs. */
public class TriggersRoutingTest {

    private static String prepare(String spoken) {
        return QueryRewriter.clean(TextMatcher.normalize(spoken).replace(" dot ", "."));
    }

    private static String first(String spoken) {
        String c = prepare(spoken);
        for (boolean early : new boolean[]{true, false}) {
            for (Feature f : FeatureRegistry.all()) {
                if (f.overridesBuiltIns() == early && f.matches(c)) return f.getClass().getSimpleName();
            }
        }
        return "<none>";
    }

    private static void expect(String owner, String... phrases) {
        for (String p : phrases) assertEquals(p, owner, first(p));
    }

    @Test
    public void triggerPhrases() {
        expect("TriggersFeature",
                "remind me to buy milk when I connect to the car Bluetooth",
                "remind me to call Amma when my earbuds connect",
                "remind me to lock the car when I disconnect from the car",
                "remind me to take my umbrella when I leave here",
                "what reminders do I have for places",
                "what are my Bluetooth reminders",
                "which Bluetooth devices do I have",
                "list my paired devices",
                "this is my car Bluetooth",
                "when I connect to my car Bluetooth, start driving mode",
                "turn off auto driving mode",
                "what is my car Bluetooth");
    }

    @Test
    public void irPhrases() {
        expect("IrRemoteFeature", "turn off the TV", "TV volume up", "turn the TV down by 3", "mute the TV",
                "turn off the AC", "turn on the AC at 24 degrees", "does my phone have an IR blaster", "my TV is a Samsung");
    }

    @Test
    public void neighboursKeepTheirPhrases() {
        expect("GeoFeature", "remind me to buy milk when I leave the office", "remind me to buy milk when I reach home",
                "remind me to call Amma when I get to Amma's house", "what are my place reminders");
        expect("DrivingModeFeature", "I'm driving", "turn on driving mode", "driving mode off");
        String volume = first("volume up");
        assertEquals("volume up", false, volume.equals("IrRemoteFeature"));
        String bt = first("turn on bluetooth");
        assertEquals("turn on bluetooth", false, bt.equals("TriggersFeature"));
    }
}
