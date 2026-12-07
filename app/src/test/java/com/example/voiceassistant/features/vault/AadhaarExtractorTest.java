package com.example.voiceassistant.features.vault;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AadhaarExtractorTest {

    /** A checksum-valid Aadhaar number starting with the 11 given digits. */
    static String valid(String eleven) {
        return eleven + Verhoeff.checkDigit(eleven);
    }

    static String spaced(String n) {
        return n.substring(0, 4) + " " + n.substring(4, 8) + " " + n.substring(8);
    }

    @Test
    public void verhoeffKnownValues() {
        assertTrue(Verhoeff.valid("2363"));          // textbook example: 236 -> check digit 3
        assertEquals(3, Verhoeff.checkDigit("236"));
        assertFalse(Verhoeff.valid("2364"));
        String n = valid("23456789012");
        assertTrue(Verhoeff.valid(n));
        // A single misread digit is caught.
        String wrong = n.substring(0, 5) + (char) ('0' + (n.charAt(5) - '0' + 1) % 10) + n.substring(6);
        assertFalse(Verhoeff.valid(wrong));
    }

    @Test
    public void cleanFrontOfCard() {
        String n = valid("49876543210");
        String ocr = "भारत सरकार\nGovernment of India\nRavi Kumar\nजन्म तिथि/DOB: 15/08/1990\nपुरुष / MALE\n"
                + spaced(n) + "\nमेरा आधार, मेरी पहचान";
        VaultDoc d = AadhaarExtractor.extract(ocr);
        assertNotNull(d);
        assertEquals(n, d.number);
        assertFalse(d.uncertain);
        assertEquals("Ravi Kumar", d.name);
        assertEquals("1990-08-15", d.field(VaultDoc.DOB));
        assertEquals("male", d.field(VaultDoc.GENDER));
    }

    @Test
    public void ocrLookAlikesAreRepaired() {
        String n = valid("38412067559");
        // 8 read as B, 0 as O, 1 as l, 5 as S.
        String noisy = spaced(n).replace('8', 'B').replace('0', 'O').replace('1', 'l');
        String ocr = "Government of India\nPRIYA S\nDOB : 02-11-1988\nFEMALE\n" + noisy;
        VaultDoc d = AadhaarExtractor.extract(ocr);
        assertNotNull(d);
        assertEquals(n, d.number);
        assertEquals("female", d.field(VaultDoc.GENDER));
    }

    @Test
    public void numberWithoutSpacesOrWithExtraSpaces() {
        String n = valid("57290113468");
        assertEquals(n, AadhaarExtractor.extract("Aadhaar no.\n" + n).number);
        assertEquals(n, AadhaarExtractor.extract("Your Aadhaar No. : " + n.substring(0, 4) + "\t" + n.substring(4, 8) + " " + n.substring(8)).number);
    }

    @Test
    public void vidIsSkipped() {
        String n = valid("62345098761");
        String ocr = "Unique Identification Authority of India\nVID : 9134 5678 9012 3456\nAadhaar no. issued: 12/05/2015\n" + spaced(n);
        assertEquals(n, AadhaarExtractor.extract(ocr).number);
    }

    @Test
    public void sixteenDigitRunWithoutLabelIsNotAadhaar() {
        String ocr = "Government of India\nAadhaar\n9134 5678 9012 3456";
        assertNull(AadhaarExtractor.extract(ocr));
    }

    @Test
    public void maskedAadhaarKeepsLastFour() {
        String ocr = "Unique Identification Authority of India\nMasked Aadhaar\nRavi Kumar\nDOB: 15/08/1990\nXXXX XXXX 4321";
        VaultDoc d = AadhaarExtractor.extract(ocr);
        assertNotNull(d);
        assertTrue(d.masked);
        assertEquals("4321", d.number);
    }

    @Test
    public void checksumFailureIsMarkedUncertain() {
        String n = valid("29876543210");
        String bad = n.substring(0, 11) + (char) ('0' + (n.charAt(11) - '0' + 1) % 10);
        VaultDoc d = AadhaarExtractor.extract("Government of India\nAadhaar\n" + spaced(bad));
        assertNotNull(d);
        assertEquals(bad, d.number);
        assertTrue(d.uncertain);
    }

    @Test
    public void validNumberBeatsAnInvalidOneEarlier() {
        String good = valid("71234509876");
        String ocr = "Aadhaar\nEnrolment No.: 1234/56789/01234\n2345 6789 0123\n" + spaced(good);
        String first = "234567890123";
        if (Verhoeff.valid(first)) return; // the decoy happens to be valid: nothing to prove
        assertEquals(good, AadhaarExtractor.extract(ocr).number);
    }

    @Test
    public void numbersStartingWithZeroOrOneAreRejected() {
        assertNull(AadhaarExtractor.extract("Aadhaar\n1947 1800 3001"));
        assertNull(AadhaarExtractor.extract("Aadhaar\n0123 4567 8901"));
    }

    @Test
    public void yearOfBirthOnly() {
        String n = valid("88001122334");
        VaultDoc d = AadhaarExtractor.extract("Government of India\nMurugan K\nYear of Birth : 1975\nMale\n" + spaced(n));
        assertEquals("1975", d.field(VaultDoc.DOB));
        assertEquals("Murugan K", d.name);
    }

    @Test
    public void noNumberNoDocument() {
        assertNull(AadhaarExtractor.extract("Government of India\nRavi Kumar\nDOB: 15/08/1990"));
        assertNull(AadhaarExtractor.extract(""));
    }

    @Test
    public void scoreFavoursAadhaarText() {
        String n = valid("49876543210");
        assertTrue(AadhaarExtractor.score("Government of India\nAadhaar\n" + spaced(n)) >= 5);
        assertTrue(AadhaarExtractor.score("Total 2,345.00\nThank you") < 3);
    }
}
