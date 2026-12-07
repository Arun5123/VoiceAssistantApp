package com.example.voiceassistant.features.vocabulary;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** The vocabulary phrasings, and the phrases they must leave to other features. */
public class VocabularyCommandsTest {
    private static void is(VocabularyCommands.Type type, String phrase, String command) {
        VocabularyCommands.Parsed p = VocabularyCommands.parse(command);
        if (p == null) throw new AssertionError("not parsed: " + command);
        assertEquals(command, type, p.type);
        assertEquals(command, phrase, p.phrase);
    }

    @Test
    public void learn() {
        is(VocabularyCommands.Type.LEARN, "thiruvalluvar", "learn the name thiruvalluvar");
        is(VocabularyCommands.Type.LEARN, "kaushik", "remember how to spell kaushik");
        is(VocabularyCommands.Type.LEARN, "kaushik", "jarvis please learn the word kaushik");
        is(VocabularyCommands.Type.LEARN, "k a u s h i k", "learn the name k a u s h i k");
        is(VocabularyCommands.Type.LEARN, "ezhil", "add ezhil to your vocabulary");
        is(VocabularyCommands.Type.LEARN, "a r rahman", "learn to recognise a r rahman");
        is(VocabularyCommands.Type.LEARN, "kaushik", "remember the spelling of kaushik please");
    }

    @Test
    public void askAndList() {
        is(VocabularyCommands.Type.ASK, "", "teach you a new name");
        is(VocabularyCommands.Type.ASK, "", "i want to teach you a word");
        is(VocabularyCommands.Type.ASK, "", "learn a new name");
        is(VocabularyCommands.Type.LIST, "", "what words have you learned");
        is(VocabularyCommands.Type.LIST, "", "what words have you learnt");
        is(VocabularyCommands.Type.LIST, "", "which names have you learned so far");
        is(VocabularyCommands.Type.LIST, "", "list the words you've learned");
        is(VocabularyCommands.Type.LIST, "", "what's in your vocabulary");
    }

    @Test
    public void forget() {
        is(VocabularyCommands.Type.FORGET, "kaushik", "forget the word kaushik");
        is(VocabularyCommands.Type.FORGET, "kaushik", "remove kaushik from your vocabulary");
        is(VocabularyCommands.Type.FORGET, "ezhil", "unlearn ezhil");
    }

    @Test
    public void leavesOtherFeaturesAlone() {
        assertNull(VocabularyCommands.parse("remember that i parked on level 2"));
        assertNull(VocabularyCommands.parse("remember the name of my doctor is ravi"));
        assertNull(VocabularyCommands.parse("remember my wife's name is priya"));
        assertNull(VocabularyCommands.parse("how do you spell necessary"));
        assertNull(VocabularyCommands.parse("spell necessary"));
        assertNull(VocabularyCommands.parse("what is the meaning of serendipity"));
        assertNull(VocabularyCommands.parse("learn tamil"));
        assertNull(VocabularyCommands.parse("forget it"));
        assertNull(VocabularyCommands.parse("learn the name of the capital of france and tell me its history"));
        assertNull(VocabularyCommands.parse("save the name ravi as my brother"));
        assertNull(VocabularyCommands.parse("learn a new word every day"));
        assertNull(VocabularyCommands.parse("learn a new word today"));
        assertNull(VocabularyCommands.parse("teach me a new word"));
        assertNull(VocabularyCommands.parse("which words have i learned"));
        assertNull(VocabularyCommands.parse("test my vocabulary"));
        assertNull(VocabularyCommands.parse("quiz me on my words"));
        assertNull(VocabularyCommands.parse("forget the nickname amma"));
        assertNull(VocabularyCommands.parse("what nicknames do you know"));
        assertNull(VocabularyCommands.parse(""));
        assertNull(VocabularyCommands.parse(null));
    }

    @Test
    public void phraseKeepsSpokenCapitals() {
        assertEquals("Kaushik", VocabularyCommands.phraseAsSpoken("Learn the name Kaushik", "kaushik"));
        assertEquals("kaushik", VocabularyCommands.phraseAsSpoken(null, "kaushik"));
        assertEquals("kaushik", VocabularyCommands.phraseAsSpoken("கௌஷிக் பெயரைக் கற்றுக்கொள்", "kaushik"));
    }
}
