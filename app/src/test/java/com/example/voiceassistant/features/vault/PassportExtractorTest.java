package com.example.voiceassistant.features.vault;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.time.LocalDate;

public class PassportExtractorTest {

    /** A valid MRZ line 2 for the given number, birth and expiry dates (YYMMDD). */
    static String mrz2(String number, String dob, String expiry) {
        String no = (number + "<<<<<<<<<").substring(0, 9);
        return no + PassportExtractor.check(no) + "IND" + dob + PassportExtractor.check(dob) + "M"
                + expiry + PassportExtractor.check(expiry) + "<<<<<<<<<<<<<<<2";
    }

    @Test
    public void checkDigitsMatchIcaoExample() {
        // ICAO 9303 specimen: document number L898902C3 has check digit 6.
        assertEquals(6, PassportExtractor.check("L898902C3"));
        assertEquals(2, PassportExtractor.check("740812"));
    }

    @Test
    public void readsMrz() {
        String ocr = "REPUBLIC OF INDIA\nPASSPORT\nType P Country Code IND Passport No. M1234567\nSurname KUMAR\nGiven Name(s) RAVI\n"
                + "P<INDKUMAR<<RAVI<<<<<<<<<<<<<<<<<<<<<<<<<<<<\n" + mrz2("M1234567", "900815", "300101");
        VaultDoc d = PassportExtractor.extract(ocr);
        assertNotNull(d);
        assertEquals("M1234567", d.number);
        assertEquals(LocalDate.of(2030, 1, 1), d.expiry);
        assertEquals("1990-08-15", d.field(VaultDoc.DOB));
        assertEquals("Ravi Kumar", d.name);
    }

    @Test
    public void mrzWithOcrSpacesAndLookAlikes() {
        String line = mrz2("Z5550123", "851223", "330704");
        // OCR splits the line and reads some zeros as O in the dates.
        String noisy = line.substring(0, 12) + " " + line.substring(12, 20).replace('0', 'O') + " " + line.substring(20);
        VaultDoc d = PassportExtractor.extract("P<INDRAJAN<<MEENA<<<<<<<<<<\n" + noisy);
        assertEquals("Z5550123", d.number);
        assertEquals(LocalDate.of(2033, 7, 4), d.expiry);
        assertEquals("Meena Rajan", d.name);
    }

    @Test
    public void labelsWithoutMrz() {
        String ocr = "REPUBLIC OF INDIA\nPassport No.\nK 8765432\nDate of Birth\n02/11/1988\nDate of Issue 05/06/2019\nDate of Expiry\n04/06/2029";
        VaultDoc d = PassportExtractor.extract(ocr);
        assertEquals("K8765432", d.number);
        assertEquals(LocalDate.of(2029, 6, 4), d.expiry);
        assertEquals("1988-11-02", d.field(VaultDoc.DOB));
    }

    @Test
    public void noisyLabelledNumber() {
        VaultDoc d = PassportExtractor.extract("Passport No: N12O4S67\nDate of Expiry: 11-12-2031");
        assertEquals("N1204567", d.number);
    }

    @Test
    public void notAPassport() {
        assertNull(PassportExtractor.extract("Invoice A1234567 total 400"));
        assertNull(PassportExtractor.clean("12345678"));
        assertEquals("M1234567", PassportExtractor.clean("m 1 2 3 4 5 6 7"));
    }
}
