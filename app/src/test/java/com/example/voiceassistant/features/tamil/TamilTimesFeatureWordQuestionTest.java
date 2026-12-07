package com.example.voiceassistant.features.tamil;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Word questions ("what is the meaning of ...") belong to the dictionary, not to this early feature. */
public class TamilTimesFeatureWordQuestionTest {
    private final TamilTimesFeature f = new TamilTimesFeature();

    @Test
    public void stillMatchesItsOwnCommands() {
        assertTrue(f.matches("rahu kalam today"));
    }

    @Test
    public void leavesWordQuestionsToTheDictionary() {
        assertFalse(f.matches("what is the meaning of rahu kalam"));
        assertFalse(f.matches("how do you spell rahu kalam"));
        assertFalse(f.matches("translate rahu kalam to tamil"));
    }
}
