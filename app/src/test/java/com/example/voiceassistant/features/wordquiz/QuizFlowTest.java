package com.example.voiceassistant.features.wordquiz;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import org.junit.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The word-quiz conversations with a scripted user: nothing touches the phone. */
public class QuizFlowTest {
    private static final long TODAY = 20_000;
    private int saves;

    private QuizFlow.Plan plan() {
        QuizFlow.Plan p = new QuizFlow.Plan();
        p.today = TODAY;
        p.name = "Arun";
        p.save = () -> saves++;
        p.random = new Random(7);
        return p;
    }

    private static WordBook.Entry serendipity(QuizFlow.Plan p, long day) {
        return p.book.remember("serendipity", "finding something good by chance", "எதிர்பாராமல் கிடைக்கும் நல்ல அதிர்ஷ்டம்", day);
    }

    // ------------------------------------------------------------------ evening

    @Test
    public void eveningRightAnswerThenNewWord() {
        QuizFlow.Plan p = plan();
        WordBook.Entry e = serendipity(p, TODAY - 1);
        ScriptedConversation c = new ScriptedConversation();
        QuizFlow.evening(c, p, e);
        assertEquals("Quick quiz, Arun! Yesterday's word was 'serendipity'. What does it mean?", c.last());
        assertTrue(c.user("something good that happens by chance"));
        assertTrue(c.last(), c.last().contains("'serendipity' means finding something good by chance."));
        assertTrue(c.last(), c.last().endsWith("Want a new word for tomorrow?"));
        assertEquals(1, p.book.asked);
        assertEquals(1, p.book.right);
        assertEquals(TODAY, e.quizDay);
        assertTrue(c.user("yes please"));
        assertTrue(c.last(), c.last().startsWith("Here's your new word: '"));
        assertTrue(c.last(), c.last().endsWith("I'll ask you about it tomorrow!"));
        assertTrue(c.ended);
        assertEquals(2, p.book.learned());
        assertEquals(TODAY, p.book.recent(1).get(0).day);
        assertTrue(saves >= 2);
    }

    @Test
    public void eveningWrongAnswerExplainsWithAnExample() {
        QuizFlow.Plan p = plan();
        ScriptedConversation c = new ScriptedConversation();
        QuizFlow.evening(c, p, serendipity(p, TODAY - 1));
        assertTrue(c.user("a kind of fruit"));
        assertTrue(c.last(), c.last().startsWith("Not quite. 'serendipity' means finding something good by chance. For example: "));
        assertEquals(0, p.book.right);
        assertEquals(1, p.book.asked);
        assertTrue(c.user("no thanks"));
        assertEquals("Okay. See you tomorrow!", c.last());
        assertTrue(c.ended);
        assertEquals(1, p.book.learned());
    }

    @Test
    public void dontKnowIsKind() {
        QuizFlow.Plan p = plan();
        ScriptedConversation c = new ScriptedConversation();
        QuizFlow.evening(c, p, serendipity(p, TODAY - 2));
        assertEquals("Quick quiz, Arun! The word from the other day was 'serendipity'. What does it mean?", c.last());
        c.user("i don't know");
        assertTrue(c.last(), c.last().startsWith("No problem. 'serendipity' means"));
    }

    @Test
    public void closeAnswerCountsAsRight() {
        QuizFlow.Plan p = plan();
        ScriptedConversation c = new ScriptedConversation();
        QuizFlow.evening(c, p, serendipity(p, TODAY - 1));
        c.user("finding by luck");
        assertTrue(c.last(), c.last().startsWith("Close enough! To be exact, 'serendipity' means"));
        assertEquals(1, p.book.right);
    }

    @Test
    public void unrelatedReplyRunsAsACommand() {
        QuizFlow.Plan p = plan();
        ScriptedConversation c = new ScriptedConversation();
        QuizFlow.evening(c, p, serendipity(p, TODAY - 1));
        assertFalse(c.user("call ravi"));
        assertEquals(0, p.book.asked);
    }

    @Test
    public void unrelatedReplyToTheNewWordOfferRunsAsACommand() {
        QuizFlow.Plan p = plan();
        ScriptedConversation c = new ScriptedConversation();
        QuizFlow.evening(c, p, serendipity(p, TODAY - 1));
        c.user("good luck by chance");
        assertFalse(c.user("what's the weather"));
        assertEquals(1, p.book.learned());
    }

