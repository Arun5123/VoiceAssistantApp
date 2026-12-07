package com.example.voiceassistant.features.easy;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.After;
import org.junit.Test;

public class EasyIntentTest {
    @After
    public void reset() {
        EasyStore.setSimpleCacheForTest(false);
    }

    private static EasyIntent.Type type(String s) {
        EasyIntent i = EasyIntent.parse(s);
        return i == null ? null : i.type;
    }

    @Test
    public void explainAndScam() {
        assertEquals(EasyIntent.Type.EXPLAIN_SMS, type("what does this message mean"));
        assertEquals(EasyIntent.Type.EXPLAIN_SMS, type("explain my last message"));
        assertEquals(EasyIntent.Type.EXPLAIN_SMS, type("explain this message to me"));
        assertEquals(EasyIntent.Type.EXPLAIN_SMS, type("is this message real"));
        assertEquals(EasyIntent.Type.EXPLAIN_SMS, type("is this a scam"));
        assertEquals(EasyIntent.Type.EXPLAIN_SMS, type("check this message for scam"));
        assertEquals(true, EasyIntent.parse("is this message a scam").scamFocus);
        assertEquals(EasyIntent.Type.EXPLAIN_SCREEN, type("explain this screen"));
        assertEquals(EasyIntent.Type.CHECK_LINK, type("is this link safe"));
        assertEquals(EasyIntent.Type.CHECK_LINK, type("check this link"));
        assertEquals(EasyIntent.Type.SCAM_DESCRIBE, type("someone called and asked for my otp"));
        assertEquals(EasyIntent.Type.SCAM_DESCRIBE, type("i got a message saying you have won a lottery click the link"));
        assertEquals(EasyIntent.Type.SCAM_SHARE_ASK, type("should i give my otp"));
        assertEquals(EasyIntent.Type.SCAM_SHARE_ASK, type("is it safe to share my upi pin"));
    }

    @Test
    public void camera() {
        assertEquals(EasyIntent.Type.CAMERA, type("explain this letter"));
        assertEquals(EasyIntent.Type.CAMERA, type("explain this bill to me"));
        assertEquals(EasyIntent.Type.CAMERA, type("what does this paper mean"));
        assertEquals(PaperExplainer.Hint.MEDICINE, EasyIntent.parse("tell me about this medicine").hint);
        assertEquals(PaperExplainer.Hint.NOTE, EasyIntent.parse("which note is this").hint);
        assertEquals(PaperExplainer.Hint.BUS, EasyIntent.parse("explain this bus board").hint);
        assertEquals(PaperExplainer.Hint.PRICE, EasyIntent.parse("explain this price tag").hint);
        assertNull(type("read this letter"));
        EasyStore.setSimpleCacheForTest(true);
        assertEquals(EasyIntent.Type.CAMERA, type("read this letter"));
    }

    @Test
    public void simpleMode() {
        assertEquals(EasyIntent.Type.SIMPLE_ON, type("speak simply"));
        assertEquals(EasyIntent.Type.SIMPLE_ON, type("talk in simple words"));
        assertEquals(EasyIntent.Type.SIMPLE_ON, type("turn on simple mode"));
        assertEquals(EasyIntent.Type.SIMPLE_OFF, type("stop speaking simply"));
        assertEquals(EasyIntent.Type.SIMPLE_OFF, type("turn off simple mode"));
        assertEquals(EasyIntent.Type.HOME, type("open the simple home screen"));
        assertEquals(EasyIntent.Type.HOME, type("show big buttons"));
    }

    @Test
    public void guides() {
        assertEquals(Guides.Topic.SEND_MONEY, EasyIntent.parse("how do i send money").guide);
        assertEquals(Guides.Topic.RECHARGE, EasyIntent.parse("how to recharge my phone").guide);
        assertEquals(Guides.Topic.GAS, EasyIntent.parse("how do i book gas").guide);
        assertEquals(Guides.Topic.BALANCE, EasyIntent.parse("how do i check my balance").guide);
        assertEquals(Guides.Topic.VIDEO_CALL, EasyIntent.parse("how do i make a video call").guide);
        assertEquals(Guides.Topic.SEND_PHOTO, EasyIntent.parse("show me how to send a photo").guide);
        assertNull(type("how do i send a message"));
        assertNull(type("recharge my phone"));
    }

