package com.example.voiceassistant.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Batch 12, decisions 5 and 6: the claim, the gate, expiry, clears and the spoken-yes permit, on a fake clock. Pure. */
public class ConversationStateTest {
    private long now = 1_000_000L;
    private final ConversationState s = ConversationState.forTests(() -> now);
    private final Object handler = new Object();

    private ConversationState.Claim open(ConversationState.Spec spec) {
        s.prepare(spec);
        return s.open(handler, "question?");
    }

    @Test
    public void globalCommandsClearAnyPortedClaim() {
        for (String w : new String[]{"what time is it", "what's the date today", "who are you", "மணி என்ன", "time enna", "nee yaaru"}) {
            open(ConversationState.Spec.freeText("friend.chat", ConversationState.CHAT_MS));
            assertEquals(w, ConversationState.Gate.RELEASE, s.decide(w, w, x -> false));
            assertNull(s.active());
        }
        for (String w : new String[]{"stop", "cancel", "that's enough", "never mind", "ok stop it", "போதும்", "podhum", "நிறுத்து"}) {
            open(ConversationState.Spec.freeText("joke", ConversationState.GAME_MS));
            assertEquals(w, ConversationState.Gate.STOP, s.decide(w, w, x -> false));
            assertNull(s.active());
        }
    }

    @Test
    public void legacyAsksKeepTheOldPath() {
        s.open(handler, "When should I remind you?");
        assertEquals(ConversationState.Gate.NONE, s.decide("what time is it", null, x -> true));
        s.setPorted("joke", false);
        open(ConversationState.Spec.freeText("joke", 1000));
        assertEquals("flag off: old path", ConversationState.Gate.NONE, s.decide("stop", null, x -> true));
    }

    @Test
    public void anotherFeaturesCommandLeavesButAnAnswerStays() {
        open(ConversationState.Spec.freeText("games.riddle", 60_000).leaves(w -> w.startsWith("turn on")));
        assertEquals(ConversationState.Gate.OWNER, s.decide("a towel", null, x -> true));
        assertEquals(ConversationState.Gate.RELEASE, s.decide("turn on the torch", null, x -> false));
    }

    @Test
    public void offersEndOnATopicChangeAndAfterThirtySeconds() {
        open(ConversationState.Spec.offer("offer.more"));
        assertEquals(ConversationState.Gate.OWNER, s.decide("yes", null, x -> false));
        assertEquals(ConversationState.Gate.RELEASE, s.decide("what is pe ratio", null, x -> false));
        assertEquals(ConversationState.Reason.TOPIC_CHANGE, s.lastClear());
        open(ConversationState.Spec.offer("offer.more"));
        now += 31_000;
        assertEquals(ConversationState.Gate.EXPIRED, s.decide("yes", null, x -> false));
    }

    @Test
    public void expiryCountsFromTheEndOfTheQuestion() {
        open(ConversationState.Spec.confirm("message"));
        now += 15_000; // a long read-back
        s.questionSpoken();
        now += 15_000;
        assertEquals(ConversationState.Gate.OWNER, s.decide("yes", null, x -> false));
    }

