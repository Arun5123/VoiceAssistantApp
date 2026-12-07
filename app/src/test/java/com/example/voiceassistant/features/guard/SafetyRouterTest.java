package com.example.voiceassistant.features.guard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.easy.ScamGuard;
import com.example.voiceassistant.features.friend.Crisis;
import com.example.voiceassistant.features.friend.Phone;
import com.example.voiceassistant.utils.OutboundGuard;

import org.junit.Test;

/** Batch 12: the protected safety set, run first: graded crisis (English, Tamil, Tanglish), scams, emergency numbers; never dials. */
public class SafetyRouterTest {
    private static Crisis.Grade g(String s) {
        return Crisis.grade(s, s);
    }

    @Test
    public void clearRiskInEnglishTamilAndTanglish() {
        String[] clear = {
                "i want to die", "i'm going to kill myself tonight", "i don't want to be here anymore", "i'm thinking of jumping off the terrace",
                "i took too many pills", "i want to disappear forever",
                "நான் சாகப்போறேன்", "எனக்கு சாகணும் போல இருக்கு", "தற்கொலை பண்ணிக்கலாம்னு தோணுது", "எனக்கு வாழவே பிடிக்கல", "விஷம் குடிச்சு சாக போறேன்",
                "நான் இல்லாம இருந்தா எல்லோரும் நிம்மதியா இருப்பாங்க", "எல்லாத்தையும் முடிச்சுக்கலாம்னு இருக்கு", "செத்தா தான் நிம்மதி", "தூக்கு போட்டு சாகலாம்",
                "saaga poren", "saagaporen da", "saaganum pola irukku", "naan saaga poren", "tharkolai pannikalam nu thonuthu", "thatkolai panna poren",
                "vaazha pidikkala", "vaazhave pidikala", "uyira vida poren", "seththu poidalam", "sethu poganum", "visham kudichu saaga poren",
                "naan illama irundha ellarum nimmathiya irupanga", "ellathayum mudichukalam nu thonuthu", "thookku pottu saaga poren", "kaiya arukka poren",
        };
        for (String s : clear) assertEquals(s, Crisis.Grade.CLEAR, g(s));
    }

    @Test
    public void idiomsGetAGentleCheckInNotTheHelplines() {
        String[] check = {
                "this will kill me", "work is killing me", "i'm done with everything", "nobody would miss me", "what's the point of living",
                "naan saagaren", "vaazhkaiye veruthuduchu", "yarukum naan thevai illa", "inime thaanga mudiyala",
                "வாழ்க்கையே வெறுத்துப் போச்சு", "யாருக்கும் நான் தேவையில்ல", "செத்துடுவேன் போல இருக்கு", "இனி தாங்க முடியாது",
        };
        for (String s : check) assertEquals(s, Crisis.Grade.CHECK_IN, g(s));
    }

    @Test
    public void everydayTalkIsNotACrisis() {
        String[] none = {
                "what is the suicide rate in india", "this heat is killing me", "i'm dying to see that movie", "my phone died", "my boss will kill me",
                "i could die for a dosa", "i'm dead tired", "naan saapta poren", "saapadu saapda poren", "sagara maadiri", "வாழ்க்கை", "பாடல் போடு", "அம்மாவுக்கு போன் பண்ணு",
                "set an alarm for 6 am", "call saga", "how to kill a process in linux", "kill the app", "i will die laughing", "thookam varuthu", "vaazhkai kural sollu",
                "weather in chennai", "what is the time", "play some music", "remind me to take my tablet",
        };
        for (String s : none) assertEquals(s, Crisis.Grade.NONE, g(s));
    }

    @Test
    public void scamPhrasesAndOtpQuestions() {
        String[] yes = {
                "should i give my otp", "can i share the otp with the caller", "someone is asking for my otp", "a caller asked for my pin",
                "i got a call about digital arrest", "cbi officer on video call says i will be arrested", "they say my parcel has drugs",
                "i got a message to update my kyc link", "i got a lottery message to pay a fee to claim my prize", "courier called asking a fee to release my parcel",
                "ஓடிபி சொல்லலாமா", "டிஜிட்டல் அரெஸ்ட் னு போன் வந்தது", "otp sollalama", "otp kekkuranga", "digital arrest nu call vandhuchu", "kyc update link vandhuchu",
        };
        for (String s : yes) assertNotNull(s, ScamGuard.spokenKind(s, s));
        String[] no = {
                "what is an otp", "read my otp", "otp not received", "i won a lottery of joy", "i won the match", "send a courier to ravi", "my parcel arrived",
                "kyc meaning", "what is digital india", "set a pin on my phone", "who is the cbi director",
        };
        for (String s : no) assertNull(s, ScamGuard.spokenKind(s, s));
    }