    @Test
    public void sums() {
        EasyIntent c = EasyIntent.parse("i gave 500 for 380 how much change will i get");
        assertEquals(EasyIntent.Type.SUM_CHANGE, c.type);
        assertEquals(500, c.nums[0], 0);
        assertEquals(380, c.nums[1], 0);
        assertEquals(EasyIntent.Type.SUM_WAGE, type("how much will i get if i work 12 days at 450 rupees a day"));
        assertEquals(EasyIntent.Type.SUM_WAGE, type("daily wage 450 for 12 days how much"));
        EasyIntent l = EasyIntent.parse("the money lender gives 10000 at 3 percent per month for 6 months how much interest");
        assertEquals(EasyIntent.Type.SUM_LOAN, l.type);
        assertEquals(10000, l.nums[0], 0);
        assertEquals(3, l.nums[1], 0);
        assertEquals(6, l.nums[2], 0);
        assertEquals(EasyIntent.Type.SUM_LOAN, type("moneylender interest 2 rupees per hundred per month on 20000 for one year"));
        EasyIntent n = EasyIntent.parse("count my notes 3 notes of 500 and 4 hundreds and 2 fifties");
        assertEquals(EasyIntent.Type.SUM_NOTES, n.type);
        assertEquals(Integer.valueOf(3), n.notes.get(500));
        assertEquals(Integer.valueOf(4), n.notes.get(100));
        assertEquals(Integer.valueOf(2), n.notes.get(50));
        EasyIntent w = EasyIntent.parse("how much for 750 grams at 80 a kilo");
        assertEquals(EasyIntent.Type.SUM_WEIGHT, w.type);
        assertEquals(750, w.nums[0], 0);
        assertEquals(80, w.nums[1], 0);
        assertEquals(EasyIntent.Type.SUM_WEIGHT, type("half a kilo costs how much if one kilo is 120"));
        assertEquals(EasyIntent.Type.SUM_WEIGHT, type("how much for 2 kilos at 45 rupees a kilo"));
    }

    @Test
    public void govt() {
        assertEquals(GovtGuide.Topic.RATION, EasyIntent.parse("how do i get a ration card").govt);
        assertEquals(GovtGuide.Topic.PM_KISAN, EasyIntent.parse("what is pm kisan").govt);
        assertEquals(GovtGuide.Topic.AYUSHMAN, EasyIntent.parse("what is ayushman card").govt);
        assertEquals(GovtGuide.Topic.AADHAAR, EasyIntent.parse("how to correct aadhaar").govt);
        assertEquals(GovtGuide.Topic.PAN, EasyIntent.parse("how to get a pan card").govt);
        assertEquals(GovtGuide.Topic.PENSION, EasyIntent.parse("how to apply for old age pension").govt);
        assertEquals(GovtGuide.Topic.CMCHIS, EasyIntent.parse("what is cmchis").govt);
        assertEquals(GovtGuide.Topic.HELPLINES, EasyIntent.parse("emergency numbers").govt);
        assertEquals(GovtGuide.Topic.HELPLINES, EasyIntent.parse("senior citizen helpline").govt);
        assertEquals(GovtGuide.Topic.CYBER, EasyIntent.parse("cyber crime number").govt);
        assertEquals(GovtGuide.Topic.TN_SCHEMES, EasyIntent.parse("which government schemes can i get").govt);
        assertNull(type("what is my pan number"));
        assertNull(type("what's my aadhaar number"));
    }

    @Test
    public void safetyNet() {
        assertNull(type("what time is it"));
        assertEquals(EasyIntent.Type.TIME, type("what time is it in simple words"));
        assertEquals(EasyIntent.Type.WHO_SENT, type("who sent the last message"));
        assertEquals(EasyIntent.Type.WHO_SENT, type("who messaged me last"));
        EasyStore.setSimpleCacheForTest(true);
        assertEquals(EasyIntent.Type.TIME, type("what time is it"));
        assertEquals(EasyIntent.Type.DATE, type("what is the date today"));
        assertEquals(EasyIntent.Type.BATTERY, type("how much battery is left"));
        assertNotNull(EasyIntent.parse("what's the time"));
    }

    @Test
    public void notOurs() {
        String[] other = {"read the screen", "read my messages", "call Ravi", "what is the capital of France", "change my password", "how do i send a message to ravi",
                "play music", "i have an interview tomorrow", "what's my balance", "explain today's news simply", "remind me to take 2 tablets a day for 10 days",
                "my salary is 60000", "convert 100 dollars to rupees", "SIP of 5000 at 12 percent for 10 years", "tell me when Reliance crosses 3000"};
        for (String s : other) assertNull(s, EasyIntent.parse(s.toLowerCase()));
    }
}
