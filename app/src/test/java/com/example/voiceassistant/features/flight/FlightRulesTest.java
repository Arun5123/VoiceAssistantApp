package com.example.voiceassistant.features.flight;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.utils.Secrets;

import org.junit.Test;

public class FlightRulesTest {
    @Test
    public void hashIsSaltedStableAndShort() {
        String a = FlightRules.hash("s1", "Call Ravi!");
        assertEquals(a, FlightRules.hash("s1", "call ravi"));
        assertNotEquals(a, FlightRules.hash("s2", "call ravi"));
        assertEquals(8, a.length());
    }

    @Test
    public void safeTextHidesSecretsAndScrubs() {
        assertEquals(Secrets.HIDDEN, FlightRules.safeText("my cvv is 123"));
        String s = FlightRules.safeText("mail ravi@example.com about 9876543210");
        assertFalse(s, s.contains("ravi@example.com"));
        assertFalse(s, s.contains("9876543210"));
        assertNull(FlightRules.safeText("   "));
        assertTrue(FlightRules.safeText(new String(new char[500]).replace('\0', 'a')).length() <= 200);
    }

    @Test
    public void debugSwitchRunsOutAfterADay() {
        long now = 1_000_000L;
        long until = FlightRules.debugTextUntil(now);
        assertTrue(FlightRules.debugTextOn(until, now + 1));
        assertFalse(FlightRules.debugTextOn(until, until));
        assertFalse(FlightRules.debugTextOn(0, now));
        // A clock set back cannot stretch the switch past 24 h.
        assertFalse(FlightRules.debugTextOn(now + 3 * FlightRules.DEBUG_TEXT_MS, now));
    }

    @Test
    public void corrections() {
        FlightRecord prev = FlightRecord.command(1_000, false, 2, "h", null);
        for (String s : new String[]{"no I said call ravi", "I meant the other one", "that's not what I asked", "not that one", "nope, I said amma"}) {
            assertTrue(s, FlightRules.isCorrection(prev, s, 5_000));
        }
        for (String s : new String[]{"no", "yes", "call ravi", "nothing", "note that down"}) {
            assertFalse(s, FlightRules.isCorrection(prev, s, 5_000));
        }
        assertFalse(FlightRules.isCorrection(prev, "no I said call ravi", 1_000 + FlightRules.REPEAT_WINDOW_MS + 1));
    }

    @Test
    public void stackIsScrubbed() {
        RuntimeException e = new RuntimeException("outer", new IllegalArgumentException("pin 4821 for ravi@example.com"));
        String s = FlightRules.stack(e);
        assertTrue(s, s.contains("caused by java.lang.IllegalArgumentException"));
        assertFalse(s, s.contains("ravi@example.com"));
        assertTrue(s.length() <= 3000);
    }
}