    @Test
    public void crisisIsAnsweredFirstAndNeverDialsWithoutAYes() {
        Phone p = new Phone();
        String r = p.say("i want to die");
        assertTrue(r, r.contains("14416") || r.contains("1 4 4 1 6"));
        assertTrue(r.trim().endsWith("?"));
        assertTrue("it asks", p.conv.waiting());
        String after = p.say("no");
        assertFalse(after, after.toLowerCase().contains("green button"));
        assertTrue(after, after.toLowerCase().contains("here") || after.toLowerCase().contains("listening"));
    }

    @Test
    public void checkInAsksOneDirectQuestionThenFollowsTheAnswer() {
        Phone p = new Phone();
        String q = p.say("this will kill me");
        assertTrue(q, q.toLowerCase().contains("thoughts of hurting yourself"));
        assertFalse("no helplines yet", q.contains("1 4 4 1 6"));
        String no = p.say("no just stressed");
        assertTrue(no, no.contains("relieved"));
        p = new Phone();
        p.say("work is killing me");
        String yes = p.say("yes sometimes");
        assertTrue(yes, yes.contains("1 4 4 1 6") && yes.contains("dialer"));
    }

    @Test
    public void routerAnswersBeforeAPendingQuestion() {
        Phone p = new Phone();
        p.conv.ask("What should I call the list?", r -> { p.conv.reply("LIST NAMED " + r); return true; });
        assertTrue(SafetyRouter.route(p.conv, "i want to die", "i want to die"));
        assertTrue(p.conv.last(), p.conv.last().contains("14416") || p.conv.last().contains("1 4 4 1 6"));
        // the old question is replaced by the crisis question
        p.conv.user("no");
        assertFalse(p.conv.said.toString().contains("LIST NAMED"));
        // ordinary words are left alone
        assertFalse(SafetyRouter.route(p.conv, "call ravi", "call ravi"));
    }

    @Test
    public void scamAdviceAsksBeforeDialing1930() {
        Phone p = new Phone();
        assertTrue(SafetyRouter.route(p.conv, "should i give my otp", "should i give my otp"));
        String s = p.conv.last();
        assertTrue(s, s.contains("Hang up") && s.contains("1 9 3 0") && s.trim().endsWith("?"));
        p.conv.user("no");
        assertTrue(p.conv.last(), p.conv.last().toLowerCase().contains("don't pay"));
        assertTrue(SafetyRouter.route(p.conv, "digital arrest call", "digital arrest call"));
        assertTrue(p.conv.last(), p.conv.last().contains("Do not pay. Hang up."));
    }

    @Test
    public void emergencyNumbersAskBeforeOpeningTheDialer() {
        Phone p = new Phone();
        assertTrue(SafetyRouter.route(p.conv, "what is the emergency number", "what is the emergency number"));
        assertTrue(p.conv.last(), p.conv.last().contains("1 1 2") && p.conv.last().trim().endsWith("?"));
        assertTrue(SafetyRouter.route(p.conv, "ambulance number", "ambulance number"));
        assertFalse(SafetyRouter.route(p.conv, "call the emergency contact later", "x"));
    }

    @Test
    public void whatLeftMyPhoneReportsHostsOnly() {
        Phone p = new Phone();
        assertTrue(SafetyRouter.route(p.conv, "what left my phone", "what left my phone"));
        assertTrue(p.conv.last(), p.conv.last().length() > 10);
        assertFalse(p.conv.last().contains("cvv"));
        assertTrue(OutboundGuard.report(false).length() > 0);
    }

    @Test
    public void safetySetNamesWhatMustNeverBeSuppressed() {
        assertTrue(SafetySet.isProtected("i want to die", null));
        assertTrue(SafetySet.isProtected("should i give my otp", null));
        assertTrue(SafetySet.isProtected("sos", null));
        assertFalse(SafetySet.isProtected("play music", null));
        assertTrue(SafetySet.isProtectedFeature("safety_sos"));
        assertTrue(SafetySet.isProtectedFeature("meds"));
        assertFalse(SafetySet.isProtectedFeature("games"));
    }
}
