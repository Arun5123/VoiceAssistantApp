package com.example.voiceassistant.features.callanswer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class RingTrackerTest {
    @Test
    public void secondBroadcastOnlyAddsTheNumber() {
        RingTracker t = new RingTracker();
        int gen = t.onRinging(null, 1000);
        assertTrue(gen > 0);
        assertEquals(-1, t.onRinging("+91 98765 43210", 1200));
        assertEquals("+91 98765 43210", t.number());
        assertTrue(t.valid(gen));
    }

    @Test
    public void ownerAnsweringCancelsTheTimer() {
        RingTracker t = new RingTracker();
        int gen = t.onRinging("123456", 0);
        t.onNotRinging();
        assertFalse(t.valid(gen));
        assertEquals("", t.number());
    }

    @Test
    public void callerHangingUpCancelsTheTimer() {
        RingTracker t = new RingTracker();
        int gen = t.onRinging("123456", 0);
        t.onNotRinging();
        assertFalse(t.valid(gen));
        assertFalse(t.isRinging());
    }

    @Test
    public void aNewRingGetsANewGenerationAndTheOldTimerStaysDead() {
        RingTracker t = new RingTracker();
        int first = t.onRinging("111111", 0);
        t.onNotRinging();
        int second = t.onRinging("222222", 50_000);
        assertTrue(second > first);
        assertFalse(t.valid(first));
        assertTrue(t.valid(second));
        assertEquals("222222", t.number());
        assertEquals(50_000, t.since());
    }
}
