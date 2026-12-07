package com.example.voiceassistant.features.health;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class StepLedgerTest {
    @Test
    public void firstReadingStartsAtZero() {
        StepLedger l = new StepLedger();
        assertEquals(0, l.update(100, 600, 50_000));
        assertTrue(l.partial());
        assertEquals(1200, l.update(100, 700, 51_200));
    }

    @Test
    public void midnightSnapshotSplitsDays() {
        StepLedger l = new StepLedger();
        l.update(100, 5, 10_000);
        l.update(100, 1200, 18_000);
        // 00:05 snapshot next day: the evening steps go to yesterday
        assertEquals(0, l.update(101, 5, 18_500));
        assertFalse(l.partial());
        assertEquals(8_500, l.yesterday(101));
        assertEquals(3_000, l.update(101, 600, 21_500));
    }

    @Test
    public void rebootDuringDayKeepsSteps() {
        StepLedger l = new StepLedger();
        l.update(100, 5, 10_000);
        l.update(100, 600, 14_000);   // 4000 today
        assertEquals(4_300, l.update(100, 700, 300)); // rebooted, 300 since boot
        assertEquals(5_000, l.update(100, 800, 1_000));
    }

    @Test
    public void missedDays() {
        StepLedger l = new StepLedger();
        l.update(100, 5, 10_000);
        l.update(103, 900, 12_000);
        assertEquals(0, l.today());
        assertEquals(-1, l.yesterday(103));
        assertTrue(l.partial());
    }

    @Test
    public void ignoresBadReadings() {
        StepLedger l = new StepLedger();
        l.update(100, 5, 10_000);
        l.update(100, 60, 10_500);
        assertEquals(500, l.update(100, 61, -1));
        assertEquals(500, l.update(99, 61, 99_999));
    }
}
