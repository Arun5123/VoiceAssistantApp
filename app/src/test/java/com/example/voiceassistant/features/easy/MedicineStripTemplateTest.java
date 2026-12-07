package com.example.voiceassistant.features.easy;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.time.LocalDate;
import org.junit.Test;

/** Batch 12, decision 19: a medicine strip is answered with the printed name and strength only, and always "ask the pharmacist". */
public class MedicineStripTemplateTest {
    private static String say(String ocr, boolean ta) {
        return PaperExplainer.explain(ocr, PaperExplainer.Hint.MEDICINE, LocalDate.of(2026, 11, 14)).say.get(ta);
    }

    @Test
    public void nameAndDoseOnlyThenThePharmacist() {
        String en = say("Paracetamol IP 500 mg Tablets\nMfg 03/2025 Exp 02/2027", false);
        assertTrue(en, en.contains("Paracetamol") && en.contains("500 mg"));
        assertTrue(en, en.contains("cannot tell you when or how much") && en.contains("pharmacist"));
        assertFalse(en, en.toLowerCase().matches(".*(take one|twice|once a day|after food|before food|every).*"));
    }

    @Test
    public void tamilReplyHasTheSameShape() {
        String ta = say("Dolo 650 mg tablets", true);
        assertTrue(ta, ta.contains("650 mg") && ta.contains("மருந்துக்கடைக்காரரிடம்"));
    }

    @Test
    public void noNameIsNotMadeUp() {
        String en = say("batch no 4421 store in a cool dry place", false);
        assertFalse(en, en.contains("the name"));
        assertTrue(en, en.contains("pharmacist"));
    }

    @Test
    public void anExpiredDateStillSaysDoNotTake() {
        String en = say("Metformin 500 mg Exp 01/2025", false);
        assertTrue(en, en.contains("over") && en.contains("pharmacist"));
    }
}
