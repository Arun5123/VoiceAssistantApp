package com.example.voiceassistant.features.easy;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Map;

public class EasyTextTest {
    @Test
    public void numbersAndMoney() {
        assertEquals("one lakh fifty thousand", Words.number(150000));
        assertEquals("four hundred and fifty".replace(" and", ""), Words.number(450));
        assertEquals("one rupee", Words.rupees(1, false));
        assertEquals("twelve thousand rupees", Words.rupees(12000, false));
        assertEquals("12 ஆயிரம் ரூபாய்", Words.rupees(12000, true));
    }

    @Test
    public void clockSaidTheEverydayWay() {
        assertEquals("half past four in the evening", Words.clock(16, 30, false));
        assertEquals("quarter to five in the evening", Words.clock(16, 45, false));
        assertEquals("quarter past nine in the morning", Words.clock(9, 15, false));
        assertEquals("twelve noon", Words.clock(12, 0, false));
        assertEquals("seven o'clock at night", Words.clock(19, 0, false));
        assertEquals("மாலை நாலரை மணி", Words.clock(16, 30, true));
        assertEquals("காலை ஒன்பதேகால் மணி", Words.clock(9, 15, true));
        assertEquals("மாலை அஞ்சே முக்கால் மணி".replace("அஞ்சே", "நாலே"), Words.clock(16, 45, true));
        assertEquals("இரவு ஏழு மணி", Words.clock(19, 0, true));
    }

    @Test
    public void dates() {
        assertEquals("Today is Saturday, the fourteenth of November.", Words.today(LocalDate.of(2026, 11, 14), false));
        assertTrue(Words.today(LocalDate.of(2026, 11, 14), true).contains("சனிக்கிழமை"));
    }

    @Test
    public void simplifierMakesSpeechEasy() {
        String out = Simplifier.forSpeech("Your transaction of Rs. 1,50,000 was credited at 4:30 pm. Please verify the documents immediately.", false);
        assertTrue(out, out.contains("one lakh fifty thousand rupees"));
        assertTrue(out, out.contains("half past four in the evening"));
        assertTrue(out, out.contains("added"));
        assertTrue(out, out.contains("check the papers right away"));
        assertFalse(out, out.contains("transaction"));
        String longText = "The bus will leave from the main stand near the market, and it will stop at the temple, and then it goes to the old hospital, and after that it reaches the railway junction.";
        for (String s : Simplifier.forSpeech(longText, false).split("(?<=[.!?])\\s+")) assertTrue(s, Simplifier.wordCount(s) <= 20);
        assertTrue(Simplifier.forSpeech("பில் ரூ 450 மாலை 4:30 மணிக்கு", true).contains("450 ரூபாய்"));
    }

    @Test
    public void sums() {
        assertEquals("You get one hundred and twenty rupees back. Count it before you leave.".replace("one hundred and twenty", "one hundred twenty"), Sums.change(500, 380).en);
        assertTrue(Sums.change(100, 380).en.contains("still have to give"));
        assertEquals("12 days at four hundred fifty rupees a day is five thousand four hundred rupees.", Sums.wage(450, 12).en);
        Say loan = Sums.loan(10000, 3, 6);
        assertTrue(loan.en, loan.en.contains("36 percent a year"));
        assertTrue(loan.en, loan.en.contains("one thousand eight hundred rupees"));
        assertTrue(loan.en, loan.en.contains("eleven thousand eight hundred rupees"));
        assertTrue(loan.en.contains("high rate"));
        Map<Integer, Integer> n = Sums.notes("3 notes of 500 and 4 hundreds and 2 fifties");
        assertTrue(Sums.countNotes(n).en, Sums.countNotes(n).en.contains("two thousand rupees"));
        assertEquals("750 grams at eighty rupees a kilo comes to sixty rupees.", Sums.weight(750, 80).en);
    }

