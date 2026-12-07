package com.example.voiceassistant.features.vocabulary;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** Spelled letters, tidying the word to learn, and spelling it back. */
public class SpellingTest {
    @Test
    public void spelledLettersJoin() {
        assertEquals("Kaushik", Spelling.spelledWord("k a u s h i k"));
        assertEquals("Kaushik", Spelling.spelledWord("K-A-U-S-H-I-K"));
        assertEquals("Kaushik", Spelling.spelledWord("k, a, u, s, h, i, k"));
    }

    @Test
    public void doubleAndLetterNames() {
        assertEquals("Thiruvalluvar", Spelling.spelledWord("t h i r u v a double l u v a r"));
        assertEquals("Kaushik", Spelling.spelledWord("kay a you s h i k"));
    }

    @Test
    public void spelledInsideASentence() {
        assertEquals("Koushik", Spelling.spelledWord("no it's k o u s h i k"));
    }

    @Test
    public void wordsAreNotSpelling() {
        assertNull(Spelling.spelledWord("thiruvalluvar"));
        assertNull(Spelling.spelledWord("yes"));
        assertNull(Spelling.spelledWord("you are right"));
        assertNull(Spelling.spelledWord("a b"));
        assertNull(Spelling.spelledWord(null));
        assertNull(Spelling.spelledWord("the name is a r rahman and he sings"));
    }

    @Test
    public void wordTidiesAndCapitalises() {
        assertEquals("Thiruvalluvar", Spelling.word("thiruvalluvar"));
        assertEquals("Thiruvalluvar", Spelling.word("the name thiruvalluvar."));
        assertEquals("McDonald", Spelling.word("McDonald"));
        assertEquals("A R Rahman", Spelling.word("a r rahman"));
        assertEquals("Kaushik", Spelling.word("k a u s h i k"));
        assertNull(Spelling.word("this is a much longer sentence than a name"));
        assertNull(Spelling.word(null));
    }

    @Test
    public void spellOut() {
        assertEquals("K, A, U, S, H, I, K", Spelling.spellOut("Kaushik"));
        assertEquals("A, space, R", Spelling.spellOut("A R"));
    }
}
