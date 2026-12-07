package com.example.voiceassistant.features.diary;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class DiaryMatchTest {
    private final DiaryFeature f = new DiaryFeature();

    @Test
    public void readsMyDiaryNotBooks() {
        assertTrue(f.matches("read my diary"));
        assertTrue(f.matches("read my diary from last week"));
        assertTrue(f.matches("dear diary today was good"));
        assertFalse(f.matches("read the diary of anne frank"));
        assertFalse(f.matches("read the journal by darwin"));
    }
}
