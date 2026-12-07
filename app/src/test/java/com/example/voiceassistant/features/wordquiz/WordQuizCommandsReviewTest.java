package com.example.voiceassistant.features.wordquiz;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import com.example.voiceassistant.features.wordquiz.WordQuizCommands.Type;

import org.junit.Test;

/** Reviewer's phrase checks: ways people ask that used to fall through to the trivia game. */
public class WordQuizCommandsReviewTest {
    @Test
    public void moreQuizPhrases() {
        for (String s : new String[]{"quiz me on vocabulary", "test me on vocabulary", "give me a vocabulary quiz",
                "quiz me on new words", "quiz me on my vocabulary words", "do a quick vocabulary quiz",
                "quiz me on the word of the day", "another word quiz", "start the word quiz", "Quiz me on my words",
                "word quiz again"}) {
            assertEquals(s, Type.QUIZ, WordQuizCommands.parse(s));
        }
    }

    @Test
    public void moreStatsAndListPhrases() {
        assertEquals(Type.STATS, WordQuizCommands.parse("how many words do i know"));
        assertEquals(Type.STATS, WordQuizCommands.parse("my vocabulary progress"));
        assertEquals(Type.LIST, WordQuizCommands.parse("what are the words i have learned"));
    }

    @Test
    public void singularStopAndTurnOn() {
        assertEquals(Type.OFF, WordQuizCommands.parse("stop the word quiz"));
        assertEquals(Type.OFF, WordQuizCommands.parse("pause the word quiz"));
        assertEquals(Type.OFF, WordQuizCommands.parse("turn off the vocabulary quiz"));
        assertEquals(Type.ON, WordQuizCommands.parse("turn on the word quiz"));
    }

    @Test
    public void stillLeavesOthersAlone() {
        for (String s : new String[]{"quiz me", "quiz me on tamil words", "quiz me on science", "what is a vocabulary test",
                "word of the day", "what's the word of the day", "teach me a new word", "what words have you learned",
                "add kaushik to your vocabulary", "meaning of vocabulary", "stop", "stop the quiz", "start a quiz"}) {
            assertNull(s, WordQuizCommands.parse(s));
        }
    }
}
