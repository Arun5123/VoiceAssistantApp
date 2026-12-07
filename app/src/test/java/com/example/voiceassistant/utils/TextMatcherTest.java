package com.example.voiceassistant.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.regex.Pattern;

public class TextMatcherTest {
    private static final Pattern GREETING = TextMatcher.keywords("hi", "hello", "வணக்கம்");
    private static final Pattern CALL = TextMatcher.keywords("call", "அழை", "கால்");

    @Test
    public void englishKeywordsMatchWholeWordsOnly() {
        assertTrue(TextMatcher.contains("hi there", GREETING));
        assertFalse(TextMatcher.contains("call shiva", GREETING));
        assertFalse(TextMatcher.contains("what is this", GREETING));
        assertFalse(TextMatcher.contains("open phonepe", TextMatcher.keywords("phone")));
    }

    @Test
    public void tamilKeywordsMatchWithSuffixes() {
        assertTrue(TextMatcher.contains("ரவியை அழைக்கவும்", CALL));
        assertTrue(TextMatcher.contains("வணக்கம் சார்", GREETING));
    }

    @Test
    public void afterAndBeforeKeyword() {
        assertEquals("ravi kumar", TextMatcher.after("please call ravi kumar", CALL));
        assertEquals("ரவிக்கு", TextMatcher.before("ரவிக்கு கால் பண்ணு", CALL));
    }

    @Test
    public void normalizeKeepsTimesAndUrls() {
        assertEquals("set alarm at 6:30 p.m", TextMatcher.normalize("Set alarm at 6:30 p.m."));
        assertEquals("open amazon.in", TextMatcher.normalize("Open amazon.in!"));
    }

    @Test
    public void stripWordsRemovesWholeWordsOnly() {
        assertEquals("ravi", TextMatcher.stripWords("to ravi please", "to", "please"));
        assertEquals("tony", TextMatcher.stripWords("tony", "to"));
    }

    @Test
    public void detectsTamilScript() {
        assertTrue(TextMatcher.isMostlyTamil("இன்று என்ன தேதி"));
        assertFalse(TextMatcher.isMostlyTamil("what is the date"));
    }
}
