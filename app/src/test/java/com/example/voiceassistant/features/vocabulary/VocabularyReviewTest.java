package com.example.voiceassistant.features.vocabulary;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;

/** Review tests: phrasings with a vocabulary suffix, stolen phrases, the spoken original, names and the retry rule. */
public class VocabularyReviewTest {
    private static void is(VocabularyCommands.Type type, String phrase, String command) {
        VocabularyCommands.Parsed p = VocabularyCommands.parse(command);
        if (p == null) throw new AssertionError("not parsed: " + command);
        assertEquals(command, type, p.type);
        assertEquals(command, phrase, p.phrase);
    }

    @Test
    public void vocabularySuffixIsNotPartOfTheWord() {
        is(VocabularyCommands.Type.FORGET, "kaushik", "remove the word kaushik from your vocabulary");
        is(VocabularyCommands.Type.FORGET, "kaushik", "delete the name kaushik from my word list");
        is(VocabularyCommands.Type.LEARN, "kaushik", "save the word kaushik to your vocabulary");
        is(VocabularyCommands.Type.LEARN, "the name ezhil", "add the name ezhil to your vocabulary");
        is(VocabularyCommands.Type.LEARN, "kaushik", "okay jarvis learn the name kaushik");
        is(VocabularyCommands.Type.LEARN, "kaushik", "learn the name kaushik from now on");
        is(VocabularyCommands.Type.FORGET, "a r rahman", "forget a r rahman from your vocabulary");
    }

    @Test
    public void leavesListsAndTranslationAlone() {
        assertNull(VocabularyCommands.parse("remove the name ravi from the list"));
        assertNull(VocabularyCommands.parse("delete the word milk from my shopping list"));
        assertNull(VocabularyCommands.parse("remember how to spell kaushik in tamil"));
        assertNull(VocabularyCommands.parse("learn the word for water in tamil"));
        assertNull(VocabularyCommands.parse("save the name ravi to my contacts"));
        assertNull(VocabularyCommands.parse("forget the name of my doctor"));
        assertNull(VocabularyCommands.parse("call ravi"));
        assertNull(VocabularyCommands.parse("what is my name"));
    }

    @Test
    public void spokenOriginalKeepsStutterLikeLetters() {
        // The router collapses "a a" in commands ("the the" stutter); the spoken original still has both.
        VocabularyCommands.Parsed cleaned = VocabularyCommands.parse("learn the name s a r a");
        VocabularyCommands.Parsed p = VocabularyCommands.fromOriginal("Learn the name S A A R A.", cleaned);
        assertEquals(VocabularyCommands.Type.LEARN, p.type);
        assertEquals("Saara", Spelling.word(p.phrase));
        // A Tamil original, or one that parses differently, keeps the cleaned command.
        assertEquals(cleaned, VocabularyCommands.fromOriginal("சாரா என்ற பெயரைக் கற்றுக்கொள்", cleaned));
        assertEquals(cleaned, VocabularyCommands.fromOriginal(null, cleaned));
        assertEquals(cleaned, VocabularyCommands.fromOriginal("what words have you learned", cleaned));
    }

    @Test
    public void phraseAsSpokenNeverCrashesOnCaseChanges() {
        // "İ" lower-cases to two characters, which shifted the indexes.
        assertEquals("kaushik", VocabularyCommands.phraseAsSpoken("İİİİ learn kaushik", "kaushik"));
        assertEquals("Kaushik", VocabularyCommands.phraseAsSpoken("Learn the name Kaushik!", "kaushik"));
        assertEquals("ravi", VocabularyCommands.phraseAsSpoken("", "ravi"));
    }

    @Test
    public void spellingStripsLeadIns() {
        assertEquals("Kaushik", Spelling.word("it's kaushik"));
        assertEquals("Thiruvalluvar", Spelling.word("the name is thiruvalluvar"));
        assertEquals("Ezhil", Spelling.word("the word ezhil"));
        assertEquals("Kaushik", Spelling.word("it's k a u s h i k"));
    }

    @Test
    public void tamilIsSpelledBySyllable() {
        assertEquals("கௌ, ஷி, க்", Spelling.spellOut("கௌஷிக்"));
        assertEquals("K, A, U, S, H, I, K", Spelling.spellOut("Kaushik"));
    }

    @Test
    public void honorificsAreNotFirstNames() {
        assertEquals("Ravi", HintRanker.firstName("Dr. Ravi Kumar"));
        assertEquals("Lakshmi", HintRanker.firstName("Mrs Lakshmi"));
        assertEquals("Arun", HintRanker.firstName("K. Arun Kumar"));
        assertNull(HintRanker.firstName("Dr. K"));
        HintRanker r = new HintRanker();
        r.addPerson("Dr Ravi", 50);
        assertEquals(Arrays.asList("Dr Ravi", "Ravi"), r.top(10));
    }

    @Test
    public void failureRetriesInTenMinutesNotOnEveryListen() {
        long now = 1_000_000_000L;
        long failedAt = Freshness.afterFailure(now);
        assertTrue(!Freshness.stale(failedAt, now + 60_000));
        assertTrue(Freshness.stale(failedAt, now + Freshness.RETRY_MS));
    }
}