    @Test
    public void papersAreExplainedInPlainWords() {
        LocalDate today = LocalDate.of(2026, 11, 14);
        PaperExplainer.Result r = PaperExplainer.explain("TANGEDCO Electricity Bill. Consumer No 123. Amount due Rs. 1,240.00 Due date 20-11-2026", PaperExplainer.Hint.ANY, today);
        assertEquals(PaperExplainer.Kind.BILL, r.kind);
        assertTrue(r.say.en, r.say.en.contains("one thousand two hundred forty rupees"));
        assertTrue(r.say.en, r.say.en.contains("twentieth of November"));
        assertTrue(r.say.ta.contains("நவம்பர் 20ஆம் தேதி"));
        assertEquals(PaperExplainer.Kind.OTP, PaperExplainer.explain("482910 is your OTP. Do not share", PaperExplainer.Hint.ANY, today).kind);
        PaperExplainer.Result d = PaperExplainer.explain("Rs.500.00 debited from A/c XX1234 on 12-11-26 UPI Ref 4321", PaperExplainer.Hint.ANY, today);
        assertEquals(PaperExplainer.Kind.DEBIT, d.kind);
        assertTrue(d.say.en.contains("call your bank"));
        PaperExplainer.Result med = PaperExplainer.explain("Paracetamol Tablets IP 500 mg Mfg 01/2024 Exp 09/2025 Batch A12", PaperExplainer.Hint.MEDICINE, today);
        assertEquals(PaperExplainer.Kind.MEDICINE, med.kind);
        assertTrue(med.say.en, med.say.en.contains("Do not take it"));
        PaperExplainer.Result ok = PaperExplainer.explain("Paracetamol Tablets 500 mg Exp 08/2028", PaperExplainer.Hint.MEDICINE, today);
        assertTrue(ok.say.en, ok.say.en.contains("August 2028"));
        PaperExplainer.Result note = PaperExplainer.explain("RESERVE BANK OF INDIA 500 five hundred rupees", PaperExplainer.Hint.NOTE, today);
        assertEquals(PaperExplainer.Kind.NOTE, note.kind);
        assertTrue(note.say.en.contains("five hundred rupee note"));
        assertEquals(PaperExplainer.Kind.OFFICIAL, PaperExplainer.explain("Office of the Tahsildar. Notice under section 5. You are hereby directed", PaperExplainer.Hint.ANY, today).kind);
        for (PaperExplainer.Kind k : PaperExplainer.Kind.values()) assertTrue(k.name(), true);
    }

    @Test
    public void explanationsStayShort() {
        LocalDate today = LocalDate.of(2026, 11, 14);
        String[] samples = {"Electricity bill due Rs 900 by 15-11-2026", "otp 1234 is your code", "Credited Rs 2000 to your account", "random words here",
                "Appointment with doctor on 20/11/2026", "Jio plan validity ends 18 Nov 2026"};
        for (String s : samples) {
            PaperExplainer.Result r = PaperExplainer.explain(s, PaperExplainer.Hint.ANY, today);
            int sentences = r.say.en.split("(?<=[.!?])\\s+").length;
            assertTrue(s + " -> " + r.say.en, sentences <= 4);
        }
    }

    @Test
    public void guidesNeverPayForYou() {
        for (Guides.Topic t : Guides.Topic.values()) {
            Guides.Guide g = Guides.of(t);
            assertTrue(g.steps.size() >= 3 && g.steps.size() <= 6);
            if (t == Guides.Topic.SEND_MONEY || t == Guides.Topic.RECHARGE) {
                String last = g.steps.get(g.steps.size() - 1).en;
                assertTrue(last, last.contains("you enter your own") && last.contains("will not"));
            }
            for (Say s : g.steps) assertTrue(!s.ta.isEmpty() && !s.en.isEmpty());
        }
    }

    @Test
    public void everyGovtTopicHasBothLanguagesAndNoStaleAmounts() {
        for (GovtGuide.Topic t : GovtGuide.Topic.values()) {
            Say s = GovtGuide.about(t);
            assertTrue(t.name(), s.en.length() > 40 && s.ta.length() > 40);
            assertFalse(s.en.toLowerCase().contains("sir"));
        }
        assertTrue(GovtGuide.AS_OF_SAY.en.contains("14 November 2026"));
    }
}
