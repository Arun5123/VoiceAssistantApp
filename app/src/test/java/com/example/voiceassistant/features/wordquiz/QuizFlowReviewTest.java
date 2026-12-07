package com.example.voiceassistant.features.wordquiz;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.wordquiz.QuizFlowTest.ScriptedConversation;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

/** Reviewer's conversation checks: declining, "what?", answers that look like "stop", a slow model, the evening window. */
public class QuizFlowReviewTest {
    private static final long TODAY = 20_000;

    private static QuizFlow.Plan plan() {
        QuizFlow.Plan p = new QuizFlow.Plan();
        p.today = TODAY;
        p.random = new Random(3);
        return p;
    }

    private static WordBook.Entry candid(QuizFlow.Plan p) {
        return p.book.remember("candid", "honest and direct", "வெளிப்படையான", TODAY - 1);
    }

    @Test
    public void notNowAtTheEveningEndsKindlyWithoutAWrongMark() {
        for (String reply : new String[]{"not now", "no", "maybe later", "i'm busy"}) {
            QuizFlow.Plan p = plan();
            ScriptedConversation c = new ScriptedConversation();
            QuizFlow.evening(c, p, candid(p));
            assertEquals("Quick quiz! Yesterday's word was 'candid'. What does it mean?", c.last());
            assertTrue(reply, c.user(reply));
            assertEquals(reply, "Okay, we'll do it another time.", c.last());
            assertTrue(c.ended);
            assertEquals(reply, 0, p.book.asked);
        }
    }

    @Test
    public void whatAsksTheQuestionAgainOnce() {
        QuizFlow.Plan p = plan();
        ScriptedConversation c = new ScriptedConversation();
        QuizFlow.evening(c, p, candid(p));
        assertTrue(c.user("what"));
        assertEquals("The word is 'candid'. What does it mean?", c.last());
        assertEquals(0, p.book.asked);
        assertTrue(c.user("honest"));
        assertTrue(c.last(), c.last().contains("'candid' means honest and direct."));
        assertEquals(1, p.book.right);
    }

    @Test
    public void aSecondOkayIsJudgedNotAskedForever() {
        QuizFlow.Plan p = plan();
        ScriptedConversation c = new ScriptedConversation();
        QuizFlow.evening(c, p, candid(p));
        c.user("okay");
        assertEquals("The word is 'candid'. What does it mean?", c.last());
        c.user("okay");
        assertTrue(c.last(), c.last().startsWith("Not quite."));
        assertEquals(1, p.book.asked);
    }

    @Test
    public void enoughIsAnAnswerForAdequateNotAStop() {
        QuizFlow.Plan p = plan();
        WordBook.Entry e = p.book.remember("adequate", "enough for a purpose", "போதுமான", TODAY - 1);
        ScriptedConversation c = new ScriptedConversation();
        QuizFlow.evening(c, p, e);
        assertTrue(c.user("enough"));
        assertTrue(c.last(), c.last().endsWith("Want a new word for tomorrow?"));
        assertEquals(1, p.book.right);
    }

    @Test
    public void noMidRoundGivesTheScoreSoFar() {
        QuizFlow.Plan p = plan();
        p.book.remember("frugal", "careful not to waste money", "", TODAY - 3);
        candid(p);
        ScriptedConversation c = new ScriptedConversation();
        QuizFlow.round(c, p);
        String first = c.last().contains("'candid'") ? "honest and direct" : "careful with money";
        assertTrue(c.user(first));
        assertTrue(c.user("stop the word quiz"));
        assertEquals("Okay, stopping here. You got 1 out of 1.", c.last());
        assertFalse(c.waiting());
    }

    @Test
    public void aLateModelAnswerAfterTheTimeoutIsIgnored() {
        QuizFlow.Plan p = plan();
        List<Consumer<Boolean>> callbacks = new ArrayList<>();
        p.ai = (word, meaning, answer, done) -> callbacks.add(done);
        ScriptedConversation c = new ScriptedConversation();
        QuizFlow.evening(c, p, candid(p));
        c.user("a kind of camera");
        assertEquals("Hmm, let me think about that.", c.last());
        callbacks.get(0).accept(null); // the time-out
        assertTrue(c.last(), c.last().startsWith("Not quite."));
        int said = c.said.size();
        callbacks.get(0).accept(true); // the model, too late
        assertEquals(said, c.said.size());
        assertEquals(1, p.book.asked);
        assertEquals(0, p.book.right);
    }

    @Test
    public void tamilDeclineFromTheOriginalSpeech() {
        QuizFlow.Plan p = plan();
        ScriptedConversation c = new ScriptedConversation();
        QuizFlow.evening(c, p, candid(p));
        assertTrue(c.user("வேண்டாம்"));
        assertEquals("Okay, we'll do it another time.", c.last());
        assertEquals(0, p.book.asked);
    }

    @Test
    public void eveningWindowAndRetries() {
        assertFalse(WordQuiz.inEvening(at(18, 59)));
        assertTrue(WordQuiz.inEvening(at(19, 0)));
        assertTrue(WordQuiz.inEvening(at(20, 50)));
        assertFalse(WordQuiz.inEvening(at(21, 0)));
        assertFalse(WordQuiz.inEvening(at(2, 0)));
        assertTrue(WordQuiz.beforeLastRetry(at(20, 29)));
        assertFalse(WordQuiz.beforeLastRetry(at(20, 30)));
    }

    private static Calendar at(int hour, int minute) {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, hour);
        c.set(Calendar.MINUTE, minute);
        return c;
    }
}
