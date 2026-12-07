package com.example.voiceassistant.features.vocabulary;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

/** Ranking, de-duplication and cleaning of the recogniser hints. */
public class HintRankerTest {
    @Test
    public void duplicatesIgnoringCaseAndPunctuationAreOnePhrase() {
        HintRanker r = new HintRanker();
        r.add("Ravi", HintRanker.CONTACT);
        r.add("ravi", HintRanker.APP);
        r.add("Ravi.", HintRanker.LIST);
        assertEquals(1, r.size());
        assertEquals(Arrays.asList("Ravi"), r.top(10));
    }

    @Test
    public void duplicateKeepsTheBestWeight() {
        HintRanker r = new HintRanker();
        r.add("Ezhil", HintRanker.APP);
        r.add("Zomato", HintRanker.APP);
        r.add("ezhil", HintRanker.CUSTOM);
        assertEquals(Arrays.asList("Ezhil", "Zomato"), r.top(10));
    }

    @Test
    public void higherWeightFirstThenInsertionOrder() {
        HintRanker r = new HintRanker();
        r.add("WhatsApp", HintRanker.APP);
        r.add("Shopping", HintRanker.LIST);
        r.add("Kaushik", HintRanker.CUSTOM);
        r.add("Jarvis", HintRanker.WAKE_WORD);
        r.add("Packing", HintRanker.LIST);
        assertEquals(Arrays.asList("Kaushik", "Jarvis", "Shopping", "Packing", "WhatsApp"), r.top(10));
    }

    @Test
    public void topIsCapped() {
        HintRanker r = new HintRanker();
        for (int i = 0; i < 300; i++) r.add("Name" + (char) ('a' + i % 26) + (char) ('a' + i / 26), HintRanker.CONTACT);
        assertEquals(300, r.size());
        List<String> top = r.top(HintRanker.MAX);
        assertEquals(HintRanker.MAX, top.size());
        assertEquals("Nameaa", top.get(0));
    }

    @Test
    public void personAddsFirstNameJustBelowFullName() {
        HintRanker r = new HintRanker();
        r.addPerson("K. Arun Kumar", HintRanker.CONTACT);
        r.add("Settings", HintRanker.APP);
        assertEquals(Arrays.asList("K. Arun Kumar", "Arun", "Settings"), r.top(10));
    }

    @Test
    public void firstNameSharedByTwoContactsAppearsOnce() {
        HintRanker r = new HintRanker();
        r.addPerson("Ravi Kumar", HintRanker.CONTACT);
        r.addPerson("Ravi Shankar", HintRanker.FAVOURITE);
        List<String> top = r.top(10);
        assertEquals(Arrays.asList("Ravi Shankar", "Ravi", "Ravi Kumar"), top);
    }

    @Test
    public void callBonusIsCapped() {
        assertEquals(0, HintRanker.callBonus(0));
        assertEquals(6, HintRanker.callBonus(3));
        assertEquals(HintRanker.MAX_CALL_BONUS, HintRanker.callBonus(500));
        assertEquals(0, HintRanker.callBonus(-2));
    }

    @Test
    public void cleanDropsJunk() {
        assertNull(HintRanker.clean(null));
        assertNull(HintRanker.clean("a"));
        assertNull(HintRanker.clean("ravi@gmail.com"));
        assertNull(HintRanker.clean("https://example.com"));
        assertNull(HintRanker.clean("+91 98765 43210"));
        assertNull(HintRanker.clean("9876543210 Office"));
        assertNull(HintRanker.clean("12345"));
        assertNull(HintRanker.clean("one two three four five six"));
        assertNull(HintRanker.clean("A very long application name that goes on"));
        assertNull(HintRanker.clean("😀😀"));
    }

    @Test
    public void cleanTidiesNames() {
        assertEquals("Amma", HintRanker.clean("  Amma ❤️ "));
        assertEquals("Ravi (Office)".replace("(", "").replace(")", ""), HintRanker.clean("Ravi (Office)"));
        assertEquals("AT&T", HintRanker.clean("AT&T"));
        assertEquals("O'Brien", HintRanker.clean("O'Brien"));
        assertEquals("Ravi 2", HintRanker.clean("Ravi 2"));
        assertEquals("சென்னை", HintRanker.clean("சென்னை"));
        assertEquals("திருவள்ளுவர் நகர்", HintRanker.clean("திருவள்ளுவர் நகர்"));
    }

    @Test
    public void tamilPhrasesAreKept() {
        HintRanker r = new HintRanker();
        assertTrue(r.add("மதுரை", HintRanker.PLACE));
        assertFalse(r.add("", HintRanker.PLACE));
        assertEquals(Arrays.asList("மதுரை"), r.top(5));
    }

    @Test
    public void keyIgnoresCaseDotsAndDashes() {
        assertEquals(HintRanker.key("K. Arun"), HintRanker.key("k arun"));
        assertEquals(HintRanker.key("Jean-Luc"), HintRanker.key("jean luc"));
    }

    @Test
    public void firstNameSkipsInitialsAndNumbers() {
        assertEquals("Arun", HintRanker.firstName("K. Arun Kumar"));
        assertEquals("Arun", HintRanker.firstName("KR Arun"));
        assertEquals("Ravi", HintRanker.firstName("Ravi Kumar"));
        assertNull(HintRanker.firstName("Ravi"));
        assertNull(HintRanker.firstName(null));
        assertEquals("Office", HintRanker.firstName("2 Office"));
    }
}
