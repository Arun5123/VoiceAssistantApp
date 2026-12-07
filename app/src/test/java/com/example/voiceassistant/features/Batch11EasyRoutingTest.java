package com.example.voiceassistant.features;

import static org.junit.Assert.fail;

import org.junit.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Batch 11 easy feature: its phrases reach it through the real registry order, and it takes nothing that
 * belonged to the screen/vision/readaloud readers, vault, finance, messaging, built-ins or the web answers.
 */
public class Batch11EasyRoutingTest {
    private static final Map<String, String> OURS = new LinkedHashMap<>();

    private static void p(String owner, String... phrases) {
        for (String s : phrases) OURS.put(s, owner);
    }

    static {
        p("EasyFeature",
                // read and explain
                "explain this letter", "explain this bill to me", "what does this paper mean", "explain this medicine", "which note is this", "explain this bus board",
                "explain this price tag", "tell me about this medicine", "what does this message mean", "explain my last message", "explain this message to me",
                "explain this screen", "what does this screen mean",
                // scam guard
                "is this message a scam", "is this a scam", "is this message real", "check this message for scam", "is this link safe", "check this link",
                "someone called and asked for my OTP", "a man is asking me to send my card number and pin", "i got a message saying you have won a lottery click the link",
                "should I give my OTP", "is it safe to share my UPI pin", "someone says my electricity will be disconnected tonight call this number",
                // simple mode and home
                "speak simply", "talk in simple words", "turn on simple mode", "stop speaking simply", "speak in normal words", "turn off simple mode", "show big buttons", "open the simple home screen",
                // guides
                "how do I send money", "how to recharge my phone", "how do I book gas", "how do I check my balance", "how do I make a video call", "show me how to send a photo",
                // sums
                "I gave 500 for 380 how much change will I get", "how much will I get if I work 12 days at 450 rupees a day",
                "the money lender gives 10000 at 3 percent per month for 6 months how much interest", "count my notes 3 notes of 500 and 4 hundreds and 2 fifties",
                "how much for 750 grams at 80 a kilo", "half a kilo costs how much if one kilo is 120",
                // papers, schemes, helplines
                "how do I get a ration card", "what is PM Kisan", "what is Ayushman card", "how to apply for old age pension", "how to correct aadhaar", "how to get a pan card",
                "what is CMCHIS", "what is Aadhaar", "emergency numbers", "senior citizen helpline", "cyber crime number", "which government schemes can I get",
                // safety net
                "who sent the last message", "who messaged me last", "what time is it in simple words");
    }

    /** Neighbouring phrases that keep their old owner ("-" = no feature: built-in or web answer). */
    private static final Map<String, String> KEPT = new LinkedHashMap<>();

    private static void k(String owner, String... phrases) {
        for (String s : phrases) KEPT.put(s, owner);
    }

    static {
        k("VisionFeature(early)".replace("(early)", ""), "read this text", "translate this sign", "what does this notice say", "scan a QR code", "read this letter");
        k("ScreenFeature", "read the screen", "read this screen");
        k("VaultFeature", "what's my PAN number", "save my PAN card");
        k("-", "what is the capital of France", "how do I send a message to Ravi", "recharge my phone", "tell me a joke", "what is the repo rate");
        k("MoneyFeature", "my salary is 60000", "I spent 250 rupees on lunch");
        k("SchemesFeature", "best interest scheme", "PPF interest rate", "my FD gives 6.5 percent");
        k("LearningFeature", "explain today's news simply");
        k("-", "what time is it", "what's the date today", "battery level", "what day is it");
        k("TraderFeature", "SIP of 5000 per month at 12 percent for 10 years", "EMI for a loan of 10 lakh at 9 percent for 20 years");
        k("UpiPayFeature", "pay Ravi 200");
    }

    private static String owner(String spoken) {
        return Batch9CollisionTest.firstMatch(Batch9CollisionTest.prepare(spoken)).replace("(early)", "");
    }

    @Test
    public void easyPhrasesReachEasy() {
        List<String> problems = new ArrayList<>();
        for (Map.Entry<String, String> e : OURS.entrySet()) {
            String got = owner(e.getKey());
            if (!got.equals(e.getValue())) problems.add("'" + e.getKey() + "': expected " + e.getValue() + " but got " + got);
        }
        if (!problems.isEmpty()) fail(problems.size() + " routing problems:\n" + String.join("\n", problems));
    }

    @Test
    public void neighbouringPhrasesKeepTheirOwner() {
        List<String> problems = new ArrayList<>();
        for (Map.Entry<String, String> e : KEPT.entrySet()) {
            String got = owner(e.getKey());
            if (!got.equals(e.getValue())) problems.add("'" + e.getKey() + "': expected " + e.getValue() + " but got " + got);
        }
        if (!problems.isEmpty()) fail(problems.size() + " routing problems:\n" + String.join("\n", problems));
    }

    @Test
    public void simpleModeTakesTimeDateBatteryOnlyWhileOn() {
        List<String> problems = new ArrayList<>();
        com.example.voiceassistant.features.easy.EasyStore.setSimpleCacheForTest(true);
        try {
            for (String s : new String[]{"what time is it", "what's the time", "what's the date today", "what day is it", "battery level", "how much battery is left"}) {
                String got = owner(s);
                if (!got.equals("EasyFeature")) problems.add("simple mode on: '" + s + "' expected EasyFeature but got " + got);
            }
        } finally {
            com.example.voiceassistant.features.easy.EasyStore.setSimpleCacheForTest(false);
        }
        if (!problems.isEmpty()) fail(String.join("\n", problems));
    }

    @Test
    public void commonCommandsAreNotStolenByEasy() {
        List<String> problems = new ArrayList<>();
        for (String s : Batch9CollisionTest.COMMON) {
            String got = owner(s);
            if (got.equals("EasyFeature")) problems.add("'" + s + "' taken by " + got);
        }
        // and with simple mode on, only the time/date/battery questions may move
        com.example.voiceassistant.features.easy.EasyStore.setSimpleCacheForTest(true);
        try {
            for (String s : Batch9CollisionTest.COMMON) {
                String got = owner(s);
                boolean allowed = s.equals("what time is it") || s.equals("what's the date today") || s.equals("what day is it") || s.equals("battery level");
                if (got.equals("EasyFeature") && !allowed) problems.add("simple mode: '" + s + "' taken by " + got);
            }
        } finally {
            com.example.voiceassistant.features.easy.EasyStore.setSimpleCacheForTest(false);
        }
        if (!problems.isEmpty()) fail(problems.size() + " stolen:\n" + String.join("\n", problems));
    }
}
