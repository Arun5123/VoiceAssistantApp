package com.example.voiceassistant.utils;

import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;

public class PhraseRotatorTest {
    @Test
    public void neverRepeatsAndUsesEveryPhrasing() {
        String[] en = {"a", "b", "c", "d"};
        String[] ta = {"x", "y", "z"};
        PhraseRotator r = new PhraseRotator(en, ta, new Random(7));
        Set<String> seen = new HashSet<>();
        String prevEn = null;
        String prevTa = null;
        for (int i = 0; i < 200; i++) {
            String e = r.next(false);
            String t = r.next(true);
            assertNotEquals(prevEn, e);
            assertNotEquals(prevTa, t);
            assertTrue(Arrays.asList(en).contains(e));
            assertTrue(Arrays.asList(ta).contains(t));
            seen.add(e);
            seen.add(t);
            prevEn = e;
            prevTa = t;
        }
        assertTrue(seen.size() == 7);
    }

    @Test
    public void singlePhraseIsAllowed() {
        PhraseRotator r = new PhraseRotator(new String[]{"only"}, new String[]{"ஒன்று"}, new Random(1));
        r.next(false);
        assertTrue(r.next(false).equals("only"));
    }
}
