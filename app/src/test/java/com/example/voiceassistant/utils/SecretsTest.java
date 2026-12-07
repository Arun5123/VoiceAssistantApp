package com.example.voiceassistant.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** BUG-33: card and login secrets are recognised (and ordinary talk about them is not). */
public class SecretsTest {
    @Test
    public void secretsAreRecognised() {
        for (String s : new String[]{
                "my CVV is 123", "cvv 456", "the cvc is 789", "my c v v is one two three", "security code 1 2 3",
                "my pin is 4321", "my ATM PIN is 1234", "UPI pin 5678", "set my pin to 9 8 7 6", "my pin is one two three four",
                "my OTP is 456789", "otp 4 5 6 7 8 9", "the one time password is 123456", "verification code 556677",
                "my password is hunter2", "password is abc", "net banking password is sunshine", "my gmail password is blue sky",
                "my card number is 4111 1111 1111 1111", "4111111111111111", "4111-1111-1111-1111", "card 4 1 1 1 1 1 1 1 1 1 1 1 1 1 1 1",
                "my amex is 3782 822463 10005", "my aadhaar is 1234 5678 9012", "aadhaar number 123456789012", "1234 5678 9012",
                "my card expires 08/27", "debit card expiry 11 28", "visa valid thru 09/29",
                "என் சிவிவி 123", "என் பின் 4321", "என் ஓடிபி 123456", "ஆதார் 123456789012", "என் கடவுச்சொல் is abc123"}) {
            assertTrue(s, Secrets.isSecret(s));
        }
    }

    @Test
    public void ordinaryTalkIsNotASecret() {
        for (String s : new String[]{
                "what is CVV", "what does cvv stand for", "OTP not received", "I did not get the OTP", "read my otp", "PIN code of Chennai",
                "my pincode is 600001", "what is the pin code of anna nagar", "send pin code 600042", "what is a pin", "how do i change my atm pin",
                "i forgot my password", "reset my password", "how to make a strong password", "my password is wrong", "my wifi password is not working",
                "call 98765 43210", "call +91 98765 43210", "call 9876543210", "pay 5000 rupees", "set an alarm for 6 30", "add 1,00,000 to my budget",
                "the aadhaar card is a government id", "link aadhaar with pan", "how many digits in an aadhaar number",
                "when does my card expire", "my card ending 4242", "which card should i use", "my passport expires next year",
                "what is the weather", "2026 11 14", "the year 1947", "tcs share price 3456", "call of duty release date",
                "is it safe to share my otp", "someone asked for my pin", "pin the note", "say one two", "count one two three"}) {
            assertFalse(s, Secrets.isSecret(s));
        }
        assertFalse(Secrets.isSecret(null));
        assertFalse(Secrets.isSecret(""));
    }

    @Test
    public void maskHidesOnlySecrets() {
        assertEquals(Secrets.HIDDEN, Secrets.mask("my cvv is 123"));
        assertEquals("what is the time", Secrets.mask("what is the time"));
        assertEquals(null, Secrets.mask(null));
    }

    @Test
    public void refusalHasBothLanguagesAndNoSecretEcho() {
        assertTrue(Secrets.refusal(false).contains("kept that on the phone"));
        assertTrue(Secrets.refusal(true).matches(".*[\\u0B80-\\u0BFF].*"));
    }
}
