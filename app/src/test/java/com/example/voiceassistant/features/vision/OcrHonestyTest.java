package com.example.voiceassistant.features.vision;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Batch 12, decision 19: the camera never guesses at Tamil writing; it says so plainly and asks the user to ask someone they trust. */
public class OcrHonestyTest {
    private static OcrText.Reading r(String text) {
        return OcrText.assess(OcrText.clean(text), -1f);
    }

    @Test
    public void tamilWritingIsNeverRead() {
        assertEquals(OcrText.Reading.NON_LATIN, r("மின் கட்டணம் செலுத்த வேண்டிய கடைசி தேதி"));
        assertEquals(OcrText.Reading.NON_LATIN, r("டாக்டர் சொன்ன மாத்திரை காலை இரவு"));
    }

    @Test
    public void emptyAndSpeckReadingsAreEmpty() {
        assertEquals(OcrText.Reading.EMPTY, OcrText.assess("", -1f));
        assertEquals(OcrText.Reading.EMPTY, OcrText.assess(null, -1f));
        assertEquals(OcrText.Reading.EMPTY, r(". - ,\n\n' ."));
    }

    @Test
    public void latinLookingJunkFromTamilLettersIsGarbled() {
        assertEquals(OcrText.Reading.GARBLED, r("LIDCE UGQ0 cBGm IIlI\nTTT FFF IlIl LLLL rrrr"));
        assertEquals(OcrText.Reading.GARBLED, OcrText.assess("@@ ## ~~ ^^ << >> {{ }} ?? ||| ~~", -1f));
        assertEquals(OcrText.Reading.EMPTY, r("@@ ## ~~ ^^ << >>"));
        assertEquals(OcrText.Reading.GARBLED, r("ptsrk zxqwv bcdfg hjklm qwrty"));
    }

    @Test
    public void lowConfidenceIsNotTrusted() {
        assertEquals(OcrText.Reading.LOW_CONFIDENCE, OcrText.assess("Your electricity bill is due soon", 0.31f));
        assertEquals(OcrText.Reading.OK, OcrText.assess("Your electricity bill is due soon", 0.9f));
        assertEquals(OcrText.Reading.OK, OcrText.assess("Your electricity bill is due soon", -1f));
    }

    @Test
    public void normalEnglishAndPricesPass() {
        assertEquals(OcrText.Reading.OK, r("Tablet Paracetamol IP 500 mg\nMfg date 03/2025 Exp date 02/2027"));
        assertEquals(OcrText.Reading.OK, r("TNEB Current bill Rs. 1,240 due 12-12-2026"));
        assertEquals(OcrText.Reading.OK, r("₹ 45"));
        assertEquals(OcrText.Reading.OK, r("Route 29C via Guindy towards Broadway"));
    }

    @Test
    public void englishWithTamilBesideItIsPartial() {
        OcrText.Reading x = r("Electricity bill amount due Rs. 540 pay before the due date at the office counter\nமின் கட்டணம் செலுத்த");
        assertEquals(OcrText.Reading.PARTIAL_NON_LATIN, x);
        assertNull(OcrText.unreadable(x, false, false));
        assertTrue(OcrText.partialNote(x, false).contains("cannot read"));
        assertFalse(OcrText.partialNote(x, true).isEmpty());
        assertEquals("", OcrText.partialNote(OcrText.Reading.OK, false));
    }

    @Test
    public void theHonestRepliesAreSimpleAndNeverGuess() {
        String en = OcrText.unreadable(OcrText.Reading.NON_LATIN, false, false);
        assertTrue(en, en.startsWith("I cannot read Tamil writing yet. Please ask someone you trust"));
        String ta = OcrText.unreadable(OcrText.Reading.NON_LATIN, true, false);
        assertTrue(ta, ta.contains("தமிழ் எழுத்துகளை") && ta.contains("நம்பிக்கை"));
        String med = OcrText.unreadable(OcrText.Reading.GARBLED, false, true);
        assertTrue(med, med.contains("Do not guess the medicine") && med.contains("pharmacist"));
        assertNotNull(OcrText.unreadable(OcrText.Reading.EMPTY, true, true));
        assertNull(OcrText.unreadable(OcrText.Reading.OK, false, false));
        assertFalse(en.toLowerCase().contains("sir"));
    }
}
