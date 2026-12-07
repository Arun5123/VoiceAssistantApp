package com.example.voiceassistant.utils;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Batch 12 wave-A review fixes for Secrets (decision 2: a confirm, not a refusal, for ambiguous long numbers).
 * The account-number rule counted every digit in the sentence and took a bare "account": a phone number next to "bank account"
 * was refused. The Tanglish password branch took the English article "a": "I changed my password a week ago" was refused.
 */
public class SecretsFixTest {
    @Test
    public void phoneNumbersAndUnrelatedDigitsNextToAccountAreNotSecrets() {
        String[] allowed = {
                "remind me to call 9876543210 about the bank account",
                "send a message to 9840012345 saying the money is in your account",
                "25000 to account ending 4567 on 15-11-2026",
                "call 919876543210 about my savings account",
                "the account was opened on 12 11 2026 with 5000 rupees",
        };
        for (String s : allowed) assertFalse(s, Secrets.isSecret(s));
    }

    @Test
    public void realAccountNumbersAreStillSecrets() {
        String[] secret = {
                "account number 123456789012", "my bank account number is 50100234567890", "savings account 123456789 is mine",
                "a/c no 3456 7890 1234", "acc no 1234567890123", "50100234567890 is my account number", "account number: 0012-3456-7890",
                "my account number is 9876543210",
        };
        for (String s : secret) assertTrue(s, Secrets.isSecret(s));
    }

    @Test
    public void englishArticleAfterPasswordIsNotTanglish() {
        String[] allowed = {
                "i changed my password a week ago, why is gmail asking again", "reset my password a few times", "password a long time ago",
                "my password na enna", "i forgot the password a while back",
        };
        for (String s : allowed) assertFalse(s, Secrets.isSecret(s));
        String[] secret = {"password-a 4455 vachuko", "password nu abc123 vachuko", "password nu sunshine vachuko", "password dhaan jarvis@12"};
        for (String s : secret) assertTrue(s, Secrets.isSecret(s));
    }

    @Test
    public void refusalSaysItWasKeptOnThePhoneWithoutCallingEverythingACard() {
        assertTrue(Secrets.refusal(false), Secrets.refusal(false).contains("kept that on the phone"));
        assertFalse(Secrets.refusal(false).toLowerCase().contains("card"));
        assertFalse(Secrets.refusal(true).contains("அட்டை"));
        assertTrue(Secrets.refusal(true).matches(".*[\\u0B80-\\u0BFF].*"));
    }
}
