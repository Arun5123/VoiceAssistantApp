package com.example.voiceassistant.features.tamil;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.utils.TextMatcher;

import org.junit.Test;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

public class TamilProverbsTest {
    @Test
    public void atLeastFortyCompleteProverbs() {
        assertTrue(TamilProverbs.count() >= 40);
        Set<String> seen = new HashSet<>();
        for (TamilProverbs.Proverb p : TamilProverbs.ALL) {
            assertTrue(p.tamil, TextMatcher.isMostlyTamil(p.tamil));
            assertTrue(p.tamil, TextMatcher.isMostlyTamil(p.meaningTamil));
            assertFalse(p.literal.isEmpty());
            assertFalse(p.meaning.isEmpty());
            assertTrue("duplicate " + p.tamil, seen.add(p.tamil));
        }
    }

    @Test
    public void neverTheSameTwiceInARow() {
        Random r = new Random(7);
        TamilProverbs.Proverb last = TamilProverbs.random(r);
        for (int i = 0; i < 200; i++) {
            TamilProverbs.Proverb p = TamilProverbs.random(r);
            assertNotEquals(last, p);
            last = p;
        }
    }
}
