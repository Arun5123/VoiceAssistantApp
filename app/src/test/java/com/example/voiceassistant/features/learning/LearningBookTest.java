package com.example.voiceassistant.features.learning;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LearningBookTest {
    @Test
    public void nextSkipsKnownWords() {
        LearningBook b = new LearningBook();
        String[] words = {"a", "b", "c"};
        int first = b.next(LearningBook.EN, 3, 10, i -> words[i]);
        b.add(LearningBook.EN, words[first], "m", 10);
        int second = b.next(LearningBook.EN, 3, 10, i -> words[i]);
        assertNotEquals(first, second);
        b.add(LearningBook.EN, words[second], "m", 10);
        b.add(LearningBook.EN, words[b.next(LearningBook.EN, 3, 10, i -> words[i])], "m", 10);
        assertEquals(3, b.count(LearningBook.EN));
        // All known: today's word again rather than nothing.
        assertTrue(b.next(LearningBook.EN, 3, 10, i -> words[i]) >= 0);
        b.add(LearningBook.EN, "a", "dup", 11);
        assertEquals(3, b.entries.size());
    }

    @Test
    public void quizWordOnlyFromEarlierDays() {
        LearningBook b = new LearningBook();
        b.add(LearningBook.TA, "nandri", "thank you", 100);
        assertNull(b.quizWord(null, 100));
        assertEquals("nandri", b.quizWord(null, 101).word);
        assertNull(b.quizWord(LearningBook.EN, 101));
        assertEquals(1, b.quizRound(null, 3).size());
    }

    @Test
    public void judge() {
        assertEquals(LearningBook.Verdict.RIGHT, LearningBook.judge("it means thanks", "thank you"));
        assertEquals(LearningBook.Verdict.RIGHT, LearningBook.judge("working hard and careful", "hard-working and careful"));
        assertEquals(LearningBook.Verdict.RIGHT, LearningBook.judge("a greeting", "hello, a respectful greeting"));
        assertEquals(LearningBook.Verdict.WRONG, LearningBook.judge("a kind of fruit", "thank you"));
        assertEquals(LearningBook.Verdict.DONT_KNOW, LearningBook.judge("I don't know", "thank you"));
        assertEquals(LearningBook.Verdict.SKIP, LearningBook.judge("stop", "thank you"));
        assertEquals(LearningBook.Verdict.SKIP, LearningBook.judge("not now", "thank you"));
    }

    @Test
    public void tamilWordsHaveRomanAndMeaning() {
        for (TamilWords.Word w : TamilWords.all()) {
            assertTrue(w.roman, w.roman.matches("[a-z]+"));
            assertTrue(!w.meaning.isEmpty() && !w.script.isEmpty());
        }
    }
}
