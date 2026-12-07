package com.example.voiceassistant.utils;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Test;

/** Batch 12: the 100+ phrasings of the secret detector (English, Tanglish, Tamil, number words) and the sentences that must stay searchable. */
public class SecretsSuiteTest {
    @After
    public void clean() {
        Secrets.clearPrivate();
    }

    private static final String[] SECRET = {
            // CVV
            "my cvv is 123", "cvv number 456", "the cvv on my card is 789", "cvc 321", "my c v c is 4 5 6", "security code on the back is 912",
            "card verification value 3 3 3", "cvv is one two three", "cvv two nine seven", "cvv double two five", "my cvv is triple seven",
            "cvv one twenty three", "en cvv 123 da", "cvv number onnu rendu moonu", "cvv 123 nu type pannu", "என் சிவிவி 456", "சிவிவி நம்பர் 789", "சிவிவி ஒன்று இரண்டு மூன்று",
            // PIN
            "my pin is 4321", "my atm pin is 1234", "atm pin number 9087", "upi pin 5678", "my upi pin is 135790", "set my pin to 9 8 7 6", "my mpin is 2468",
            "my m pin is 1357", "tpin 8642", "login pin 4455", "my pin is one two three four", "pin is twelve thirty four", "pin number nine nine zero one",
            "my pin is double one double two", "en pin number 1234", "en atm pin 4545 da", "pin 6767 nu vachuko", "upi pin onnu rendu moonu naalu",
            "என் பின் 4321", "பின் நம்பர் 1234", "என் பின் ஒன்று இரண்டு மூன்று நான்கு", "debit card pin 3344", "my security pin is 2020",
            // OTP
            "my otp is 456789", "otp 4 5 6 7 8 9", "the otp is 123456", "otp 8812", "otp number is 556677", "the one time password is 123456",
            "one time pin 4521", "verification code 556677", "my verification code is 482913", "auth code 774411", "sms code 123987", "login code is 66554",
            "otp is four five six seven", "otp one two three four five six", "otp vandhuchu 4567", "otp sollava 123456", "ennoda otp 998877", "otp number 4455 ithu",
            "என் ஓடிபி 123456", "ஓடிபி 4455", "ஓடிபி வந்தது 778899", "ஓடிபி ஒன்று இரண்டு மூன்று நான்கு",
            // passwords
            "my password is hunter2", "password is abc", "net banking password is sunshine", "my gmail password is blue sky", "the password is letmein",
            "my wifi password is jarvis2026", "my passcode is 5566", "passphrase is purple horse battery", "password: swordfish", "password = abc123",
            "save my password as xyz987", "password abc123", "my password hunter2 remember it", "en password jarvis123", "password nu abc123 vachuko",
            "password-a 4455 vachuko", "என் கடவுச்சொல் is abc123", "என் கடவுச்சொல் 4455abc", "பாஸ்வேர்ட் is moonlight", "my instagram password is ilovechennai",
            // card numbers
            "my card number is 4111 1111 1111 1111", "4111111111111111", "4111-1111-1111-1111", "card 4 1 1 1 1 1 1 1 1 1 1 1 1 1 1 1",
            "my amex is 3782 822463 10005", "visa 4242 4242 4242 4242", "rupay card 6073 8499 0000 1234", "my master card is 5555555555554444",
            "four one one one one one one one one one one one one one one one", "card number four one one one, one one one one, one one one one, one one one one",
            "my card number is 378282246310005", "card no 5105105105105100", "en card number 4111111111111111 da", "debit card number 4000056655665556",
            // Aadhaar, PAN, accounts
            "my aadhaar is 1234 5678 9012", "aadhaar number 123456789012", "1234 5678 9012", "en aadhar number 2345 6789 0123 ah", "ஆதார் 234567890123",
            "aadhaar 2345 6789 0123", "my pan is abcde1234f", "pan card ABCPK1234L", "ABCDE1234F", "my pan is a b c d e 1 2 3 4 f",
            "account number 123456789012", "my bank account number is 50100234567890", "savings account 123456789 is mine",
            // expiry
            "my card expires 08/27", "debit card expiry 11 28", "visa valid thru 09/29", "credit card exp date 12/30",
            // keys and tokens
            "my seed phrase is apple banana cherry", "private key is abc123xyz", "my api key is sk-abcdefghijklmnopqrstuvwx", "github token ghp_abcdefghijklmnopqrstuvwxyz0123456789",
            "aws key AKIAIOSFODNN7EXAMPLE", "recovery phrase is tiger lion bear", "the client secret is x9y8z7",
    };

