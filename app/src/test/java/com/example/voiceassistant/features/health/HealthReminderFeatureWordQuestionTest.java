package com.example.voiceassistant.features.health;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Word questions ("what is the meaning of ...") belong to the dictionary, not to this early feature. */
public class HealthReminderFeatureWordQuestionTest {
    private final HealthReminderFeature f = new HealthReminderFeature();

    @Test
    public void stillMatchesItsOwnCommands() {
        assertTrue(f.matches("remind me to drink water every hour"));
    }

    @Test
    public void leavesWordQuestionsToTheDictionary() {
        assertFalse(f.matches("what is the meaning of water reminder"));
        assertFalse(f.matches("translate water reminder to tamil"));
    }
}