    @Test
    public void stopEndsWithoutScoring() {
        QuizFlow.Plan p = plan();
        ScriptedConversation c = new ScriptedConversation();
        QuizFlow.evening(c, p, serendipity(p, TODAY - 1));
        assertTrue(c.user("stop"));
        assertEquals("Okay, we'll do it another time.", c.last());
        assertTrue(c.ended);
        assertEquals(0, p.book.asked);
    }

    @Test
    public void aiRescuesAnAnswerInOtherWords() {
        QuizFlow.Plan p = plan();
        List<String> asked = new ArrayList<>();
        p.ai = (word, meaning, answer, done) -> {
            asked.add(answer);
            done.accept(true);
        };
        ScriptedConversation c = new ScriptedConversation();
        QuizFlow.evening(c, p, serendipity(p, TODAY - 1));
        assertTrue(c.user("a happy accident"));
        assertEquals("a happy accident", asked.get(0));
        assertTrue(c.said.contains("Hmm, let me think about that."));
        assertEquals(1, p.book.right);
        assertTrue(c.last(), c.last().endsWith("Want a new word for tomorrow?"));
    }

    @Test
    public void withoutAModelAnswerTheAiCantJudgeIsWrong() {
        QuizFlow.Plan p = plan();
        p.ai = (word, meaning, answer, done) -> done.accept(null);
        ScriptedConversation c = new ScriptedConversation();
        QuizFlow.evening(c, p, serendipity(p, TODAY - 1));
        c.user("a happy accident");
        assertTrue(c.last(), c.last().startsWith("Not quite."));
        assertEquals(0, p.book.right);
    }

    @Test
    public void rightAnswersSkipTheModel() {
        QuizFlow.Plan p = plan();
        p.ai = (word, meaning, answer, done) -> { throw new AssertionError("not needed"); };
        ScriptedConversation c = new ScriptedConversation();
        QuizFlow.evening(c, p, serendipity(p, TODAY - 1));
        assertTrue(c.user("good things found by chance"));
        assertEquals(1, p.book.right);
    }

    // ------------------------------------------------------------------ "quiz me on my words"

    @Test
    public void roundOverRecentWordsWithScore() {
        QuizFlow.Plan p = plan();
        p.book.remember("frugal", "careful not to waste money", "", TODAY - 3);
        p.book.remember("candid", "honest and direct", "", TODAY - 2);
        serendipity(p, TODAY - 1);
        ScriptedConversation c = new ScriptedConversation();
        QuizFlow.round(c, p);
        assertTrue(c.last(), c.last().startsWith("Okay, 3 questions on your recent words. First, what does '"));
        Set<String> seen = new HashSet<>();
        // right, wrong, right
        seen.add(answer(c, p, true));
        assertTrue(c.last(), c.last().contains("Next, what does '"));
        seen.add(answer(c, p, false));
        assertTrue(c.last(), c.last().contains("Last one: what does '"));
        seen.add(answer(c, p, true));
        assertEquals(3, seen.size());
        assertTrue(c.last(), c.last().endsWith("You got 2 out of 3. Nicely done! Overall, 2 out of 3 right."));
        assertFalse(c.waiting());
    }

    @Test
    public void roundIsFiveQuestionsFromTheLastSevenWords() {
        QuizFlow.Plan p = plan();
        String[][] words = {{"w1", "alpha"}, {"w2", "bravo"}, {"w3", "charlie"}, {"w4", "delta"}, {"w5", "echo"},
                {"w6", "foxtrot"}, {"w7", "golf"}, {"w8", "hotel"}, {"w9", "india"}};
        for (int i = 0; i < words.length; i++) p.book.remember(words[i][0], words[i][1], "", TODAY - 9 + i);
        ScriptedConversation c = new ScriptedConversation();
        QuizFlow.round(c, p);
        for (int i = 0; i < QuizFlow.ROUND; i++) {
            String w = answer(c, p, true);
            assertFalse(w, w.equals("w1") || w.equals("w2"));
        }
        assertTrue(c.last(), c.last().contains("You got 5 out of 5. Perfect score!"));
    }

    @Test
    public void stopMidRoundGivesTheScoreSoFar() {
        QuizFlow.Plan p = plan();
        p.book.remember("frugal", "careful not to waste money", "", TODAY - 3);
        p.book.remember("candid", "honest and direct", "", TODAY - 2);
        ScriptedConversation c = new ScriptedConversation();
        QuizFlow.round(c, p);
        answer(c, p, true);
        assertTrue(c.user("that's enough"));
        assertEquals("Okay, stopping here. You got 1 out of 1.", c.last());
    }

