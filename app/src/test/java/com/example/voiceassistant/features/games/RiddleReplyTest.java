package com.example.voiceassistant.features.games;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import com.example.voiceassistant.utils.Conversation;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/** BUG-32 and its review: the games riddle (GamesFeature.onRiddleReply) leaves for new questions but keeps question-shaped guesses. */
public class RiddleReplyTest {
    /** "I am tall when I am young and short when I am old." The answer is a candle. */
    private static Riddles.Riddle candle() {
        for (Riddles.Riddle r : Riddles.ALL) if (r.answer(false).toLowerCase().contains("candle")) return r;
        throw new AssertionError("no candle riddle");
    }

    private static final class Fake implements Conversation {
        final List<String> said = new ArrayList<>();
        String question;
        Reply pending;

        @Override public Context context() { return null; }
        @Override public boolean tamil() { return false; }
        @Override public String t(String ta, String en) { return en; }
        @Override public void reply(String text) { said.add(text); }
        @Override public void say(String text, boolean keepConversation, Runnable after) { said.add(text); }
        @Override public void progress(String text, Runnable afterSpoken) { said.add(text); }
        @Override public void ask(String q, Reply handler) { question = q; pending = handler; }
        @Override public void launchAndEnd(boolean launched, String message) { said.add(message); }
        @Override public String original() { return ""; }
        @Override public boolean isYes(String reply) { return reply.matches("^(?:yes|yeah|ok|okay|sure)\\b.*"); }
        @Override public boolean isNo(String reply) { return reply.matches("^(?:no|nope|nah)\\b.*"); }
    }

    /** One reply to an open riddle: whether the riddle took it, and what it asked next. */
    private static String[] reply(String text) {
        Fake c = new Fake();
        boolean took = new GamesFeature().onRiddleReply(c, candle(), false, text, new int[1]);
        return new String[]{String.valueOf(took), c.question == null ? "" : c.question};
    }

    @Test
    public void newQuestionsLeaveTheRiddle() {
        for (String s : new String[]{"what's the news", "who won the match", "what is the weather today", "how is the traffic to office"}) {
            assertEquals(s, "false", reply(s)[0]);
        }
    }

    @Test
    public void questionShapedWrongGuessesStayAndCountATry() {
        for (String s : new String[]{"is it a ghost", "how about a shadow", "what about an echo", "what about a towel",
                "would it be a shadow", "does it have legs", "could it be a tree", "maybe a shadow", "is the answer a tree", "a shadow", "i think it's a ghost",
                "has it got wheels", "perhaps the moon", "was it a lamp"}) {
            String[] r = reply(s);
            assertEquals(s, "true", r[0]);
            assertTrue(s + " -> " + r[1], r[1].startsWith("Not quite"));
        }
    }

    /** QA probe 2026-11-16: these were swallowed as wrong guesses by the first BUG-32 review fix. */
    @Test
    public void newRequestsWithGuessOpeningsLeaveTheRiddle() {
        for (String s : new String[]{"how about the weather", "what about the news", "how about a joke", "what about tomorrow's weather",
                "does it rain tomorrow", "is it going to rain today", "is it raining in chennai", "is it cold outside",
                "is it a holiday today", "maybe later", "what about the dollar rate", "how about some music", "is it raining",
                "what about my meeting", "how about the traffic", "maybe tomorrow", "is it time"}) {
            assertEquals(s, "false", reply(s)[0]);
            assertFalse(s, GamesFeature.isQuestionShapedGuess(s));
        }
        for (String s : new String[]{"is it going to rain today", "is it cold outside", "how about the weather", "maybe later", "is it a holiday today"}) {
            assertTrue(s, GamesFeature.isQuestionShapedRequest(s));
        }
        for (String s : new String[]{"is it a ghost", "how about a shadow", "does it have legs", "is it in the kitchen"}) {
            assertFalse(s, GamesFeature.isQuestionShapedRequest(s));
        }
    }

    /** "What is always in front of you but can never be seen?" The answer is the future, and "tomorrow" is accepted for it. */
    private static Riddles.Riddle future() {
        for (Riddles.Riddle r : Riddles.ALL) if (r.answer(false).toLowerCase().contains("future")) return r;
        throw new AssertionError("no future riddle");
    }

    /** QA 2026-12-01: the calendar question was swallowed whenever the future riddle (which accepts "tomorrow") came up. */
    @Test
    public void aQuestionHoldingAnAnswerWordLeavesTheRiddle() {
        Riddles.Riddle future = future();
        for (String s : new String[]{"what's on my calendar tomorrow", "what's the news tomorrow", "where is my meeting"}) {
            assertTrue(s, GamesFeature.opensAsQuestion(s));
            assertTrue(s, GamesFeature.riddleLeaves(future, s));
        }
        // A bare accepted answer is still right, and a guess-shaped question is still a try.
        assertFalse("tomorrow", GamesFeature.riddleLeaves(future, "tomorrow"));
        assertFalse("is it a shadow", GamesFeature.riddleLeaves(future, "is it a shadow"));
    }

    @Test
    public void guessObjectIsAnArticleAndANoun() {
        assertTrue(GamesFeature.isGuessObject("a shadow"));
        assertTrue(GamesFeature.isGuessObject("legs"));
        assertTrue(GamesFeature.isGuessObject("the wind"));
        assertTrue(GamesFeature.isGuessObject("a paper boat"));
        assertFalse(GamesFeature.isGuessObject("the weather"));
        assertFalse(GamesFeature.isGuessObject("going to rain today"));
        assertFalse(GamesFeature.isGuessObject("tomorrow's weather"));
        assertFalse(GamesFeature.isGuessObject("a holiday today"));
        assertFalse(GamesFeature.isGuessObject("raining in chennai"));
        assertFalse(GamesFeature.isGuessObject("2 apples"));
        assertFalse(GamesFeature.isGuessObject(""));
    }

    @Test
    public void questionShapedRightGuessWins() {
        Fake c = new Fake();
        assertTrue(new GamesFeature().onRiddleReply(c, candle(), false, "what about a candle", new int[1]));
        assertTrue(c.question, c.question.startsWith("That's right"));
        assertFalse(c.question.startsWith("Not quite"));
    }
}
