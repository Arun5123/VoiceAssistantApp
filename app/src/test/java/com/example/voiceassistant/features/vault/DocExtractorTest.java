package com.example.voiceassistant.features.vault;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Arrays;

/** Picking the right reader for a scan, the store's replace rules, and the pick of saved documents. */
public class DocExtractorTest {

    @Test
    public void detectsEachKind() {
        String aadhaar = AadhaarExtractorTest.valid("49876543210");
        assertEquals(DocType.AADHAAR, DocExtractor.detect("Government of India\nRavi\nDOB: 15/08/1990\n" + AadhaarExtractorTest.spaced(aadhaar)));
        assertEquals(DocType.PAN, DocExtractor.detect("INCOME TAX DEPARTMENT\nGOVT. OF INDIA\nABCPK1234F"));
        assertEquals(DocType.DRIVING_LICENCE, DocExtractor.detect("Driving Licence\nTN09 20110012345\nValid Till 13-06-2031"));
        assertEquals(DocType.PASSPORT, DocExtractor.detect("REPUBLIC OF INDIA\n"
                + PassportExtractorTest.mrz2("M1234567", "900815", "300101")));
        assertEquals(DocType.VEHICLE_RC, DocExtractor.detect("Certificate of Registration\nRegn. No TN 09 AB 1234\nChassis No MA3EWDE1S00123456"));
        assertEquals(DocType.INSURANCE, DocExtractor.detect("Tata AIG General Insurance\nPolicy No: 0123456789\nPremium 4,500\nSum Insured 3,00,000"));
        assertEquals(DocType.WARRANTY, DocExtractor.detect("Warranty Card\nLG washing machine\nDate of Purchase 01/01/2025\n2 years warranty"));
        assertNull(DocExtractor.detect("Happy birthday\nsee you soon"));
    }

    @Test
    public void wrongHintFallsBackToWhatItIs() {
        VaultDoc d = DocExtractor.extract("INCOME TAX DEPARTMENT\nGOVT. OF INDIA\nRAVI KUMAR\nABCPK1234F", DocType.PASSPORT);
        assertEquals(DocType.PAN, d.type);
        String line = VaultIntake.foundLine((ta, en) -> en, d, DocType.PASSPORT, LocalDate.of(2026, 11, 10));
        assertTrue(line, line.startsWith("That looks like a PAN card, not a passport."));
    }

    @Test
    public void emptyScan() {
        assertNull(DocExtractor.extract("", DocType.PAN));
        assertNull(DocExtractor.extract("   \n", null));
    }

    @Test
    public void qualifierFillsWhatTheScanMissed() {
        VaultDoc d = new VaultDoc(DocType.INSURANCE);
        VaultIntake.applyQualifier(d, "car");
        assertEquals("car insurance", d.label);
        VaultDoc w = new VaultDoc(DocType.WARRANTY);
        w.put(VaultDoc.BRAND, "Samsung");
        VaultIntake.applyQualifier(w, "TV");
        assertEquals("Samsung TV warranty", w.label);
    }

    @Test
    public void replaceRules() {
        VaultDoc pan1 = new VaultDoc(DocType.PAN);
        VaultDoc pan2 = new VaultDoc(DocType.PAN);
        assertTrue(VaultStore.sameDocument(pan1, pan2));
        VaultDoc car = new VaultDoc(DocType.INSURANCE);
        car.number = "A123456";
        VaultDoc health = new VaultDoc(DocType.INSURANCE);
        health.number = "B999999";
        assertTrue(!VaultStore.sameDocument(car, health));
        VaultDoc carRenewed = new VaultDoc(DocType.INSURANCE);
        carRenewed.number = "a123456";
        assertTrue(VaultStore.sameDocument(car, carRenewed));
    }

    @Test
    public void pickByQualifier() {
        VaultDoc car = new VaultDoc(DocType.INSURANCE);
        car.label = "car insurance";
        car.put(VaultDoc.KIND, "car");
        VaultDoc health = new VaultDoc(DocType.INSURANCE);
        health.label = "health insurance";
        health.put(VaultDoc.KIND, "health");
        VaultDoc fridge = new VaultDoc(DocType.WARRANTY);
        fridge.label = "Samsung fridge warranty";
        fridge.put(VaultDoc.ITEM, "fridge");
        java.util.List<VaultDoc> all = Arrays.asList(car, health, fridge);
        assertEquals(Arrays.asList(car), VaultFeature.pick(all, VaultCommand.parse("when does my car insurance expire", LocalDate.of(2026, 11, 10))));
        assertEquals(Arrays.asList(health), VaultFeature.pick(all, VaultCommand.parse("what's my mediclaim premium", LocalDate.of(2026, 11, 10))));
        assertEquals(2, VaultFeature.pick(all, VaultCommand.parse("when does my insurance expire", LocalDate.of(2026, 11, 10))).size());
        assertEquals(Arrays.asList(fridge), VaultFeature.pick(all, VaultCommand.parse("is my refrigerator still under warranty", LocalDate.of(2026, 11, 10))));
        assertTrue(VaultFeature.pick(all, VaultCommand.parse("is my laptop still under warranty", LocalDate.of(2026, 11, 10))).isEmpty());
    }
}
