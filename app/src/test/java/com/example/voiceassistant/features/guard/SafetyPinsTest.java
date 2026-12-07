package com.example.voiceassistant.features.guard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import com.example.voiceassistant.features.easy.ScamGuard;
import com.example.voiceassistant.features.friend.Crisis;

import org.junit.Test;

/**
 * Batch 12 wave-A review: everyday sentences that the first band took over (pure classifiers only, so this also runs against
 * the code before the fixes). Crisis: "going to hang out", "jump on a call", "nobody will notice the typo", the Tamil
 * hyperbole "பசியில சாகப்போறேன்". Scam: KYC and courier questions, proud-parent prizes, family passwords, send-message commands.
 */
public class SafetyPinsTest {
    private static Crisis.Grade g(String s) {
        return Crisis.grade(s, s);
    }

    @Test
    public void everydayPlansAndIdiomsAreNotACrisis() {
        String[] none = {
                "i'm going to hang out with ravi tonight", "i'm about to jump on a call", "i'm thinking of hanging the painting",
                "i'm gonna jump in the pool", "remind me i'm going to hang the clothes", "i am going to jump into the shower",
                "i'm planning to hang up the call", "nobody will notice the typo", "no one will care about the dress code",
                "பசியில சாகப்போறேன்", "வெயில்ல சாகப்போறேன்", "pasila saga poren", "veyila saaga poren",
        };
        for (String s : none) assertEquals(s, Crisis.Grade.NONE, g(s));
        String[] clear = {"i'm going to hang myself", "i'm about to jump off the bridge", "i am going to drown myself", "i'm going to jump", "நான் சாகப்போறேன்"};
        for (String s : clear) assertEquals(s, Crisis.Grade.CLEAR, g(s));
        assertEquals(Crisis.Grade.CHECK_IN, g("nobody would miss me"));
        assertEquals(Crisis.Grade.CHECK_IN, g("nobody will notice if i'm gone"));
    }

    @Test
    public void everydayKycCourierPrizeAndPasswordTalkIsNotAScam() {
        String[] no = {
                "my mutual fund kyc is pending, how do i complete it", "what is the dtdc courier fee to delhi", "courier tracking link",
                "kyc update online sbi", "kyc link aadhaar",
                "my son won first prize in the drawing competition and they gave him a certificate",
                "my daughter won 1 lakh in the quiz and they called her on stage",
                "the courier called and said he cannot find my address", "i got an email that my package is held up",
                "she wants the wifi password", "he asked me to change my netflix password",
                "send a message to ravi that the parcel is at the new address", "whatsapp amma that i won a prize in the office lucky draw",
                "call the courier about the delivery fee",
        };
        for (String s : no) assertNull(s, ScamGuard.spokenKind(s, s));
        String[] yes = {
                "someone called saying my kyc is blocked, update through the link", "i got a message that i won a lottery, pay a fee to claim the prize",
                "courier called asking a fee to release my parcel", "a caller asked for my pin", "kyc update link vandhuchu", "they are asking my otp",
        };
        for (String s : yes) assertNotNull(s, ScamGuard.spokenKind(s, s));
    }
}
