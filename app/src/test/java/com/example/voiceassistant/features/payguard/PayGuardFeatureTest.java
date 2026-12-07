package com.example.voiceassistant.features.payguard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PayGuardFeatureTest {
    private final PayGuardFeature f = new PayGuardFeature();

    @Test
    public void whyCantIPayMatches() {
        assertTrue(f.matches("why cant i pay in gpay"));
        assertTrue(f.matches("why can't i pay in gpay"));
        assertTrue(f.matches("why can not i pay"));
        assertTrue(f.matches("why wont it let me pay on phonepe"));
        assertTrue(f.matches("how come i cant make a payment"));
    }

    @Test
    public void appNotWorkingMatches() {
        assertTrue(f.matches("payment app not working"));
        assertTrue(f.matches("gpay not working"));
        assertTrue(f.matches("why is gpay not working"));
        assertTrue(f.matches("why is phonepe refusing"));
        assertTrue(f.matches("my bank app is not working"));
        assertTrue(f.matches("upi not letting me pay"));
    }

    @Test
    public void stepAsideCommandsMatch() {
        assertTrue(f.matches("step aside for payment apps"));
        assertTrue(f.matches("turn on step aside"));
        assertTrue(f.matches("enable stepping aside for payments"));
        assertTrue(f.matches("stop stepping aside"));
        assertTrue(f.matches("dont step aside for payment apps"));
        assertTrue(f.matches("is step aside on"));
        assertTrue(f.matches("that app is a payment app"));
        assertTrue(f.matches("treat this app as a payment app"));
    }

    @Test
    public void unrelatedCommandsDoNotMatch() {
        assertFalse(f.matches("pay ravi 200"));
        assertFalse(f.matches("send money to ravi"));
        assertFalse(f.matches("why cant i pay my electricity bill"));
        assertFalse(f.matches("what is a payment app"));
        assertFalse(f.matches("is github not working"));
        assertFalse(f.matches("send a message to ravi saying meet at 5"));
        assertFalse(f.matches("step aside"));
        assertFalse(f.matches("what time is it"));
        assertFalse(f.matches("is my bank app a payment app"));
        assertFalse(f.matches("why is my bill not showing"));
        assertFalse(f.matches(null));
    }

    @Test
    public void namesTheAppTheOwnerMeans() {
        assertEquals("Google Pay", PayGuardFeature.appNamed("why cant i pay in gpay"));
        assertEquals("Google Pay", PayGuardFeature.appNamed("why cant i pay in google pay"));
        assertEquals("PhonePe", PayGuardFeature.appNamed("phone pe not working"));
        assertEquals("CRED", PayGuardFeature.appNamed("why is cred not working"));
        assertNull(PayGuardFeature.appNamed("why is my credit card not working"));
        assertNull(PayGuardFeature.appNamed("payment app not working"));
    }

    @Test
    public void autoReenableCommands() {
        assertTrue(f.matches("turn screen reading back on automatically"));
        assertTrue(f.matches("dont turn screen reading back on automatically"));
        assertTrue(f.matches("turn off automatic screen reading"));
        assertTrue(f.matches("enable auto screen reading"));
        assertFalse(f.matches("turn screen reading back on"));
        assertFalse(f.matches("turn on screen reading"));
    }
}
