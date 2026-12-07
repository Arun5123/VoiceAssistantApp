package com.example.voiceassistant.features.briefing;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Word questions ("what is the meaning of ...") belong to the dictionary, not to this early feature. */
public class BirthdayFeatureWordQuestionTest {
    private final BirthdayFeature f = new BirthdayFeature();

    @Test
    public void stillMatchesItsOwnCommands() {
        assertTrue(f.matches("when is ravi's birthday"));
    }

    @Test
    public void leavesWordQuestionsToTheDictionary() {
        assertFalse(f.matches("what is the meaning of birthday"));
        assertFalse(f.matches("define birthday"));
    }
}
