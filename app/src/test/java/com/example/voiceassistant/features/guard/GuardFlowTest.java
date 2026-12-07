package com.example.voiceassistant.features.guard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.friend.Crisis;
import com.example.voiceassistant.features.friend.FriendFeature;
import com.example.voiceassistant.features.friend.Phone;
import com.example.voiceassistant.utils.SpeechProcessor;

import org.junit.After;
import org.junit.Test;

/**
 * Batch 12 wave-A review fixes in the safety flows: the safety-reply mark covers the replies said later from a pending
 * question (the crisis reply after a check-in "yes", the dialer lines), so "speak simply" never cuts the dialer question;
 * heavy words in answer to the check-in escalate instead of repeating it; a scam with the secret read out gets the scam
 * advice; "what left my phone" and the dialer lines know about the lock screen; Tamil numbers are said digit by digit.
 */
public class GuardFlowTest {
    @After
    public void unlock() {
        SafetyDial.setLockedForTest(null);
    }

    private static MarkedConversation conv() {
        return new MarkedConversation(new Phone().ctx);
    }

    @Test
    public void crisisReplyAfterACheckInYesIsASafetyReplyAndKeepsTheDialerQuestionInSimpleMode() {
        MarkedConversation c = conv();
        FriendFeature.safetyEntry(c, "i hate my life", Crisis.Grade.CHECK_IN);
        assertTrue(c.last(), c.last().contains("thoughts of hurting yourself"));
        assertTrue("asked by a safety flow", c.pendingIsSafety);
        // The plain pending dispatch (no router call around it), as in the review's failure scenario.
        assertTrue(c.user("yes"));
        String reply = c.last();
        assertTrue(reply, reply.contains("1 4 4 1 6") && reply.endsWith("on the dialer for you?"));
        assertTrue("said as a safety reply", c.lastMarked());
        assertTrue("its yes/no goes back to the safety flow", c.pendingIsSafety);
        // What SpeechProcessor.speak then does with it in "speak simply" mode:
        assertEquals(reply, SpeechProcessor.shapeReply(reply, c.lastMarked(), true, false, s -> s));
        // and the dialer line after "yes"
        c.user("yes");
        assertTrue(c.last(), c.last().contains("dialer"));
        assertTrue(c.lastMarked());
    }

    @Test
    public void heavyWordsInAnswerToTheCheckInEscalateInsteadOfRepeatingIt() {
        String[] heavy = {"i'm just a burden", "nobody would miss me", "i hate my life", "i feel hopeless"};
        for (String h : heavy) {
            MarkedConversation c = conv();
            FriendFeature.safetyEntry(c, "nobody would miss me", Crisis.Grade.CHECK_IN);
            String question = c.last();
            assertTrue(c.userThroughSafety(h));
            assertNotEquals(h, question, c.last());
            assertTrue(h + " -> " + c.last(), c.last().contains("1 4 4 1 6"));
        }
    }

    @Test
    public void afterTheCrisisReplyMoreHeavyWordsStayInsteadOfReplayingTheWholeSpeech() {
        MarkedConversation c = conv();
        FriendFeature.safetyEntry(c, "i want to die", Crisis.Grade.CLEAR);
        String first = c.last();
        assertTrue(c.userThroughSafety("no, i just want to die"));
        assertNotEquals(first, c.last());
        assertTrue(c.last(), c.last().contains("here"));
    }

    @Test
    public void aSafetyQuestionThatDoesNotTakeTheWordsStillLetsTheSafetySetRun() {
        MarkedConversation c = conv();
        FriendFeature.safetyEntry(c, "this will kill me", Crisis.Grade.CHECK_IN);
        // a command is not an answer; ordinary words fall through to the normal router
        assertFalse(c.userThroughSafety("set an alarm for 6 am"));
        FriendFeature.safetyEntry(c, "this will kill me", Crisis.Grade.CHECK_IN);
        assertTrue(c.userThroughSafety("what is the emergency number"));
    }

    @Test
    public void aScamWithTheSecretReadOutGetsTheScamAdvice() {
        MarkedConversation c = conv();
        assertTrue(SafetyRouter.secretScam(c, "the bank guy is asking for the otp 482913, should i give it", null));
        assertTrue(c.last(), c.last().contains("1 9 3 0") && c.last().contains("didn't keep") && c.last().endsWith("?"));
        assertFalse("the digits are never repeated", c.last().contains("482913"));
        assertTrue(c.pendingIsSafety);
        assertTrue(SafetyRouter.secretScam(conv(), "someone asked my cvv 123", "someone asked my cvv 123"));
        assertFalse("a plain secret is only refused", SafetyRouter.secretScam(conv(), "my cvv is 123", "my cvv is 123"));
    }

    @Test
    public void whatLeftMyPhoneWaitsForUnlock() {
        MarkedConversation c = conv();
        SafetyDial.setLockedForTest(true);
        assertTrue(SafetyRouter.route(c, "what left my phone", "what left my phone"));
        assertTrue(c.last(), c.last().toLowerCase().contains("unlock"));
        assertFalse(c.last().contains("request"));
        SafetyDial.setLockedForTest(false);
        assertTrue(SafetyRouter.route(c, "what left my phone", "what left my phone"));
        assertFalse(c.last().toLowerCase().contains("unlock"));
    }

    @Test
    public void dialerLinesOnALockedPhoneDoNotSayPressTheGreenButton() {
        MarkedConversation c = conv();
        SafetyDial.setLockedForTest(true);
        assertTrue(SafetyRouter.route(c, "what is the emergency number", "what is the emergency number"));
        c.user("yes");
        assertTrue(c.last(), c.last().contains("Emergency call") && c.last().contains("1 1 2"));
        assertFalse(c.last(), c.last().contains("is ready on the dialer"));
        assertTrue(c.lastMarked());

        MarkedConversation d = conv();
        FriendFeature.safetyEntry(d, "i want to die", Crisis.Grade.CLEAR);
        d.user("yes");
        assertTrue(d.last(), d.last().contains("locked") && d.last().contains("1 4 4 1 6"));
        assertFalse(d.last(), d.last().contains("is ready on the dialer"));
    }

    @Test
    public void tamilSafetyLinesSayNumbersDigitByDigit() {
        MarkedConversation c = tamil();
        assertTrue(SafetyRouter.route(c, "what is the emergency number", "what is the emergency number"));
        assertFalse(c.last(), c.last().matches(".*\\d\\d.*"));
        c.user("ஆம்");
        assertFalse(c.last(), c.last().matches(".*\\d\\d.*"));
        MarkedConversation d = tamil();
        FriendFeature.safetyEntry(d, "i want to die today", Crisis.Grade.CLEAR);
        assertFalse(d.last(), d.last().matches(".*\\d\\d.*"));
        d.user("ஆம்");
        assertFalse(d.last(), d.last().matches(".*\\d\\d.*"));
        MarkedConversation e = tamil();
        assertTrue(SafetyRouter.route(e, "should i give my otp", "should i give my otp"));
        assertFalse(e.last(), e.last().matches(".*\\d\\d.*"));
    }

    private static MarkedConversation tamil() {
        MarkedConversation c = conv();
        c.tamil = true;
        return c;
    }
}
