package com.example.voiceassistant.features.wordquiz;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.wordquiz.WordQuizCommands.Type;

import org.junit.Test;

public class WordQuizCommandsTest {
    @Test
    public void quizPhrases() {
        for (String s : new String[]{"quiz me on my words", "test my vocabulary", "quiz me on the words i have learned",
                "quiz me on the words ive learned", "test me on my vocabulary", "vocabulary quiz", "start a word quiz",
                "word quiz", "test my vocabulary please", "lets do a vocabulary test", "check my english vocabulary",
                "quiz me on my new words", "revise my words"}) {
            assertEquals(s, Type.QUIZ, WordQuizCommands.parse(s));
        }
    }

    @Test
    public void statsAndList() {
        for (String s : new String[]{"how many words have i learned", "how many words have i learnt", "how many words did i learn",
                "how many new words ive learned", "what's my vocabulary score", "whats my word quiz score",
                "how am i doing with my words"}) {
            assertEquals(s, Type.STATS, WordQuizCommands.parse(s));
        }
        for (String s : new String[]{"which words have i learned", "what words did i learn", "list the words i have learned"}) {
            assertEquals(s, Type.LIST, WordQuizCommands.parse(s));
        }
    }

    @Test
    public void eveningToggles() {
        assertEquals(Type.OFF, WordQuizCommands.parse("stop the evening word quiz"));
        assertEquals(Type.OFF, WordQuizCommands.parse("no more word quizzes"));
        assertEquals(Type.OFF, WordQuizCommands.parse("turn off the daily vocabulary quiz"));
        assertEquals(Type.ON, WordQuizCommands.parse("turn on the daily vocabulary quiz"));
        assertEquals(Type.ON, WordQuizCommands.parse("start the evening word quiz"));
        assertEquals(Type.ON, WordQuizCommands.parse("resume word quizzes"));
    }

    @Test
    public void leavesOtherFeaturesAlone() {
        for (String s : new String[]{"quiz me", "start a quiz", "play a quiz", "test me", "word of the day", "teach me a new word",
                "what is a quiz", "test my internet speed", "meaning of vocabulary", "how many words in this sentence",
                "stop", "define serendipity", "translate word to tamil", "general knowledge quiz"}) {
            assertNull(s, WordQuizCommands.parse(s));
        }
    }

    @Test
    public void featureUsesTheEarlyPass() {
        WordQuizFeature f = new WordQuizFeature();
        assertTrue(f.overridesBuiltIns());
        assertTrue(f.matches("quiz me on my words"));
        assertFalse(f.matches("quiz me"));
        assertEquals("wordquiz", f.id());
    }
}
