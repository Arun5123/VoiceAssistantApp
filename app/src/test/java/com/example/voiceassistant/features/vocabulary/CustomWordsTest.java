package com.example.voiceassistant.features.vocabulary;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The taught words: newest first, no duplicates, capped. */
public class CustomWordsTest {
    @Test
    public void newestFirstWithoutDuplicates() {
        CustomWords w = new CustomWords(null);
        assertEquals(CustomWords.Added.NEW, w.add("Thiruvalluvar"));
        assertEquals(CustomWords.Added.NEW, w.add("kaushik"));
        assertEquals(CustomWords.Added.ALREADY, w.add("Kaushik"));
        assertEquals(Arrays.asList("Kaushik", "Thiruvalluvar"), w.all());
        assertEquals(CustomWords.Added.ALREADY, w.add("thiruvalluvar"));
        assertEquals("thiruvalluvar", w.all().get(0));
    }

    @Test
    public void invalidIsRejected() {
        CustomWords w = new CustomWords(null);
        assertEquals(CustomWords.Added.INVALID, w.add("x"));
        assertEquals(CustomWords.Added.INVALID, w.add("ravi@example.com"));
        assertEquals(0, w.size());
    }

    @Test
    public void savedListIsCleanedAndDeduplicated() {
        CustomWords w = new CustomWords(Arrays.asList("Kaushik", "kaushik", "", "Ezhil"));
        assertEquals(Arrays.asList("Kaushik", "Ezhil"), w.all());
    }

    @Test
    public void oldestDropsWhenFull() {
        CustomWords w = new CustomWords(null);
        for (int i = 0; i < CustomWords.MAX + 5; i++) w.add("Word" + (char) ('a' + i % 26) + (char) ('a' + i / 26));
        assertEquals(CustomWords.MAX, w.size());
        assertNull(w.find("Wordaa"));
    }

    @Test
    public void replaceKeepsPosition() {
        List<String> saved = new ArrayList<>(Arrays.asList("Ezhil", "Kaushik", "Ravi"));
        CustomWords w = new CustomWords(saved);
        assertEquals(CustomWords.Added.NEW, w.replace("Kaushik", "Koushik"));
        assertEquals(Arrays.asList("Ezhil", "Koushik", "Ravi"), w.all());
        assertEquals(CustomWords.Added.ALREADY, w.replace("Koushik", "ravi"));
        assertEquals(Arrays.asList("Ezhil", "Ravi"), w.all());
        assertEquals(CustomWords.Added.NEW, w.replace("Missing", "Tamil"));
        assertEquals("Tamil", w.all().get(0));
    }

    @Test
    public void findAndRemoveIgnoreCaseAndSpelling() {
        CustomWords w = new CustomWords(Arrays.asList("Kaushik"));
        assertEquals("Kaushik", w.find("kaushik"));
        assertEquals("Kaushik", w.find("k a u s h i k"));
        assertNull(w.find("Ravi"));
        assertEquals("Kaushik", w.remove("KAUSHIK"));
        assertEquals(0, w.size());
        assertNull(w.remove("Kaushik"));
    }
}
