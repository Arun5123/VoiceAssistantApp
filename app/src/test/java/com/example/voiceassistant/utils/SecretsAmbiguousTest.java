package com.example.voiceassistant.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/**
 * Batch 12 decision 2 mitigation: a bare long number (a card-length run, or 12 digits with a card or Aadhaar check digit)
 * with nothing naming it is "ambiguous": still a secret for every log and network path, but the speech router asks
 * "is that a card or Aadhaar number?" before refusing. Named ones ("my card number is ...") are refused straight away.
 */
public class SecretsAmbiguousTest {
    /** 12 digits, starts with 4, valid Verhoeff (Aadhaar) check digit: an order number could look like this. */
    static final String AADHAAR_LIKE = "499273987169";
    /** 16 digits with a Visa prefix and a valid Luhn check digit. */
    static final String CARD_LIKE = "4111111111111111";

    @Before
    @After
    public void clean() {
        OutboundGuard.resetForTest();
    }

    @Test
    public void testNumbersPassTheirCheckDigits() {
        assertTrue(Secrets.verhoeff(AADHAAR_LIKE));
        assertTrue(Secrets.luhn(CARD_LIKE));
    }

    @Test
    public void bareLongNumbersAreAmbiguousButStillSecret() {
        String[] ambiguous = {
                "track my order " + AADHAAR_LIKE,
                "where is my parcel 4111 1111 1111 1111",
                CARD_LIKE,
                "my order number is " + AADHAAR_LIKE,
                "check the status of 12345678901234",
        };
        for (String s : ambiguous) {
            assertTrue(s, Secrets.isSecret(s));
            assertTrue(s, Secrets.isAmbiguousNumber(s));
        }
    }

    @Test
    public void namedOrOtherwiseSecretNumbersAreRefusedStraightAway() {
        String[] named = {
                "my card number is " + CARD_LIKE,
                "my aadhaar is " + AADHAAR_LIKE,
                "aadhaar 2341 2341 2346",
                "2341 2341 2346",
                "debit card 4111 1111 1111 1111",
                CARD_LIKE + " cvv 123",
                "the otp is 482913 and the number " + CARD_LIKE,
                "account number " + AADHAAR_LIKE,
                "என் கார்டு " + CARD_LIKE,
                "four one one one one one one one one one one one one one one one",
        };
        for (String s : named) {
            assertTrue(s, Secrets.isSecret(s));
            assertFalse(s, Secrets.isAmbiguousNumber(s));
        }
    }

    @Test
    public void ordinaryNumbersAreNeitherSecretNorAmbiguous() {
        String[] plain = {"call 919876543210", "what is a cvv", "my pincode is 600001", "set an alarm for 6 am", "", null};
        for (String s : plain) {
            assertFalse(String.valueOf(s), Secrets.isSecret(s));
            assertFalse(String.valueOf(s), Secrets.isAmbiguousNumber(s));
        }
    }

    @Test
    public void longRunsAreTheDigitsOnly() {
        assertEquals(CARD_LIKE, Secrets.longRuns("where is 4111-1111-1111-1111 now"));
        assertEquals(AADHAAR_LIKE + "," + CARD_LIKE, Secrets.longRuns(AADHAAR_LIKE + " and " + CARD_LIKE));
        assertEquals("", Secrets.longRuns("call 98765 43210"));
    }

    @Test
    public void aClearedNumberMayBeSearchedButOnlyThatNumberAndNotACardUrl() {
        String s = "track my order " + AADHAAR_LIKE;
        assertEquals(OutboundGuard.SECRET, OutboundGuard.verdictForText(s));
        OutboundGuard.clearNumber(s);
        assertTrue(OutboundGuard.clearedNumber(s));
        assertNull(OutboundGuard.verdictForText(s));
        // other digits, or the same digits named as a card, stay private
        assertEquals(OutboundGuard.SECRET, OutboundGuard.verdictForText("track my order " + CARD_LIKE));
        assertEquals(OutboundGuard.SECRET, OutboundGuard.verdictForText("my aadhaar is " + AADHAAR_LIKE));
        // a card-prefixed number with a valid check digit never goes into an address, cleared or not
        OutboundGuard.clearNumber("where is " + CARD_LIKE);
        assertEquals(OutboundGuard.SECRET, OutboundGuard.verdict("https://x.test/s?q=where+is+" + CARD_LIKE));
        OutboundGuard.forgetClearedForTest();
        assertFalse(OutboundGuard.clearedNumber(s));
    }
}
