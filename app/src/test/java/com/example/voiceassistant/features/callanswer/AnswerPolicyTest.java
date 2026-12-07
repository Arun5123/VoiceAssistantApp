package com.example.voiceassistant.features.callanswer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AnswerPolicyTest {
    private static AnswerPolicy.Input in(AnswerWho who) {
        AnswerPolicy.Input i = new AnswerPolicy.Input();
        i.config = new AnswerConfig(true, who, 20);
        return i;
    }

    @Test
    public void defaultsAreOffUnknownOnlyTwentySeconds() {
        AnswerConfig d = AnswerConfig.defaults();
        assertFalse(d.enabled);
        assertEquals(AnswerWho.UNKNOWN_ONLY, d.who);
        assertEquals(20, d.delaySec);
    }

    @Test
    public void delayIsClampedBetweenEightAndForty() {
        assertEquals(8, AnswerConfig.clamp(3));
        assertEquals(40, AnswerConfig.clamp(90));
        assertEquals(15, AnswerConfig.clamp(15));
        assertEquals(20, AnswerConfig.clamp(0));
    }

    @Test
    public void offNeverAnswers() {
        AnswerPolicy.Input i = in(AnswerWho.EVERYONE);
        i.config = i.config.withEnabled(false);
        assertEquals(AnswerPolicy.Reason.OFF, AnswerPolicy.decide(i).reason);
    }

    @Test
    public void unknownOnlySkipsContacts() {
        AnswerPolicy.Input i = in(AnswerWho.UNKNOWN_ONLY);
        assertTrue(AnswerPolicy.decide(i).answer);
        i.isContact = true;
        assertEquals(AnswerPolicy.Reason.CONTACT, AnswerPolicy.decide(i).reason);
    }

    @Test
    public void exceptFavouritesAnswersOrdinaryContactsOnly() {
        AnswerPolicy.Input i = in(AnswerWho.EXCEPT_FAVOURITES);
        i.isContact = true;
        assertTrue(AnswerPolicy.decide(i).answer);
        i.isFavourite = true;
        assertEquals(AnswerPolicy.Reason.FAVOURITE, AnswerPolicy.decide(i).reason);
    }

    @Test
    public void everyoneAnswersFavouritesToo() {
        AnswerPolicy.Input i = in(AnswerWho.EVERYONE);
        i.isContact = true;
        i.isFavourite = true;
        assertTrue(AnswerPolicy.decide(i).answer);
    }

    @Test
    public void autoDeclineAndFocusWinOverEveryone() {
        AnswerPolicy.Input i = in(AnswerWho.EVERYONE);
        i.autoDeclineOn = true;
        assertEquals(AnswerPolicy.Reason.AUTO_DECLINE, AnswerPolicy.decide(i).reason);
        i.autoDeclineOn = false;
        i.focusOn = true;
        assertEquals(AnswerPolicy.Reason.FOCUS, AnswerPolicy.decide(i).reason);
    }

    @Test
    public void ownerAnsweredOrCallEndedMeansNotRinging() {
        AnswerPolicy.Input i = in(AnswerWho.EVERYONE);
        i.stillRinging = false;
        assertEquals(AnswerPolicy.Reason.NOT_RINGING, AnswerPolicy.decide(i).reason);
    }

    @Test
    public void anotherCallAndActiveUseSkip() {
        AnswerPolicy.Input i = in(AnswerWho.EVERYONE);
        i.onAnotherCall = true;
        assertEquals(AnswerPolicy.Reason.OTHER_CALL, AnswerPolicy.decide(i).reason);
        i.onAnotherCall = false;
        i.inActiveUse = true;
        assertEquals(AnswerPolicy.Reason.IN_USE, AnswerPolicy.decide(i).reason);
    }

    @Test
    public void activeUseNeedsScreenOnUnlockedAndARealApp() {
        String own = "com.example.voiceassistant";
        String home = "com.sec.android.app.launcher";
        assertTrue(AnswerPolicy.inActiveUse(true, false, "com.whatsapp", own, home));
        assertFalse(AnswerPolicy.inActiveUse(false, false, "com.whatsapp", own, home));
        assertFalse(AnswerPolicy.inActiveUse(true, true, "com.whatsapp", own, home));
        assertFalse(AnswerPolicy.inActiveUse(true, false, home, own, home));
        assertFalse(AnswerPolicy.inActiveUse(true, false, own, own, home));
        assertFalse(AnswerPolicy.inActiveUse(true, false, "com.google.android.inputmethod.latin", own, home));
        assertFalse(AnswerPolicy.inActiveUse(true, false, null, own, home));
    }

    @Test
    public void everySkipReasonHasAnExplanationInBothLanguages() {
        for (AnswerPolicy.Reason r : AnswerPolicy.Reason.values()) {
            if (r == AnswerPolicy.Reason.OK) continue;
            assertFalse(r.name(), AnswerPolicy.explain(r, false).isEmpty());
            assertFalse(r.name(), AnswerPolicy.explain(r, true).isEmpty());
        }
    }
}
