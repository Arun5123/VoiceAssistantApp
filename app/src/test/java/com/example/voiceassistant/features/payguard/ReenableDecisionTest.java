package com.example.voiceassistant.features.payguard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import static com.example.voiceassistant.features.payguard.ReenableDecision.Verdict.ENABLE;
import static com.example.voiceassistant.features.payguard.ReenableDecision.Verdict.STOP_DONE;
import static com.example.voiceassistant.features.payguard.ReenableDecision.Verdict.STOP_FALLBACK;
import static com.example.voiceassistant.features.payguard.ReenableDecision.Verdict.WAIT;

import org.junit.Test;

public class ReenableDecisionTest {
    private static final long T0 = 1_000_000L;

    private static ReenableDecision.Verdict d(boolean secure, boolean usage, boolean already, boolean pay, boolean known, long now, long lastPay) {
        // a calm run that started long enough ago, unless a payment app is in front
        return ReenableDecision.decide(true, secure, usage, already, pay, known, now, T0, lastPay, pay ? -1 : now - 3_000);
    }

    @Test
    public void neverWhilePaymentAppInFront() {
        assertEquals(WAIT, d(true, true, false, true, true, T0 + 60_000, T0 + 60_000));
        assertEquals(WAIT, d(true, true, false, true, true, T0 + 600_000, T0));
    }

    @Test
    public void waitsFiveSecondsAfterItLeft() {
        assertEquals(WAIT, d(true, true, false, false, true, T0 + 10_000, T0 + 6_000));
        assertEquals(ENABLE, d(true, true, false, false, true, T0 + 11_000, T0 + 6_000));
    }

    @Test
    public void unknownForegroundWaits() {
        assertEquals(WAIT, d(true, true, false, false, false, T0 + 60_000, T0));
    }

    @Test
    public void givesUpAfterThirtyMinutes() {
        assertEquals(STOP_FALLBACK, d(true, true, false, false, true, T0 + ReenableDecision.MAX_WATCH_MS, T0));
        assertEquals(WAIT, d(true, true, false, true, true, T0 + ReenableDecision.MAX_WATCH_MS - 1, T0));
    }

    @Test
    public void missingPermissionFallsBackToTheTapNotice() {
        assertEquals(STOP_FALLBACK, d(false, true, false, false, true, T0 + 60_000, T0));
        assertEquals(STOP_FALLBACK, d(true, false, false, false, true, T0 + 60_000, T0));
        assertFalse(ReenableDecision.canWatch(true, false, true));
        assertFalse(ReenableDecision.canWatch(true, true, false));
        assertFalse(ReenableDecision.canWatch(false, true, true));
        assertTrue(ReenableDecision.canWatch(true, true, true));
    }

    @Test
    public void alreadyOnOrSwitchedOffStops() {
        assertEquals(STOP_DONE, d(true, true, true, false, true, T0 + 60_000, T0));
        assertEquals(STOP_DONE, ReenableDecision.decide(false, true, true, false, false, true, T0 + 60_000, T0, T0, T0 + 57_000));
    }

    @Test
    public void aSingleCalmReadingIsConfirmedBeforeEnabling() {
        // first calm reading long after the last payment sighting (slow ticks): wait for a second reading 3 s later
        assertEquals(WAIT, ReenableDecision.decide(true, true, true, false, false, true, T0 + 400_000, T0, T0 + 370_000,
                T0 + 400_000));
        assertEquals(ENABLE, ReenableDecision.decide(true, true, true, false, false, true, T0 + 403_000, T0, T0 + 370_000,
                T0 + 400_000));
        // no calm run yet
        assertEquals(WAIT, ReenableDecision.decide(true, true, true, false, false, true, T0 + 403_000, T0, T0, -1));
    }

    @Test
    public void backsOffWithTime() {
        assertEquals(3_000, ReenableDecision.nextDelayMs(T0, T0, -1));
        assertEquals(3_000, ReenableDecision.nextDelayMs(T0 + 59_999, T0, -1));
        assertEquals(10_000, ReenableDecision.nextDelayMs(T0 + 60_000, T0, -1));
        assertEquals(10_000, ReenableDecision.nextDelayMs(T0 + 299_999, T0, -1));
        assertEquals(30_000, ReenableDecision.nextDelayMs(T0 + 300_000, T0, -1));
        assertEquals(30_000, ReenableDecision.nextDelayMs(T0 + 1_500_000, T0, -1));
        // a calm reading is always re-checked quickly
        assertEquals(3_000, ReenableDecision.nextDelayMs(T0 + 1_500_000, T0, T0 + 1_500_000));
    }

    /** Runs the watcher loop the way AutoReenable does; the payment app is in front from {@code payFrom} to {@code payTo}. */
    private static long simulate(long payFrom, long payTo, long otpFrom, long otpTo) {
        long now = T0;
        long lastPay = T0;
        long calmSince = -1;
        int ticks = 0;
        while (true) {
            now += ReenableDecision.nextDelayMs(now, T0, calmSince);
            ticks++;
            long t = now - T0;
            boolean inOtp = t >= otpFrom && t < otpTo;
            boolean pay = t >= payFrom && t < payTo && !inOtp;
            if (pay) {
                lastPay = now;
                calmSince = -1;
            } else if (calmSince < 0) {
                calmSince = now;
            }
            ReenableDecision.Verdict v = ReenableDecision.decide(true, true, true, false, pay, true, now, T0, lastPay, calmSince);
            if (v == ENABLE) {
                assertFalse("never while the payment app is in front", pay);
                return t;
            }
            if (v != WAIT) return -1;
            assertTrue(ticks < 1_000);
        }
    }

    @Test
    public void reenablesWithinOneIntervalPlusFiveSecondsOfLeaving() {
        // payment app in front from the start: leaving at various points of each back-off phase
        long[] leaves = {1_000, 7_500, 40_000, 61_000, 125_000, 299_000, 301_000, 900_000, 1_700_000};
        for (long leave : leaves) {
            long at = simulate(0, leave, -1, -1);
            long interval = leave < 60_000 ? 3_000 : leave < 300_000 ? 10_000 : 30_000;
            assertTrue("left at " + leave + ", enabled at " + at, at >= leave && at <= leave + interval + 5_000);
        }
    }

    @Test
    public void sameAsBeforeInTheFirstMinute() {
        // never in front: the old watcher enabled at +6 s (two 3 s ticks); so does this one
        assertEquals(6_000, simulate(-1, -1, -1, -1));
    }

    @Test
    public void quickOtpPeekDuringSlowTicksIsNotEnough() {
        // in the payment app for 10 minutes; a slow tick happens to land on a 4 s look at the messages app
        long at = simulate(0, 600_000, 389_000, 393_000);
        assertTrue("enabled at " + at, at >= 600_000);
    }
}
