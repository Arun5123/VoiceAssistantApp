package com.example.voiceassistant.features.vault;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.time.LocalDate;

public class LicenceRcExtractorTest {

    @Test
    public void smartCardLicence() {
        String ocr = "Indian Union Driving Licence\nIssued by Government of Tamil Nadu\nTN09 20110012345\n"
                + "Name: RAVI KUMAR\nDate of Birth: 15-08-1990\nDate of Issue: 14-06-2011\n"
                + "Validity (NT) : 13-06-2031\nValidity (TR) : 13-06-2026\nCOV: LMV MCWG";
        VaultDoc d = LicenceExtractor.extract(ocr);
        assertNotNull(d);
        assertEquals("TN09 20110012345", d.number);
        assertEquals(LocalDate.of(2031, 6, 13), d.expiry);
        assertEquals("2011-06-14", d.field(VaultDoc.ISSUED));
        assertEquals("1990-08-15", d.field(VaultDoc.DOB));
        assertEquals("Ravi Kumar", d.name);
    }

    @Test
    public void licenceWithOcrNoiseAndDashes() {
        assertEquals("TN09 20110012345", LicenceExtractor.number("DL No: TNO9 2O11OO12345"));
        assertEquals("KA01 20150001234", LicenceExtractor.number("DL No. KA-01-2015-0001234"));
        assertEquals("MH12 20190045678", LicenceExtractor.number("Licence No : MH1220190045678"));
    }

    @Test
    public void licenceValidTillPlain() {
        VaultDoc d = LicenceExtractor.extract("DRIVING LICENCE\nDL No: KL07 20180009876\nValid Till: 2O/O1/2038\nName : ANU JOSE");
        assertEquals(LocalDate.of(2038, 1, 20), d.expiry);
        assertEquals("Anu Jose", d.name);
    }

    @Test
    public void notALicence() {
        assertNull(LicenceExtractor.number("Invoice No 2023 0001234567"));
        assertNull(LicenceExtractor.number("ZZ09 20110012345")); // no such state
        assertNull(LicenceExtractor.extract("Driving licence renewal form"));
    }

    @Test
    public void spokenLicenceNumber() {
        assertEquals("TN09 20110012345", LicenceExtractor.clean("tn 09 2011 0012345"));
    }

    @Test
    public void registrationCertificate() {
        String ocr = "FORM 23\nCertificate of Registration\nRegn. No.: TN 09 AB 1234\nDate of Regn.: 10/03/2020\n"
                + "Reg. Validity: 09/03/2035\nOwner Name: RAVI KUMAR\nMaker's Name: MARUTI SUZUKI INDIA LTD\n"
                + "Vehicle Class: Motor Car (LMV)\nChassis No: MA3EWDE1S00123456\nFuel: PETROL";
        VaultDoc d = RcExtractor.extract(ocr);
        assertNotNull(d);
        assertEquals("TN 09 AB 1234", d.number);
        assertEquals(LocalDate.of(2035, 3, 9), d.expiry);
        assertEquals("Ravi Kumar", d.name);
        assertEquals("MARUTI SUZUKI INDIA LTD", d.field(VaultDoc.MODEL));
        assertEquals("car", d.field(VaultDoc.KIND));
        assertEquals("car RC", d.label);
    }

    @Test
    public void registrationNumberVariants() {
        assertEquals("KA 01 MJ 2345", RcExtractor.regNo("KA01MJ2345"));
        assertEquals("TN 09 AB 1234", RcExtractor.regNo("TN O9 AB I234"));
        assertEquals("DL 03 C 4567", RcExtractor.regNo("DL-3C-4567"));
        assertEquals("22 BH 1234 AA", RcExtractor.regNo("22 BH 1234 AA"));
        assertEquals("MH 12 DE 1433", RcExtractor.regNo("Vehicle: MH.12.DE.1433"));
        assertNull(RcExtractor.regNo("Total 1234 Rs"));
        assertNull(RcExtractor.regNo("QQ 12 AB 1234"));
    }

    @Test
    public void twoWheelerRc() {
        VaultDoc d = RcExtractor.extract("Registration Certificate\nRegn No KL 07 CD 9876\nVehicle Class: M-Cycle/Scooter\nOwner: ANU JOSE");
        assertEquals("bike", d.field(VaultDoc.KIND));
        assertEquals("bike RC", d.label);
    }
}
