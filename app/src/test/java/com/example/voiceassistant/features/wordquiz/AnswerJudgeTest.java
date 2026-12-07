package com.example.voiceassistant.features.wordquiz;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.wordquiz.AnswerJudge.Verdict;

import org.junit.Test;

public class AnswerJudgeTest {
    private static Verdict judge(String answer, String word, String meaning) {
        return AnswerJudge.judge(answer, answer, word, meaning, "");
    }

    @Test
    public void twoKeywordsAreRight() {
        assertEquals(Verdict.RIGHT, judge("something good happening by chance", "serendipity", "finding something good by chance"));
        assertEquals(Verdict.RIGHT, judge("it means hard working", "diligent", "hard-working and careful"));
    }

    @Test
    public void shortMeaningsNeedOneKeyword() {
        assertEquals(Verdict.RIGHT, judge("thankful", "grateful", "feeling thankful"));
        assertEquals(Verdict.RIGHT, judge("being thankful for something", "grateful", "feeling thankful"));
        assertEquals(Verdict.RIGHT, judge("exact", "precisely", "exactly"));
        assertEquals(Verdict.RIGHT, judge("patience means waiting calmly", "patience", "the ability to wait calmly without getting upset"));
    }

    @Test
    public void stemsAndPartsOfWordsMatch() {
        assertEquals(Verdict.RIGHT, judge("unwilling", "reluctant", "not willing to do something"));
        assertEquals(Verdict.RIGHT, judge("thanks", "grateful", "feeling thankful"));
        assertEquals(Verdict.CLOSE, judge("finding by luck", "serendipity", "finding something good by chance"));
        assertEquals(Verdict.CLOSE, judge("being careful", "diligent", "hard-working and careful"));
    }

    @Test
    public void wrongAnswersAndTheWordItself() {
        assertEquals(Verdict.WRONG, judge("a kind of fruit", "serendipity", "finding something good by chance"));
        assertEquals(Verdict.WRONG, judge("serendipity", "serendipity", "finding something good by chance"));
        assertEquals(Verdict.WRONG, judge("not interested", "reluctant", "not willing to do something"));
    }

    @Test
    public void dontKnow() {
        assertEquals(Verdict.DONT_KNOW, judge("i don't know", "frugal", "careful not to waste money"));
        assertEquals(Verdict.DONT_KNOW, judge("no idea", "frugal", "careful not to waste money"));
        assertEquals(Verdict.DONT_KNOW, judge("i forgot, tell me", "frugal", "careful not to waste money"));
        // a guess that says "not sure" still counts
        assertEquals(Verdict.CLOSE, judge("not sure, saving money", "frugal", "careful not to waste money"));
    }

    @Test
    public void tamilAnswerMatchesTheTamilMeaning() {
        assertEquals(Verdict.RIGHT, AnswerJudge.judge("modesty", "அடக்கம்", "humble", "not proud; modest about yourself", "அடக்கமான"));
        assertEquals(Verdict.RIGHT, AnswerJudge.judge("patience", "பொறுமை", "patience", "the ability to wait calmly", "பொறுமை"));
        assertEquals(Verdict.DONT_KNOW, AnswerJudge.judge("i don't know", "தெரியாது", "humble", "not proud", "அடக்கமான"));
    }

    @Test
    public void stopAndCommands() {
        assertTrue(AnswerJudge.isStop("stop"));
        assertTrue(AnswerJudge.isStop("stop the quiz"));
        assertTrue(AnswerJudge.isStop("okay that's enough"));
        assertTrue(AnswerJudge.isStop("போதும்"));
        assertFalse(AnswerJudge.isStop("to stop doing something"));
        assertFalse(AnswerJudge.isStop(null));
        assertTrue(AnswerJudge.looksLikeCommand("call ravi"));
        assertTrue(AnswerJudge.looksLikeCommand("what's the weather"));
        assertFalse(AnswerJudge.looksLikeCommand("finding something by chance"));
    }

    @Test
    public void stemming() {
        assertEquals("find", AnswerJudge.stem("finding"));
        assertEquals("careful", AnswerJudge.stem("carefully"));
        assertEquals("need", AnswerJudge.stem("needs"));
        assertEquals("memory", AnswerJudge.stem("memories"));
        assertEquals("is", AnswerJudge.stem("is"));
    }

    @Test
    public void aiPromptAndReply() {
        String prompt = AnswerJudge.aiPrompt("serendipity", "finding something good by chance", "a lucky accident");
        assertTrue(prompt.contains("\"serendipity\""));
        assertTrue(prompt.contains("a lucky accident"));
        assertEquals(Boolean.TRUE, AnswerJudge.parseAi("YES."));
        assertEquals(Boolean.TRUE, AnswerJudge.parseAi(" **Yes**, roughly"));
        assertEquals(Boolean.FALSE, AnswerJudge.parseAi("No, that's a different idea."));
        assertNull(AnswerJudge.parseAi("Maybe"));
        assertNull(AnswerJudge.parseAi(null));
    }
}