    private static final String[] ALLOWED = {
            "what is a CVV", "what is CVV", "what does cvv stand for", "where is the cvv on a card", "why does a card have a cvv", "cvv meaning in tamil",
            "PIN code of Chennai", "my pincode is 600001", "pin code of anna nagar 600040", "what is the pin code of velachery", "send pin code 600042",
            "OTP not received", "I did not get the OTP", "otp vara illa", "otp expire aagiduchu", "what is a one time password", "why is the otp late", "resend the otp",
            "how many digits in an otp", "what is a 6 digit otp", "a 4 digit pin is weak", "how does a 6 digit pin compare with 4", "how do i change my atm pin", "forgot my upi pin",
            "i forgot my password", "reset my password", "how to make a strong password", "what is a good password manager", "my password is wrong", "my wifi password is not working",
            "the wifi password is on the router", "my password is on the sticker", "what is my password hint", "password nu enna", "password marandhuten",
            "is it safe to share my otp", "someone asked for my pin", "should i give my otp", "never share your pin", "bank never asks for the cvv",
            "call 98765 43210", "call +91 98765 43210", "call 9876543210", "call 919876543210", "my phone number is 9876543210", "sms to 98765 43210",
            "pay 5000 rupees", "send 12000 to ravi", "transfer 1,00,000 rupees", "set an alarm for 6 30", "add 1,00,000 to my budget", "the bill is 2,34,567 rupees",
            "the aadhaar card is a government id", "link aadhaar with pan", "how many digits in an aadhaar number", "what is a pan card", "how to download aadhaar",
            "when does my card expire", "my card ending 4242", "which card should i use", "my passport expires next year", "what is the weather", "2026 11 14",
            "the year 1947", "tcs share price 3456", "call of duty release date", "pin the note", "say one two", "count one two three", "arduino pin 13 blink led",
            "gpio pin 17 on raspberry pi", "what is pin 4 on the esp32", "what is a private key in cryptography", "what is a seed phrase", "an api key is a secret string",
            "the private key is used to sign", "how do i store an api key safely", "my account balance", "what is an account number", "order number 4567890123",
            "flight 6E 204", "pnr 1234567890", "my vehicle number is TN 09 AB 1234", "ifsc code of sbi", "page 123 of the book", "room 404", "bus 21G", "train 12625 timings",
            "the pan is hot", "pan fried fish", "one two three four", "two plus two", "one time",
    };

    @Test
    public void everySecretPhrasingIsCaught() {
        assertTrue("need 100+ secret phrasings", SECRET.length >= 100);
        StringBuilder missed = new StringBuilder();
        for (String s : SECRET) if (!Secrets.isSecret(s)) missed.append("\n  ").append(s);
        assertTrue("missed:" + missed, missed.length() == 0);
    }

    @Test
    public void everySecretPhrasingIsAlsoCaughtInAQuery() {
        // The URL gate drops the Luhn-less rule for long runs, so only check the phrasings that do not rely on it.
        StringBuilder missed = new StringBuilder();
        for (String s : SECRET) {
            if (s.replaceAll("\\D", "").length() >= 13 && !Secrets.isSecretInQuery(s)) {
                // allowed only when the run is not Luhn valid
                if (Secrets.luhn(s.replaceAll("\\D", "")) && Secrets.cardPrefix(s.replaceAll("\\D", ""))) missed.append("\n  ").append(s);
            } else if (s.replaceAll("\\D", "").length() < 13 && !Secrets.isSecretInQuery(s)) {
                missed.append("\n  ").append(s);
            }
        }
        assertTrue("missed in query:" + missed, missed.length() == 0);
    }

    @Test
    public void ordinaryQuestionsStaySearchable() {
        assertTrue(ALLOWED.length >= 80);
        StringBuilder wrong = new StringBuilder();
        for (String s : ALLOWED) if (Secrets.isSecret(s)) wrong.append("\n  ").append(s);
        assertTrue("wrongly secret:" + wrong, wrong.length() == 0);
        for (String s : ALLOWED) if (Secrets.isSecretInQuery(s)) wrong.append("\n  q: ").append(s);
        assertTrue("wrongly secret in a query:" + wrong, wrong.length() == 0);
    }

    @Test
    public void checkDigitsDecideLongNumbers() {
        assertTrue(Secrets.luhn("4111111111111111"));
        assertFalse(Secrets.luhn("4111111111111112"));
        assertFalse(Secrets.isSecretInQuery("x?id=1799999999999"));
        assertTrue(Secrets.isSecretInQuery("q=4111111111111111"));
        // a 13-digit epoch in a URL is not a card; the same run said aloud still is (cautious)
        assertFalse(Secrets.isSecretInQuery("q=x&_=1699999999999"));
        assertTrue(Secrets.isSecret("1699999999999"));
        // 12 digits: a phone with 91 is a phone
        assertFalse(Secrets.isSecret("919876543210"));
    }

    @Test
    public void ownPhoneEmailAndVaultLabelsStayOnThePhone() {
        Secrets.addPrivate("+91 98765 43210");
        Secrets.addPrivate("arun@example.com");
        Secrets.addPrivate("netflix login");
        assertTrue(Secrets.containsPrivate("whois 9876543210"));
        assertTrue(Secrets.containsPrivate("who is 98765-43210"));
        assertTrue(Secrets.containsPrivate("mail ARUN@example.com now"));
        assertTrue(Secrets.containsPrivate("what is my netflix login"));
        assertFalse(Secrets.containsPrivate("weather in chennai"));
        assertFalse(Secrets.containsPrivate("call 9123456789"));
        // too short to be a label
        Secrets.addPrivate("abc");
        assertFalse(Secrets.containsPrivate("abc"));
    }
}
