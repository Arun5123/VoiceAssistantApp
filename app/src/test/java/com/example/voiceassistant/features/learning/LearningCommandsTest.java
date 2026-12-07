package com.example.voiceassistant.features.learning;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class LearningCommandsTest {
    private static LearningCommands.Type type(String s) {
        LearningCommands.Command c = LearningCommands.parse(s);
        return c == null ? null : c.type;
    }

    @Test
    public void teach() {
        assertEquals(LearningCommands.Type.TEACH, type("teach me a word"));
        assertEquals(LearningCommands.Type.TEACH, type("Teach me a Tamil word"));
        assertEquals(LearningCommands.Lang.TA, LearningCommands.parse("teach me a tamil word").lang);
        assertEquals(LearningCommands.Lang.EN, LearningCommands.parse("teach me an english word").lang);
        assertEquals(LearningCommands.Type.TEACH, type("teach me a new tamil word"));
        assertEquals(LearningCommands.Type.TEACH, type("i want to learn tamil"));
        assertEquals(LearningCommands.Type.TEACH, type("another tamil word"));
    }

    @Test
    public void leavesDictionaryAndQuizPhrases() {
        assertNull(type("teach me a new word"));
        assertNull(type("give me another word"));
        assertNull(type("tamil quiz"));
        assertNull(type("stop the evening word quiz"));
        assertNull(type("word of the day"));
        assertNull(type("quiz me on my words"));
        assertNull(type("what's the news"));
        assertNull(type("read the news"));
        assertNull(type("what does serendipity mean"));
        assertNull(type("remind me every day at 8 to revise my words"));
        assertNull(type("give me a daily digest at 8 am"));
    }

    @Test
    public void schedule() {
        LearningCommands.Command c = LearningCommands.parse("teach me a word every day at 8 am");
        assertEquals(LearningCommands.Type.SCHEDULE, c.type);
        assertEquals(8, c.hour);
        assertEquals(LearningCommands.Lang.ANY, c.lang);
        c = LearningCommands.parse("daily tamil word at 7:30 pm");
        assertEquals(LearningCommands.Type.SCHEDULE, c.type);
        assertEquals(19, c.hour);
        assertEquals(30, c.minute);
        assertEquals(LearningCommands.Lang.TA, c.lang);
        assertEquals(LearningCommands.Type.SCHEDULE, type("start learning mode at 9 am"));
        assertEquals(LearningCommands.Type.CHANGE, type("start learning mode"));
        assertEquals(LearningCommands.Type.CHANGE, type("learning mode"));
        assertEquals(LearningCommands.Type.CHANGE, type("change my daily word time"));
    }

    @Test
    public void offAndStatus() {
        assertEquals(LearningCommands.Type.OFF, type("stop learning mode"));
        assertEquals(LearningCommands.Type.OFF, type("turn off the daily word"));
        assertEquals(LearningCommands.Type.OFF, type("no more daily tamil words"));
        assertEquals(LearningCommands.Type.STATUS, type("when is my daily word"));
        assertEquals(LearningCommands.Type.STATUS, type("is learning mode on"));
    }

    @Test
    public void quizAndNews() {
        assertEquals(LearningCommands.Type.QUIZ, type("quick quiz"));
        assertEquals(LearningCommands.Type.QUIZ, type("give me a quick quiz"));
        assertEquals(LearningCommands.Type.QUIZ, type("tamil word quiz"));
        assertEquals(LearningCommands.Lang.TA, LearningCommands.parse("quiz me on tamil words").lang);
        assertEquals(LearningCommands.Type.QUIZ, type("quiz me on what I learned"));
        assertEquals(LearningCommands.Type.NEWS, type("explain today's news simply"));
        assertEquals(LearningCommands.Type.NEWS, type("Explain the news"));
        assertEquals(LearningCommands.Type.NEWS, type("tell me the news in simple words"));
        assertEquals(LearningCommands.Type.NEWS, type("simple news please"));
    }

    @Test
    public void langReply() {
        assertEquals(LearningCommands.Lang.BOTH, LearningCommands.langReply("both"));
        assertEquals(LearningCommands.Lang.TA, LearningCommands.langReply("tamil words"));
        assertEquals(LearningCommands.Lang.EN, LearningCommands.langReply("English please"));
        assertNull(LearningCommands.langReply("what"));
    }
}
