package com.example.voiceassistant.features.search;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class PersonalSearchTest {
    @Test
    public void findsTheRightNotes() {
        Map<String, List<String>> texts = new LinkedHashMap<>();
        texts.put("note", Arrays.asList("buy milk and eggs", "car loan EMI is 12,400 due on the 5th", "my car is parked on level 2"));
        texts.put("diary", Arrays.asList("On Monday you wrote: talked to the bank about my car loan, rate is 9 percent"));
        List<PersonalSearch.Hit> hits = PersonalSearch.search("the car loan", texts, 3);
        assertEquals(2, hits.size()); // the parking note mentions "car" but not the loan
        assertTrue(hits.get(0).text.contains("car loan"));
        assertFalse(hits.stream().anyMatch(h -> h.text.contains("milk")));
    }

    @Test
    public void wordEndingsDontMatter() {
        Map<String, List<String>> texts = new LinkedHashMap<>();
        texts.put("memory", Arrays.asList("my car is parked on level 2 slot 14"));
        assertEquals(1, PersonalSearch.search("parking", texts, 3).size());
    }

    @Test
    public void matchesTheQuestions() {
        PersonalSearchFeature f = new PersonalSearchFeature();
        assertTrue(f.matches("what did i say about the car loan"));
        assertTrue(f.matches("search my notes for passport"));
        assertTrue(f.matches("did i write anything about ravi's wedding"));
        assertFalse(f.matches("search for pizza near me"));
        assertFalse(f.matches("read my notes"));
    }
}
