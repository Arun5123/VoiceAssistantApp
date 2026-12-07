package com.example.voiceassistant.features.safety;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.safety.FindPhoneGuard.Decision;

import org.junit.Test;

public class FindPhoneGuardTest {
    private static final long T0 = 1_800_000_000_000L;
    private static final long MIN = 60_000L;
    private static final String A = "+91 98765 43210";
    private static final String B = "+919000011111";

    @Test public void rightCodeAllowed() {
        FindPhoneGuard g = new FindPhoneGuard();
        assertEquals(Decision.ALLOW, g.decide(A, true, T0));
        assertEquals(Decision.ALLOW, g.decide(A, true, T0 + 1));
    }

    @Test public void threeWrongBlocksForAnHourAndTellsOnce() {
        FindPhoneGuard g = new FindPhoneGuard();
        assertEquals(Decision.IGNORE, g.decide(A, false, T0));
        assertEquals(Decision.IGNORE, g.decide(A, false, T0 + MIN));
        assertEquals(Decision.BLOCKED_NOW, g.decide(A, false, T0 + 2 * MIN));
        assertTrue(g.isBlocked(A, T0 + 3 * MIN));
        // Blocked: more wrong codes do not tell the owner again, and the right code does nothing.
        assertEquals(Decision.IGNORE, g.decide(A, false, T0 + 3 * MIN));
        assertEquals(Decision.IGNORE, g.decide(A, true, T0 + 4 * MIN));
        assertEquals(Decision.IGNORE, g.decide(A, true, T0 + 2 * MIN + FindPhoneGuard.LOCK_MS - 1));
        // After the hour the number works again.
        assertEquals(Decision.ALLOW, g.decide(A, true, T0 + 2 * MIN + FindPhoneGuard.LOCK_MS));
        assertFalse(g.isBlocked(A, T0 + 2 * MIN + FindPhoneGuard.LOCK_MS));
    }

    @Test public void otherNumberStillWorks() {
        FindPhoneGuard g = new FindPhoneGuard();
        for (int i = 0; i < 3; i++) g.decide(A, false, T0 + i);
        assertTrue(g.isBlocked(A, T0 + 10));
        assertEquals(Decision.ALLOW, g.decide(B, true, T0 + 10));
        assertFalse(g.isBlocked(B, T0 + 10));
    }

    @Test public void sameNumberInAnotherFormatIsTheSameSender() {
        FindPhoneGuard g = new FindPhoneGuard();
        g.decide("+91 98765 43210", false, T0);
        g.decide("09876543210", false, T0 + 1);
        assertEquals(Decision.BLOCKED_NOW, g.decide("9876543210", false, T0 + 2));
    }

    @Test public void wrongCodesOutsideTheWindowDoNotAddUp() {
        FindPhoneGuard g = new FindPhoneGuard();
        g.decide(A, false, T0);
        g.decide(A, false, T0 + MIN);
        assertEquals(Decision.IGNORE, g.decide(A, false, T0 + FindPhoneGuard.WINDOW_MS + MIN));
        assertFalse(g.isBlocked(A, T0 + FindPhoneGuard.WINDOW_MS + MIN));
    }

    @Test public void rightCodeClearsTheCount() {
        FindPhoneGuard g = new FindPhoneGuard();
        g.decide(A, false, T0);
        g.decide(A, false, T0 + 1);
        assertEquals(Decision.ALLOW, g.decide(A, true, T0 + 2));
        assertEquals(Decision.IGNORE, g.decide(A, false, T0 + 3));
        assertEquals(Decision.IGNORE, g.decide(A, false, T0 + 4));
        assertEquals(Decision.BLOCKED_NOW, g.decide(A, false, T0 + 5));
    }

    @Test public void survivesSaveAndLoad() {
        FindPhoneGuard g = new FindPhoneGuard();
        g.decide(A, false, T0);
        g.decide(A, false, T0 + 1);
        FindPhoneGuard back = FindPhoneGuard.parse(g.serialize());
        assertEquals(Decision.BLOCKED_NOW, back.decide(A, false, T0 + 2));
        FindPhoneGuard again = FindPhoneGuard.parse(back.serialize());
        assertTrue(again.isBlocked(A, T0 + 3));
        assertEquals(Decision.IGNORE, again.decide(A, true, T0 + 3));
    }

    @Test public void damagedStateStartsFresh() {
        FindPhoneGuard g = FindPhoneGuard.parse("junk\n9876543210|x|1,2\n|5|\n");
        assertEquals(Decision.ALLOW, g.decide(A, true, T0));
        assertEquals(Decision.ALLOW, FindPhoneGuard.parse(null).decide(A, true, T0));
    }

    @Test public void clockSetBackNeverBlocksLongerThanAnHour() {
        FindPhoneGuard g = FindPhoneGuard.parse("9876543210|" + (T0 + 10 * FindPhoneGuard.LOCK_MS) + "|\n");
        assertEquals(Decision.IGNORE, g.decide(A, true, T0));
        assertEquals(Decision.ALLOW, g.decide(A, true, T0 + FindPhoneGuard.LOCK_MS));
    }

    @Test public void unknownAndNamedSenders() {
        FindPhoneGuard g = new FindPhoneGuard();
        for (int i = 0; i < 2; i++) g.decide(null, false, T0 + i);
        assertEquals(Decision.BLOCKED_NOW, g.decide("", false, T0 + 3));
        assertEquals(Decision.ALLOW, g.decide("VK-JARVIS", true, T0 + 4));
    }

    @Test public void memoryStaysSmall() {
        FindPhoneGuard g = new FindPhoneGuard();
        for (int i = 0; i < 200; i++) g.decide("+91900000" + String.format("%04d", i), false, T0 + i);
        assertTrue(g.serialize().split("\n").length <= FindPhoneGuard.MAX_NUMBERS);
    }

    @Test public void blockedNumbersKeptWhenTrimming() {
        FindPhoneGuard g = new FindPhoneGuard();
        for (int i = 0; i < 3; i++) g.decide(A, false, T0 + i);
        for (int i = 0; i < 200; i++) g.decide("+91900000" + String.format("%04d", i), false, T0 + 10 + i);
        assertTrue(g.isBlocked(A, T0 + 500));
    }
}
