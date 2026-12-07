package com.example.voiceassistant.features.wordquiz;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.language.WordOfTheDay;

import org.junit.Test;

public class WordBookTest {
    private static final long TODAY = 20_000;

    @Test
    public void rememberingAgainMovesTheWordToTheEnd() {
        WordBook b = new WordBook();
        b.remember("Diligent", "hard-working and careful", "", TODAY - 3);
        b.remember("frugal", "careful not to waste money", "", TODAY - 2);
        WordBook.Entry e = b.remember("diligent ", "", "", TODAY - 1);
        assertEquals(2, b.learned());
        assertSame(e, b.recent(1).get(0));
        assertEquals("diligent", e.word);
        assertEquals("hard-working and careful", e.meaning); // an empty meaning keeps the old one
        assertEquals(TODAY - 1, e.day);
        assertNull(b.remember("  ", "x", "", TODAY));
    }

    @Test
    public void eveningWordIsYesterdaysNewest() {
        WordBook b = new WordBook();
        b.remember("frugal", "m", "", TODAY - 1);
        b.remember("candid", "m", "", TODAY - 1);
        b.remember("vivid", "m", "", TODAY); // heard today: tomorrow's
        assertEquals("candid", b.dueForEvening(TODAY).word);
        b.record(b.find("candid"), true, TODAY);
        assertEquals("frugal", b.dueForEvening(TODAY).word);
        b.record(b.find("frugal"), false, TODAY);
        assertNull(b.dueForEvening(TODAY));
    }

    @Test
    public void aMissedEveningGetsOneMoreChance() {
        WordBook b = new WordBook();
        b.remember("candid", "m", "", TODAY - 2);
        assertEquals("candid", b.dueForEvening(TODAY).word);
        WordBook old = new WordBook();
        old.remember("candid", "m", "", TODAY - 3);
        assertNull(old.dueForEvening(TODAY));
    }

    @Test
    public void heardAgainAfterAQuizIsDueAgain() {
        WordBook b = new WordBook();
        b.remember("candid", "m", "", TODAY - 5);
        b.record(b.find("candid"), true, TODAY - 4);
        b.remember("candid", "m", "", TODAY - 1);
        assertEquals("candid", b.dueForEvening(TODAY).word);
    }

    @Test
    public void scoreAndCounts() {
        WordBook b = new WordBook();
        assertEquals(-1, b.percent());
        b.remember("a1", "m", "", TODAY - 10);
        b.remember("a2", "m", "", TODAY - 6);
        b.remember("a3", "m", "", TODAY);
        assertEquals(2, b.learnedThisWeek(TODAY));
        b.record(b.find("a1"), true, TODAY);
        b.record(b.find("a2"), true, TODAY);
        b.record(b.find("a3"), false, TODAY);
        assertEquals(3, b.asked);
        assertEquals(2, b.right);
        assertEquals(67, b.percent());
        assertEquals(1, b.find("a3").wrong);
        assertEquals(TODAY, b.find("a3").quizDay);
    }

    @Test
    public void recentIsNewestFirstAndCapped() {
        WordBook b = new WordBook();
        for (int i = 0; i < WordBook.MAX_WORDS + 5; i++) b.remember("w" + i, "m", "", i);
        assertEquals(WordBook.MAX_WORDS, b.learned());
        assertNull(b.find("w0"));
        assertEquals("w" + (WordBook.MAX_WORDS + 4), b.recent(3).get(0).word);
        assertEquals(3, b.recent(3).size());
    }

    @Test
    public void wordListFindsCuratedWordsAndPicksUnlearnedOnes() {
        WordOfTheDay.Word s = WordList.find("Serendipity");
        assertEquals("finding something good by chance", s.meaning);
        assertTrue(!s.tamil.isEmpty());
        assertNull(WordList.find("ubiquitous"));

        WordBook b = new WordBook();
        WordOfTheDay.Word todays = WordOfTheDay.forDay(TODAY);
        assertEquals(todays.word, WordList.next(b, TODAY).word);
        b.remember(todays.word, todays.meaning, "", TODAY);
        WordOfTheDay.Word other = WordList.next(b, TODAY);
        assertNotEquals(todays.word, other.word);
        assertTrue(!b.knows(other.word));
    }
}
