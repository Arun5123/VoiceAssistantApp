package com.example.voiceassistant.features.comms;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class OtpExtractorTest {
    @Test
    public void commonFormats() {
        assertEquals("123456", OtpExtractor.extract("123456 is your OTP for login to XYZ. Do not share it with anyone."));
        assertEquals("582914", OtpExtractor.extract("G-582914 is your Google verification code."));
        assertEquals("123456", OtpExtractor.extract("Your WhatsApp code: 123-456. Don't share this code with others"));
        assertEquals("4821", OtpExtractor.extract("Your Uber code is 4821. Never share this code."));
        assertEquals("739201", OtpExtractor.extract("OTP:739201 for your Swiggy login"));
    }

    @Test
    public void skipsAmountsCardsAndReferences() {
        assertEquals("482913", OtpExtractor.extract(
                "Dear customer, OTP for txn of Rs 5000.00 at Amazon on card XX1234 is 482913. Valid for 10 mins."));
        assertEquals("739201", OtpExtractor.extract("Use 739201 as your login OTP. Ref no 99887766"));
        assertEquals("918273", OtpExtractor.extract("INR 2500 debited. OTP is 918273 valid till 2026"));
    }

    @Test
    public void noCode() {
        assertNull(OtpExtractor.extract("Hi, meeting at 4:30 tomorrow"));
        assertNull(OtpExtractor.extract("Your order 123456 has been shipped"));
        assertNull(OtpExtractor.extract("Use code SAVE50 for 50% off"));
        assertNull(OtpExtractor.extract(""));
    }

    @Test
    public void senderLabel() {
        assertEquals("HDFCBK", OtpExtractor.senderLabel("VM-HDFCBK-S"));
        assertEquals("AMAZON", OtpExtractor.senderLabel("AD-AMAZON"));
        assertEquals("", OtpExtractor.senderLabel("+91 98765 43210"));
        assertEquals("Ravi", OtpExtractor.senderLabel("Ravi"));
    }
}
