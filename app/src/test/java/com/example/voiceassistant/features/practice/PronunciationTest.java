package com.example.voiceassistant.features.practice;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

public class PronunciationTest {
    @Test
    public void findsTheWordsHeardDifferently() {
        assertEquals(Collections.emptyList(), PronunciationFeature.missedWords("We visited the village.", "we visited the village"));
        assertEquals(Arrays.asList("visited", "village"),
                PronunciationFeature.missedWords("We visited the village last weekend.", "we wisited the willage last weekend"));
        assertEquals(Collections.singletonList("three"),
                PronunciationFeature.missedWords("Thank you for the three thick books.", "thank you for the tree thick books"));
    }

    @Test
    public void tipsForTheTrickySound() {
        assertTrue(PronunciationFeature.tip(Collections.singletonList("three")).contains("'th'"));
        assertTrue(PronunciationFeature.tip(Collections.singletonList("village")).contains("'v'"));
    }
}
