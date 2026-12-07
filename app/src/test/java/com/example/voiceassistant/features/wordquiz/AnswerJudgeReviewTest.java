package com.example.voiceassistant.features.wordquiz;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.language.WordOfTheDay;
import com.example.voiceassistant.features.wordquiz.AnswerJudge.Verdict;

import org.junit.Test;

/** Reviewer's checks of the lenient judge: opposites, declining, repeating and every curated word. */
public class AnswerJudgeReviewTest {
    private static Verdict judge(String answer, String word, String meaning) {
        return AnswerJudge.judge(answer, answer, word, meaning, "");
    }

    @Test
    public void everyCuratedMeaningJudgesItselfRight() {
        for (int i = 0; i < WordOfTheDay.size(); i++) {
            WordOfTheDay.Word w = WordOfTheDay.random(i);
            assertEquals(w.word, Verdict.RIGHT, judge(w.meaning, w.word, w.meaning));
            assertEquals(w.word, Verdict.RIGHT, judge("it means " + w.meaning.replaceAll("[;,]", ""), w.word, w.meaning));
        }
    }

    @Test
    public void theOppositeIsNotRight() {
        // "not proud; modest": "proud" used to be "Spot on!"
        assertEquals(Verdict.WRONG, judge("proud", "humble", "not proud; modest about yourself"));
        assertEquals(Verdict.RIGHT, judge("not proud", "humble", "not proud; modest about yourself"));
        assertEquals(Verdict.RIGHT, judge("modest", "humble", "not proud; modest about yourself"));
        // "honest and direct": "dishonest" used to count
        assertEquals(Verdict.WRONG, judge("dishonest", "candid", "honest and direct"));
        assertEquals(Verdict.RIGHT, judge("honest", "candid", "honest and direct"));
        // "careful not to waste money": wasting money is the opposite
        assertEquals(Verdict.WRONG, judge("wasting money", "frugal", "careful not to waste money"));
        assertEquals(Verdict.RIGHT, judge("not wasting money", "frugal", "careful not to waste money"));
        assertEquals(Verdict.WRONG, judge("willing to help", "reluctant", "not willing to do something"));
        assertEquals(Verdict.RIGHT, judge("unwilling", "reluctant", "not willing to do something"));
        assertEquals(Verdict.RIGHT, judge("not willing", "reluctant", "not willing to do something"));
        assertEquals(Verdict.CLOSE, judge("unavoidable", "inevitable", "certain to happen; cannot be avoided"));
        assertEquals(Verdict.CLOSE, judge("can't be avoided", "inevitable", "certain to happen; cannot be avoided"));
        assertEquals(Verdict.WRONG, judge("getting upset", "patience", "the ability to wait calmly without getting upset"));
    }

    @Test
    public void dontKnowIsNotANegation() {
        assertEquals(Verdict.DONT_KNOW, judge("i don't know", "frugal", "careful not to waste money"));
        assertEquals(Verdict.CLOSE, judge("i don't know, careful maybe", "frugal", "careful not to waste money"));
    }

    @Test
    public void stopIncludesTheWordQuiz() {
        assertTrue(AnswerJudge.isStop("stop the word quiz"));
        assertTrue(AnswerJudge.isStop("end the vocabulary quiz"));
        assertTrue(AnswerJudge.isStop("நிறுத்துங்கள்"));
        assertFalse(AnswerJudge.isStop("enough for a purpose"));
    }

    @Test
    public void declines() {
        for (String s : new String[]{"no", "not now", "maybe later", "no thanks", "i'm busy", "not right now jarvis",
                "never mind", "வேண்டாம்", "பிறகு"}) {
            assertTrue(s, AnswerJudge.isDecline(s));
        }
        for (String s : new String[]{"not willing", "not interested", "no idea", "later", "careful not to waste money",
                "skip", "nothing"}) {
            assertFalse(s, AnswerJudge.isDecline(s));
        }
    }

    @Test
    public void repeats() {
        for (String s : new String[]{"what", "repeat the question", "which word", "say that again", "okay", "yes", "என்ன"}) {
            assertTrue(s, AnswerJudge.isRepeat(s));
        }
        for (String s : new String[]{"what does it mean", "honest", "okay it means honest", "i don't know"}) {
            assertFalse(s, AnswerJudge.isRepeat(s));
        }
    }

    @Test
    public void negatedKeywordsAreMarked() {
        assertEquals("[!will]", AnswerJudge.stems("not willing to do something", "reluctant").toString());
        assertEquals("[careful, !waste, money]", AnswerJudge.stems("careful not to waste money", "frugal").toString());
        assertNotEquals(-1, AnswerJudge.stems("i don't know", "x").size());
        assertTrue(AnswerJudge.stems("i don't know", "x").isEmpty());
    }
}
