package com.example.voiceassistant.features.focusfilter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class RepeatCallsTest {
    private static final long MIN = 60_000L;

    @Test
    public void secondCallWithinTenMinutesIsARepeat() {
        RepeatCalls r = new RepeatCalls();
        assertFalse(r.missed("+91 98765 43210", "Ravi", 0));
        assertTrue(r.missed("098765 43210", "Ravi", 6 * MIN));
        assertEquals(2, r.count("9876543210", "", 6 * MIN));
    }

    @Test
    public void callsFarApartAreNot() {
        RepeatCalls r = new RepeatCalls();
        assertFalse(r.missed("9876543210", "", 0));
        assertFalse(r.missed("9876543210", "", 11 * MIN));
    }

    @Test
    public void differentCallersAreSeparate() {
        RepeatCalls r = new RepeatCalls();
        assertFalse(r.missed("9876543210", "", 0));
        assertFalse(r.missed("9123456789", "", MIN));
    }

    @Test
    public void hiddenNumbersFallBackToTheName() {
        RepeatCalls r = new RepeatCalls();
        assertFalse(r.missed("", "", 0));
        assertFalse(r.missed("", "", MIN));
        assertFalse(r.missed("", "Amma", 0));
        assertTrue(r.missed("", "amma", MIN));
    }
}
