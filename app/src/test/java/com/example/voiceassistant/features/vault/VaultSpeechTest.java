package com.example.voiceassistant.features.vault;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;

public class VaultSpeechTest {
    private static final VaultSpeech.Lang EN = (ta, en) -> en;
    private static final VaultSpeech.Lang TA = (ta, en) -> ta;
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 10);

    private static VaultDoc aadhaar() {
        VaultDoc d = new VaultDoc(DocType.AADHAAR);
        d.number = "234567894321";
        return d;
    }

    @Test
    public void aadhaarIsMaskedUnlessFullAsked() {
        String masked = VaultSpeech.number(EN, aadhaar(), false);
        assertEquals("Your Aadhaar is ending 4 3 2 1.", masked);
        assertFalse(masked.contains("2 3 4 5"));
        assertEquals("Your Aadhaar number is 2 3 4 5, 6 7 8 9, 4 3 2 1.", VaultSpeech.number(EN, aadhaar(), true));
        assertFalse(VaultSpeech.summary(EN, aadhaar(), TODAY, false).contains("2 3 4 5"));
    }

    @Test
    public void maskedCardSaysOnlyLastFour() {
        VaultDoc d = new VaultDoc(DocType.AADHAAR);
        d.number = "4321";
        d.masked = true;
        assertTrue(VaultSpeech.number(EN, d, true).contains("only have the last four"));
    }

    @Test
    public void panSpelledOut() {
        VaultDoc d = new VaultDoc(DocType.PAN);
        d.number = "ABCPK1234F";
        assertEquals("Your PAN is A B C P K 1 2 3 4 F.", VaultSpeech.number(EN, d, false));
        assertTrue(VaultSpeech.number(TA, d, false).startsWith("உங்கள் பான் கார்டு"));
    }

    @Test
    public void spelling() {
        assertEquals("T N 0 9, 2 0 1 1", VaultSpeech.spell("TN09 2011"));
        assertEquals("3 0 slash 1 2 dash A", VaultSpeech.spell("30/12-a"));
    }

    @Test
    public void expiryAnswers() {
        VaultDoc d = new VaultDoc(DocType.INSURANCE);
        d.label = "car insurance";
        d.put(VaultDoc.INSURER, "ICICI Lombard");
        d.expiry = TODAY.plusDays(20);
        String s = VaultSpeech.expiry(EN, d, TODAY);
        assertEquals("Your car insurance with ICICI Lombard expires on 30 November 2026, in 20 days. Time to renew it.", s);
        d.expiry = TODAY.minusDays(3);
        assertTrue(VaultSpeech.expiry(EN, d, TODAY).contains("expired on 7 November 2026, 3 days ago"));
        d.expiry = null;
        assertTrue(VaultSpeech.expiry(EN, d, TODAY).startsWith("I don't have an expiry date"));
    }

    @Test
    public void warrantyAnswers() {
        VaultDoc w = new VaultDoc(DocType.WARRANTY);
        w.label = "Samsung TV warranty";
        w.expiry = LocalDate.of(2027, 6, 9);
        assertEquals("Yes, your Samsung TV warranty runs till 9 June 2027, in about 7 months.", VaultSpeech.expiry(EN, w, TODAY));
        w.expiry = LocalDate.of(2025, 6, 9);
        assertTrue(VaultSpeech.expiry(EN, w, TODAY).startsWith("No, your Samsung TV warranty ended on 9 June 2025"));
    }

    @Test
    public void detailsAndRupees() {
        VaultDoc d = new VaultDoc(DocType.INSURANCE);
        d.label = "health insurance";
        d.put(VaultDoc.PREMIUM, "14250");
        d.put(VaultDoc.SUM, "500000");
        assertEquals("Your health insurance premium is ₹14,250.", VaultSpeech.details(EN, d, VaultCommand.Detail.PREMIUM, TODAY));
        assertEquals("Your health insurance covers ₹5,00,000.", VaultSpeech.details(EN, d, VaultCommand.Detail.SUM, TODAY));
        assertEquals("1,23,45,678", VaultSpeech.rupees("12345678"));
        assertEquals("999", VaultSpeech.rupees("999"));
        assertEquals("12,076.27", VaultSpeech.rupees("12076.27"));
    }

    @Test
    public void lists() {
        assertTrue(VaultSpeech.list(EN, Collections.emptyList()).startsWith("You haven't saved any documents"));
        VaultDoc a = aadhaar();
        VaultDoc p = new VaultDoc(DocType.PAN);
        VaultDoc c = new VaultDoc(DocType.INSURANCE);
        c.label = "car insurance";
        assertEquals("You've saved 3 documents: Aadhaar, PAN card and car insurance.", VaultSpeech.list(EN, Arrays.asList(a, p, c)));
        assertEquals("You've saved one document: your PAN card.", VaultSpeech.list(EN, Collections.singletonList(p)));
    }

    @Test
    public void relativeTimes() {
        assertEquals("today", VaultSpeech.relative(EN, TODAY, TODAY));
        assertEquals("tomorrow", VaultSpeech.relative(EN, TODAY.plusDays(1), TODAY));
        assertEquals("in 45 days", VaultSpeech.relative(EN, TODAY.plusDays(45), TODAY));
        assertEquals("in about 5 months", VaultSpeech.relative(EN, TODAY.plusDays(150), TODAY));
        assertEquals("in about 4 years", VaultSpeech.relative(EN, TODAY.plusYears(4), TODAY));
        assertEquals("10 days ago", VaultSpeech.relative(EN, TODAY.minusDays(10), TODAY));
    }
}
