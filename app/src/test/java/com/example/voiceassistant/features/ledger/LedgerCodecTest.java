package com.example.voiceassistant.features.ledger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The book as stored on the phone: it round-trips, and it holds no account numbers beyond the last 4, no OTP codes, no personal text. */
public class LedgerCodecTest {
    private static final long AT = 1_762_300_000_000L;

    private static LedgerBook book() {
        LedgerBook b = new LedgerBook();
        b.add(SmsClassifier.classify("VM-SBIINB", "Dear Customer, Your A/C 12345678901 has been credited with Rs 5,000.00 on 12/11/26 by transfer from RAVI KUMAR. Avl Bal Rs 15,000.00 -SBI", AT));
        b.add(SmsClassifier.classify("VM-HDFCBK", "Rs.1,200.00 spent on your HDFC Bank Credit Card ending 4321 at AMAZON on 12-11-26. Avl Limit Rs 88,800", AT + 1000));
        b.add(SmsClassifier.classify("VM-HDFCBK", "482910 is the OTP for txn of INR 1,200.00 at AMAZON. Do not share OTP with anyone.", AT + 2000));
        b.add(SmsClassifier.classify("+919876543210", "Hi da, my new number is 9123456789 and my card number is 4111111111111111, call me", AT + 3000));
        b.add(SmsClassifier.classify("JD-LOANSB", "Get Rs.5,00,000 credited in 2 mins. Instant loan. Call 9988776655 or click bit.ly/xx", AT + 4000));
        b.add(SmsClassifier.classify("VM-HDFCBK", "Rs.250.00 debited from HDFC Bank A/c XX1234 on 05-11-26 to VPA swiggy@ybl UPI Ref 430912345678", AT + 5000));
        b.setName("*|1234", "salary\taccount\nline");
        return b;
    }

    @Test
    public void roundTrips() {
        LedgerBook b = book();
        String text = LedgerCodec.encode(b);
        LedgerBook back = LedgerCodec.decode(text);
        assertEquals(b.all().size(), back.all().size());
        for (int i = 0; i < b.all().size(); i++) {
            Parsed x = b.all().get(i), y = back.all().get(i);
            assertEquals(x.toString(), y.toString());
            assertEquals(x.id, y.id);
            assertEquals(x.at, y.at);
            assertEquals(x.refHash, y.refHash);
            assertEquals(x.snippet, y.snippet);
            assertEquals(Double.isNaN(x.balance), Double.isNaN(y.balance));
        }
        assertEquals("salary\taccount\nline", back.nameOf(new Account(Account.Type.BANK, "HDFC", "1234")));
        assertEquals(text, LedgerCodec.encode(back));
    }

    @Test
    public void storesOnlyTheLastFourDigitsAndNoSecrets() {
        String text = LedgerCodec.encode(book());
        assertFalse("full account number", text.contains("12345678901") || text.contains("345678901"));
        assertTrue(text.contains("8901"));
        assertFalse("OTP code", text.contains("482910"));
        assertFalse("a person's text and numbers", text.contains("new number") || text.contains("9123456789") || text.contains("4111111111111111") || text.contains("9876543210"));
        assertFalse("a number inside spam is masked", text.contains("9988776655"));
        assertFalse("the bank reference is only a hash", text.contains("430912345678"));
    }

    @Test
    public void badLinesAreSkippedNotFatal() {
        LedgerBook b = LedgerCodec.decode("LEDGER1\nP\tNOPE\nrubbish\n\nP\tTRANSACTION\tDEBIT\n" + LedgerCodec.encodeOne(SmsClassifier.classify("VM-HDFCBK",
                "Rs.250.00 debited from HDFC Bank A/c XX1234 on 05-11-26 to VPA swiggy@ybl UPI Ref 430912345678", AT)) + "\n");
        assertEquals(1, b.all().size());
        assertEquals(0, LedgerCodec.decode(null).all().size());
        assertEquals(0, LedgerCodec.decode("").all().size());
    }
}
