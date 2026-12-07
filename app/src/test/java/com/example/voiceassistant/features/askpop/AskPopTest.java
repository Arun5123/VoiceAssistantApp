package com.example.voiceassistant.features.askpop;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.utils.ConversationState;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class AskPopTest {
    private static final long T0 = 1_000_000_000L;

    private static AskPop.Question confirm(long expires) {
        return new AskPop.Question("q1", "sms", "Send Amma: I am late. Say yes to send.", Arrays.asList("Yes", "No"), false, true,
                "Text to Amma: I am late", expires);
    }

    // ---- mapping

    @Test
    public void yesNoGetsYesAndNo() {
        AskPop.Question q = QuestionMapper.forClaim("a", "o", ConversationState.Kind.YES_NO, false, "Shall I read it?", null, T0);
        assertEquals(Arrays.asList("Yes", "No"), q.options);
        assertFalse(q.freeText);
        assertFalse(q.outsideEffect);
        assertEquals("", q.readBack);
    }

    @Test
    public void confirmKeepsReadBackAndShortExpiry() {
        AskPop.Question q = QuestionMapper.forClaim("a", "sms", ConversationState.Kind.YES_NO, true, "Send Amma: hi?", "Text to Amma: hi", T0);
        assertTrue(q.outsideEffect);
        assertEquals("Text to Amma: hi", q.readBack);
        assertEquals(T0 + AskRules.OUTSIDE_TTL_MS, q.expiresAt);
    }

    @Test
    public void confirmWithoutReadBackUsesTheQuestion() {
        AskPop.Question q = QuestionMapper.forClaim("a", "sms", ConversationState.Kind.YES_NO, true, "Call Ravi?", "", T0);
        assertEquals("Call Ravi?", q.readBack);
    }

    @Test
    public void choiceOptionsComeFromTheQuestion() {
        AskPop.Question q = QuestionMapper.forClaim("a", "o", ConversationState.Kind.CHOICE, false,
                "I found two. Which one, Ravi Kumar or Ravi Singh?", null, T0);
        assertEquals(Arrays.asList("Ravi Kumar", "Ravi Singh"), q.options);
        assertFalse(q.freeText);
    }

    @Test
    public void threeChoicesWithCommas() {
        List<String> o = QuestionMapper.choices("That was 98765 43210. Save it, block it, or skip?");
        assertEquals(Arrays.asList("Save it", "Block it", "Skip"), o);
    }

    @Test
    public void choiceWithoutListFallsBackToTextBox() {
        AskPop.Question q = QuestionMapper.forClaim("a", "o", ConversationState.Kind.CHOICE, false, "Which one did you mean?", null, T0);
        assertTrue(q.freeText);
        assertTrue(q.options.isEmpty());
    }

    @Test
    public void freeTextGetsTextBoxAndNoneGetsNothing() {
        assertTrue(QuestionMapper.forClaim("a", "o", ConversationState.Kind.FREE_TEXT, false, "What should I note?", null, T0).freeText);
        assertNull(QuestionMapper.forClaim("a", "o", ConversationState.Kind.NONE, false, "Hmm?", null, T0));
        assertNull(QuestionMapper.forClaim("a", "o", ConversationState.Kind.YES_NO, false, "  ", null, T0));
    }

    // ---- expiry and staleness

    @Test
    public void expiryIsClamped() {
        assertEquals(T0 + AskRules.OUTSIDE_TTL_MS, AskRules.clampExpiry(true, T0 + 5 * AskRules.GENERAL_TTL_MS, T0));
        assertEquals(T0 + 1000, AskRules.clampExpiry(true, T0 + 1000, T0));
        assertEquals(T0 + AskRules.GENERAL_TTL_MS, AskRules.clampExpiry(false, 0, T0));
    }

    @Test
    public void tapWithinTenMinutesCounts() {
        AskPop.Question q = confirm(T0 + AskRules.OUTSIDE_TTL_MS);
        assertEquals(AskRules.Verdict.ALLOW, AskRules.check(q, AskRules.Status.OPEN, T0 + 9 * 60_000L, false, "Yes"));
    }

    @Test
    public void tapAfterTenMinutesIsOld() {
        AskPop.Question q = confirm(T0 + AskRules.OUTSIDE_TTL_MS);
        AskRules.Verdict v = AskRules.check(q, AskRules.Status.OPEN, T0 + AskRules.OUTSIDE_TTL_MS + 1, false, "Yes");
        assertEquals(AskRules.Verdict.STALE, v);
        assertTrue(AskRules.message(v, false).contains("ask me again"));
    }

    // ---- outside effect rules

    @Test
    public void confirmDoesNotWorkWhileLocked() {
        assertEquals(AskRules.Verdict.LOCKED, AskRules.check(confirm(T0 + 1000), AskRules.Status.OPEN, T0, true, "Yes"));
    }

    @Test
    public void lockedIsFineForAPlainQuestion() {
        AskPop.Question q = QuestionMapper.forClaim("a", "o", ConversationState.Kind.YES_NO, false, "Read it?", null, T0);
        assertEquals(AskRules.Verdict.ALLOW, AskRules.check(q, AskRules.Status.OPEN, T0, true, "No"));
    }

    @Test
    public void confirmTakesOnlyItsOwnButtons() {
        AskPop.Question q = confirm(T0 + 1000);
        assertEquals(AskRules.Verdict.INVALID, AskRules.check(q, AskRules.Status.OPEN, T0, false, "send it to Ravi instead"));
        assertEquals(AskRules.Verdict.EMPTY, AskRules.check(q, AskRules.Status.OPEN, T0, false, "  "));
    }

    @Test
    public void confirmNeverAcceptsFreeWordsEvenIfFlagged() {
        AskPop.Question q = new AskPop.Question("q", "o", "Pay?", Arrays.asList("Yes", "No"), true, true, "Pay 500", T0 + 1000);
        assertEquals(AskRules.Verdict.INVALID, AskRules.check(q, AskRules.Status.OPEN, T0, false, "pay 5000"));
    }

    @Test
    public void freeTextQuestionTakesWords() {
        AskPop.Question q = QuestionMapper.forClaim("a", "o", ConversationState.Kind.FREE_TEXT, false, "Name?", null, T0);
        assertEquals(AskRules.Verdict.ALLOW, AskRules.check(q, AskRules.Status.OPEN, T0, false, "Ravi"));
    }

    @Test
    public void answeredAndReplacedQuestionsDoNothing() {
        AskPop.Question q = confirm(T0 + 1000);
        assertEquals(AskRules.Verdict.ANSWERED, AskRules.check(q, AskRules.Status.ANSWERED, T0, false, "Yes"));
        assertEquals(AskRules.Verdict.REPLACED, AskRules.check(q, AskRules.Status.SUPERSEDED, T0, false, "Yes"));
        assertEquals(AskRules.Verdict.STALE, AskRules.check(null, AskRules.Status.OPEN, T0, false, "Yes"));
    }

    @Test
    public void staleBeatsReplaced() {
        assertEquals(AskRules.Verdict.STALE, AskRules.check(confirm(T0 - 1), AskRules.Status.SUPERSEDED, T0, false, "Yes"));
    }

    // ---- spoken form

    @Test
    public void tapBecomesTheSpokenWords() {
        assertEquals("yes", AskRules.spokenForm("Yes"));
        assertEquals("yes", AskRules.spokenForm("Yes, send it"));
        assertEquals("no", AskRules.spokenForm("No"));
        assertEquals("ravi kumar", AskRules.spokenForm("Ravi Kumar"));
        assertTrue(ConversationState.isFreshYes(AskRules.spokenForm("Yes"), "Send?"));
        assertEquals(1, AskRules.optionIndex(Arrays.asList("Yes", "No"), " no "));
        assertEquals(-1, AskRules.optionIndex(Collections.<String>emptyList(), "no"));
    }

    // ---- book

    @Test
    public void oneNotificationPerQuestion() {
        AskBook b = new AskBook();
        assertTrue(b.firstPost("q1"));
        assertFalse(b.firstPost("q1"));
        b.markAnswered("q2");
        assertFalse(b.firstPost("q2"));
    }

    @Test
    public void newerQuestionReplacesOlderInTheSlot() {
        AskBook b = new AskBook();
        assertNull(b.supersede("core", "q1"));
        assertEquals("q1", b.supersede("core", "q2"));
        assertEquals(AskRules.Status.SUPERSEDED, b.status("q1"));
        assertEquals(AskRules.Status.OPEN, b.status("q2"));
        assertNull(b.supersede("callfollow:1", "c1"));
        assertEquals(AskRules.Status.OPEN, b.status("q2"));
        b.markAnswered("q2");
        assertEquals(AskRules.Status.ANSWERED, b.status("q2"));
    }

    @Test
    public void titleIsShortened() {
        String t = AskLines.notificationTitle("This is a very long question that goes on and on and on and on and on and on forever?", false);
        assertTrue(t.startsWith("Jarvis asked: "));
        assertTrue(t.length() < 90);
        assertNotNull(AskLines.notificationTitle(null, true));
    }
}