    @Test
    public void roundWithNoWordsSaysHowToStart() {
        ScriptedConversation c = new ScriptedConversation();
        QuizFlow.round(c, plan());
        assertTrue(c.last(), c.last().startsWith("You haven't learned any words with me yet."));
        assertFalse(c.waiting());
    }

    @Test
    public void oneWordIsOneQuestion() {
        QuizFlow.Plan p = plan();
        serendipity(p, TODAY);
        ScriptedConversation c = new ScriptedConversation();
        QuizFlow.round(c, p);
        assertEquals("Okay, one question. What does 'serendipity' mean?", c.last());
        c.user("no idea");
        assertTrue(c.last(), c.last().endsWith("You got 0 out of 1. Keep practising, you'll get there. Overall, 0 out of 1 right."));
    }

    // ------------------------------------------------------------------ progress

    @Test
    public void statsAndList() {
        QuizFlow.Plan p = plan();
        ScriptedConversation c = new ScriptedConversation();
        QuizFlow.stats(c, p);
        assertEquals("You haven't learned any words with me yet. Say 'word of the day' to start!", c.last());

        p.book.remember("frugal", "careful not to waste money", "", TODAY - 10);
        p.book.remember("candid", "honest and direct", "", TODAY - 1);
        QuizFlow.stats(c, p);
        assertEquals("You've learned 2 words with me, 1 this week. The latest is 'candid'. Say 'quiz me on my words' to test yourself.",
                c.last());
        p.book.record(p.book.find("candid"), true, TODAY);
        p.book.record(p.book.find("frugal"), false, TODAY);
        QuizFlow.stats(c, p);
        assertTrue(c.last(), c.last().endsWith("Your quiz score is 1 out of 2, that's 50 percent."));

        QuizFlow.list(c, p);
        assertEquals("Your recent words: candid and frugal.", c.last());
    }

    @Test
    public void teachNeverRepeatsALearnedWord() {
        QuizFlow.Plan p = plan();
        ScriptedConversation c = new ScriptedConversation();
        QuizFlow.teach(c, p);
        QuizFlow.teach(c, p);
        assertEquals(2, p.book.learned());
    }

    /** Answers the pending question about '<word>' right (its meaning) or wrong; returns the word. */
    private static String answer(ScriptedConversation c, QuizFlow.Plan p, boolean right) {
        Matcher m = Pattern.compile("[Ww]hat does '([^']+)' mean\\?$").matcher(c.last());
        assertTrue(c.last(), m.find());
        WordBook.Entry e = p.book.find(m.group(1));
        assertNotNull(e);
        assertTrue(c.user(right ? e.meaning : "a kind of vegetable"));
        return e.word;
    }

    /** A scripted user for pure-JVM conversation tests (no Context): records what Jarvis says. */
    static final class ScriptedConversation implements Conversation {
        private static final Pattern YES = TextMatcher.keywords("yes", "yeah", "yep", "ok", "okay", "sure", "go ahead", "ஆம்", "சரி");
        private static final Pattern NO = TextMatcher.keywords("no", "nope", "cancel", "don't", "dont", "வேண்டாம்", "இல்லை");

        final List<String> said = new ArrayList<>();
        boolean ended;
        private Reply pending;
        private String original;

        boolean user(String text) {
            original = text;
            Reply p = pending;
            pending = null;
            return p != null && p.handle(text);
        }

        String last() {
            return said.isEmpty() ? "" : said.get(said.size() - 1);
        }

        boolean waiting() {
            return pending != null;
        }

        @Override public Context context() { return null; }
        @Override public boolean tamil() { return false; }
        @Override public String t(String tamil, String english) { return english; }
        @Override public void reply(String text) { said.add(text); }

        @Override
        public void say(String text, boolean keepConversation, Runnable after) {
            said.add(text);
            ended = !keepConversation;
            if (after != null) after.run();
        }

        @Override
        public void progress(String text, Runnable afterSpoken) {
            said.add(text);
            if (afterSpoken != null) afterSpoken.run();
        }

        @Override
        public void ask(String question, Reply handler) {
            said.add(question);
            pending = handler;
        }

        @Override public void launchAndEnd(boolean launched, String message) { said.add(message); }
        @Override public String original() { return original; }
        @Override public boolean isYes(String reply) { return !TextMatcher.contains(reply, NO) && TextMatcher.contains(reply, YES); }
        @Override public boolean isNo(String reply) { return TextMatcher.contains(reply, NO); }
    }
}