    @Test
    public void permitOnlyForALiveFreshYesToALiveConfirmClaim() {
        ConversationState.Claim c = open(ConversationState.Spec.confirm("message"));
        final ConversationState.Permit[] got = new ConversationState.Permit[1];
        s.deliver(c, "yes", () -> { got[0] = s.permit("message"); return true; });
        assertNotNull(got[0]);
        assertTrue(got[0].use());
        assertFalse("single use", got[0].use());

        for (ConversationState.Source src : new ConversationState.Source[]{ConversationState.Source.REPLAYED, ConversationState.Source.QUEUED,
                ConversationState.Source.UNLOCK_RESUMED, ConversationState.Source.DID_YOU_MEAN, ConversationState.Source.TAUGHT}) {
            ConversationState.Claim c2 = open(ConversationState.Spec.confirm("message"));
            s.withSource(src, () -> s.deliver(c2, "yes", () -> { got[0] = s.permit("message"); return true; }));
            assertNull(src.toString(), got[0]);
        }
        // not a yes, someone else's claim, a plain yes/no question, expired
        ConversationState.Claim c3 = open(ConversationState.Spec.confirm("message"));
        s.deliver(c3, "make it polite", () -> { got[0] = s.permit("message"); return true; });
        assertNull(got[0]);
        ConversationState.Claim c4 = open(ConversationState.Spec.confirm("call"));
        s.deliver(c4, "yes", () -> { got[0] = s.permit("message"); return true; });
        assertNull(got[0]);
        ConversationState.Claim c5 = open(ConversationState.Spec.yesNo("understand.didyoumean"));
        s.deliver(c5, "yes", () -> { got[0] = s.permit("understand.didyoumean"); return true; });
        assertNull(got[0]);
        ConversationState.Claim c6 = open(ConversationState.Spec.confirm("message"));
        now += 21_000;
        s.deliver(c6, "yes", () -> { got[0] = s.permit("message"); return true; });
        assertNull("expired", got[0]);
        assertNull("no delivery at all", s.permit("message"));
    }

    @Test
    public void stopLockCallExpiryAndANewUtteranceRevokeAPermit() {
        for (ConversationState.Reason why : new ConversationState.Reason[]{ConversationState.Reason.GLOBAL_EXIT, ConversationState.Reason.LOCK,
                ConversationState.Reason.CALL, ConversationState.Reason.EXPIRED, ConversationState.Reason.APP_SWITCH}) {
            ConversationState.Claim c = open(ConversationState.Spec.confirm("call"));
            final ConversationState.Permit[] got = new ConversationState.Permit[1];
            s.deliver(c, "call him", () -> { got[0] = s.permit("call"); return true; });
            assertNotNull(got[0]);
            s.clear(why);
            assertFalse(why.toString(), got[0].use());
        }
        ConversationState.Claim c = open(ConversationState.Spec.confirm("call"));
        final ConversationState.Permit[] got = new ConversationState.Permit[1];
        s.deliver(c, "yes", () -> { got[0] = s.permit("call"); return true; });
        s.disarm(); // SpeechProcessor.processCommand does this for every new utterance
        assertFalse(got[0].use());
        ConversationState.Claim c2 = open(ConversationState.Spec.confirm("call"));
        s.deliver(c2, "yes", () -> { got[0] = s.permit("call"); return true; });
        now += 31_000;
        assertFalse("too old", got[0].use());
    }

    @Test
    public void freshYesInEnglishTamilAndTanglish() {
        for (String y : new String[]{"yes", "ok send it", "yes please", "call him", "go ahead", "சரி அனுப்பு", "ஆமா", "aama anuppu", "sari",
                "send the original", "yes send it to ravi"}) {
            assertTrue(y, ConversationState.isFreshYes(y, null));
        }
        for (String n : new String[]{"no", "don't send it", "not yet", "wait", "வேண்டாம்", "venam", "call amma instead", "yes but not now",
                "send a message to amma saying i am coming home", "what time is it", ""}) {
            assertFalse(n, ConversationState.isFreshYes(n, null));
        }
    }

    @Test
    public void standingPermitOnlyForALiveRequest() {
        assertNotNull(s.standing("call"));
        s.withSource(ConversationState.Source.UNLOCK_RESUMED, () -> assertNull(s.standing("call")));
        s.withSource(ConversationState.Source.DID_YOU_MEAN, () -> assertNull(s.standing("call")));
    }

    @Test
    public void readBackSaysAmountsInWords() {
        assertEquals(" That is one thousand five hundred rupees.", ReadBack.amountsNote("sent ₹1,500 for rent", false));
        assertEquals(" That is fifteen thousand rupees.", ReadBack.amountsNote("I paid 15000 rupees", false));
        assertTrue(ReadBack.amountsNote("Rs 1500", true).contains("ரூபாய்"));
        assertEquals("", ReadBack.amountsNote("I am coming at 6", false));
    }
}
