package com.example.voiceassistant.features.pay;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.regex.Matcher;

public class UpiPayFeatureTest {
    private final UpiPayFeature f = new UpiPayFeature();

    @Test
    public void matchesPaymentsOnly() {
        assertTrue(f.matches("pay ravi 200"));
        assertTrue(f.matches("pay 200 to ravi"));
        assertTrue(f.matches("send 500 rupees to amma"));
        assertTrue(f.matches("transfer 1,000 to ravi kumar on phonepe"));
        assertTrue(f.matches("save ravi's upi id as ravi at okaxis"));
        assertTrue(f.matches("what is ravi's upi id"));
        assertFalse(f.matches("i paid 500 for lunch"));
        assertFalse(f.matches("send a message to ravi"));
        assertFalse(f.matches("pay my electricity bill"));
        // Messages and questions that end in a number are not payments.
        assertFalse(f.matches("send a message to ravi saying meet at 5"));
        assertFalse(f.matches("send message to amma i will come by 6"));
        assertFalse(f.matches("send whatsapp to ravi call me at 9"));
        assertFalse(f.matches("send an email to ravi about meeting at 3"));
        assertFalse(f.matches("send my location to amma in 5"));
        assertFalse(f.matches("send ravi the room number 204"));
        assertFalse(f.matches("how to set up upi payments"));
        assertFalse(f.matches("what is the meaning of upi"));
        assertFalse(f.matches("translate upi to tamil"));
        assertTrue(f.matches("send ravi 200"));
        assertTrue(f.matches("send my wife 500"));
        assertTrue(f.matches("pay ravi kumar 1,500 rupees"));
        assertTrue(f.matches("ravi's upi id is ravi at okaxis"));
    }

    @Test
    public void readsNameAmountAndApp() {
        Matcher m = UpiPayFeature.PAY.matcher("transfer 1,000 to ravi kumar on phonepe");
        assertTrue(m.matches());
        assertEquals("1,000", m.group(1));
        assertEquals("ravi kumar", m.group(2));
        assertEquals("phonepe", m.group(5));
        m = UpiPayFeature.PAY.matcher("pay amma 250");
        assertTrue(m.matches());
        assertEquals("amma", m.group(3));
        assertEquals("250", m.group(4));
    }

    @Test
    public void amountsNeverCrash() {
        assertEquals(1500.0, UpiPayFeature.amountOf("1,500"), 0.001);
        assertEquals(0.0, UpiPayFeature.amountOf(","), 0.001);
        assertEquals(0.0, UpiPayFeature.amountOf(null), 0.001);
    }

    @Test
    public void understandsSpokenUpiIds() {
        assertEquals("ravi@okaxis", UpiPayFeature.spokenVpa("ravi at okaxis"));
        assertEquals("ravi.kumar@ybl", UpiPayFeature.spokenVpa("Ravi dot Kumar at ybl"));
        assertEquals("9876543210@paytm", UpiPayFeature.spokenVpa("98765 43210 at paytm"));
        assertEquals("ravi@okicici", UpiPayFeature.spokenVpa("ravi@ok icici"));
        assertNull(UpiPayFeature.spokenVpa("tomorrow morning"));
    }
}
