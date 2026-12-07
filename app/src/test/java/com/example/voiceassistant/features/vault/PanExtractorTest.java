package com.example.voiceassistant.features.vault;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class PanExtractorTest {

    @Test
    public void oldStyleCard() {
        String ocr = "INCOME TAX DEPARTMENT\nGOVT. OF INDIA\nRAVI KUMAR\nSURESH KUMAR\n15/08/1990\nPermanent Account Number\nABCPK1234F\nSignature";
        VaultDoc d = PanExtractor.extract(ocr);
        assertNotNull(d);
        assertEquals("ABCPK1234F", d.number);
        assertEquals("1990-08-15", d.field(VaultDoc.DOB));
        assertEquals("Ravi Kumar", d.name);
    }

    @Test
    public void newStyleCardWithLabels() {
        String ocr = "आयकर विभाग INCOME TAX DEPARTMENT\nभारत सरकार GOVT. OF INDIA\nस्थायी लेखा संख्या कार्ड\nPermanent Account Number Card\n"
                + "BNZPM2501F\nनाम / Name\nMEENA RAJAN\nपिता का नाम / Father's Name\nRAJAN PILLAI\nजन्म की तारीख / Date of Birth\n23/04/1985";
        VaultDoc d = PanExtractor.extract(ocr);
        assertEquals("BNZPM2501F", d.number);
        assertEquals("Meena Rajan", d.name);
        assertEquals("Rajan Pillai", d.field(VaultDoc.FATHER));
        assertEquals("1985-04-23", d.field(VaultDoc.DOB));
    }

    @Test
    public void lookAlikesRepairedByPosition() {
        assertEquals("ABCPK1234F", PanExtractor.number("Permanent Account Number\nABCPK l234F"));
        assertEquals("ABCPK1234F", PanExtractor.number("PAN: A8CPK1234F"));        // 8 among the letters is B
        assertEquals("ABOPK1034F", PanExtractor.number("PAN ABOPK1O34F"));         // O among the digits is 0
        assertEquals("ABCPS5234F", PanExtractor.number("PAN ABCP5 S234 F"));        // spaced, 5 as a letter, S as a digit
        assertEquals("AAACT2727Q", PanExtractor.number("Company PAN AAACT 2727 Q")); // a company PAN (4th letter C)
    }

    @Test
    public void rejectsWordsAndBadHolderType() {
        assertNull(PanExtractor.number("INCOME TAX DEPARTMENT GOVT OF INDIA"));
        assertNull(PanExtractor.number("ABCDE1234F")); // 4th letter D isn't a holder type
        assertNull(PanExtractor.number("Invoice INV2023001 total 4500"));
        assertNull(PanExtractor.extract("Permanent Account Number\nnot readable"));
    }

    @Test
    public void spokenPanIsCleaned() {
        assertEquals("ABCPK1234F", PanExtractor.clean("a b c p k 1 2 3 4 f"));
        assertEquals("ABCPK1234F", PanExtractor.clean("abcpk1234f"));
        assertNull(PanExtractor.clean("abc 123"));
        assertNull(PanExtractor.clean(null));
    }
}
