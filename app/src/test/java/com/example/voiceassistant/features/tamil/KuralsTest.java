package com.example.voiceassistant.features.tamil;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.BeforeClass;
import org.junit.Test;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.Random;

public class KuralsTest {
    private static Kurals kurals;

    @BeforeClass
    public static void load() throws Exception {
        // Gradle runs tests from the module folder; the feature kit from the project root.
        File f = new File("src/main/assets/" + Kurals.ASSET);
        if (!f.exists()) f = new File("app/src/main/assets/" + Kurals.ASSET);
        try (InputStream in = new FileInputStream(f)) {
            kurals = Kurals.parse(in);
        }
    }

    @Test
    public void allKuralsPresent() {
        for (int i = 1; i <= Kurals.COUNT; i++) {
            Kurals.Kural k = kurals.get(i);
            assertNotNull("kural " + i, k);
            assertTrue(!k.line1.isEmpty() && !k.line2.isEmpty() && !k.meaning.isEmpty());
        }
        assertNull(kurals.get(0));
        assertNull(kurals.get(1331));
    }

    @Test
    public void knownKurals() {
        assertTrue(kurals.get(1).line1.startsWith("அகர முதல"));
        assertTrue(kurals.get(391).line1.startsWith("கற்க கசடறக்"));
        assertTrue(kurals.get(100).meaning.contains("unripe fruit"));
        assertEquals("Learning", kurals.chapterOf(391).english);
        assertEquals("கல்வி", kurals.chapterOf(391).tamil);
        assertEquals("The Utterance of Pleasant Words", kurals.chapterOf(100).english);
        assertEquals(133, kurals.chapterOf(1330).number);
    }

    @Test
    public void topics() {
        Random r = new Random(1);
        for (int i = 0; i < 20; i++) {
            int n = kurals.forTopic("friendship", r);
            assertTrue(n >= 781 && n <= 810);
            int e = kurals.forTopic("education", r);
            assertTrue(e >= 391 && e <= 400 || e >= 411 && e <= 420);
            int p = kurals.forTopic("patience", r);
            assertTrue(p >= 151 && p <= 160);
        }
        int love = kurals.forTopic("love", r);
        assertTrue(love >= 71 && love <= 80 || love >= 1121 && love <= 1130);
        // Falls back to chapter names.
        int land = kurals.forTopic("land", r);
        assertTrue(land >= 731 && land <= 740);
        assertEquals(-1, kurals.forTopic("cricket", r));
    }

    @Test
    public void kuralOfTheDayIsStableAndInRange() {
        LocalDate d = LocalDate.of(2026, 10, 30);
        assertEquals(Kurals.ofTheDay(d), Kurals.ofTheDay(d));
        int n = Kurals.ofTheDay(d), m = Kurals.ofTheDay(d.plusDays(1));
        assertTrue(n >= 1 && n <= 1330);
        assertEquals(n % 1330 + 1, m);
    }
}
