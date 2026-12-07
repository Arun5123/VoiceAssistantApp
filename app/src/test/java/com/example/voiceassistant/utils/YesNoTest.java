package com.example.voiceassistant.utils;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

/** Answers to Jarvis's questions, said the many ways people say them. */
@RunWith(RobolectricTestRunner.class)
public class YesNoTest {
    private SpeechProcessor p;

    @Before
    public void setUp() {
        com.google.mlkit.common.sdkinternal.MlKitContext.initializeIfNeeded(RuntimeEnvironment.getApplication());
        p = new SpeechProcessor(RuntimeEnvironment.getApplication(), new SpeechProcessor.Listener() {
            @Override public void onSpeakingStarted() {}
            @Override public void onTurnFinished(boolean keepConversation) {}
        });
    }

    @Test
    public void manyWaysOfSayingYes() {
        p.ask("Your message to Ravi reads: I'm on my way. Shall I send it?", r -> true);
        for (String yes : new String[]{"yes", "yeah okay", "send it", "send", "ok send it", "sure", "please do",
                "of course", "go ahead", "yes please", "sounds good", "சரி அனுப்பு"}) {
            assertTrue(yes, p.isYes(yes));
        }
        for (String no : new String[]{"no", "don't send it", "not now", "later", "nah", "cancel", "leave it", "வேண்டாம்"}) {
            assertFalse(no, p.isYes(no));
            assertTrue(no, p.isNo(no));
        }
    }

    @Test
    public void theQuestionsOwnVerbMeansYes() {
        p.ask("Shall I add \"Doctor appointment\" on Friday 18 December at 10:00 AM to your calendar?", r -> true);
        assertTrue(p.isYes("add it"));
        p.ask("Ravi sent you a voice message. Shall I play it?", r -> true);
        assertTrue(p.isYes("play it"));
        assertFalse(p.isYes("add it"));
        p.ask("Pay 200 rupees to Ravi?", r -> true);
        assertTrue(p.isYes("pay"));
    }

    @Test
    public void knowsWhenAShortAnswerIsExpected() {
        p.ask("Your message to Ravi reads: hi. Shall I send it? You can also say rephrase, or change it.", r -> true);
        assertTrue(p.expectsShortAnswer());
        assertTrue(p.isQuickAnswer("yes"));
        assertTrue(p.isQuickAnswer("send it"));
        assertTrue(p.isQuickAnswer("no"));
        assertFalse(p.isQuickAnswer("make it polite"));
        assertFalse(p.isQuickAnswer("no make it more polite please"));
        p.ask("What's the message for Ravi?", r -> true);
        assertFalse(p.expectsShortAnswer()); // dictation keeps the long pause
    }

    @Test
    public void notificationOfferAcceptsNeededAndNotNeeded() {
        p.ask("Notification from WhatsApp. Shall I read it?", r -> true);
        for (String yes : new String[]{"needed", "need it", "i need it", "venum", "வேணும்", "வேண்டும்"}) {
            assertTrue(yes, p.isYes(yes));
            assertFalse(yes, p.isNo(yes));
            assertTrue(yes, ConversationState.isYesOrNo(yes));
        }
        for (String no : new String[]{"not needed", "not now", "no need", "venam", "vendam", "வேண்டாம்", "leave it"}) {
            assertFalse(no, p.isYes(no));
            assertTrue(no, p.isNo(no));
            assertTrue(no, ConversationState.isYesOrNo(no));
        }
        ConversationState cs = ConversationState.forTests(() -> 1_000_000L);
        cs.prepare(ConversationState.Spec.offer("notification"));
        cs.open(new Object(), "Shall I read it?");
        assertTrue("offer keeps 'needed'",
                cs.decide("needed", null, x -> false) == ConversationState.Gate.OWNER);
        cs.prepare(ConversationState.Spec.offer("notification"));
        cs.open(new Object(), "Shall I read it?");
        assertTrue("offer keeps 'not needed'",
                cs.decide("not needed", null, x -> false) == ConversationState.Gate.OWNER);
    }
}
