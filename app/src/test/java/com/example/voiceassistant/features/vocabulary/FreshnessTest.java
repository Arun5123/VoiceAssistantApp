package com.example.voiceassistant.features.vocabulary;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The 6-hour cache rule. */
public class FreshnessTest {
    private static final long NOW = 1_800_000_000_000L;
    private static final long HOUR = 60 * 60 * 1000L;

    @Test
    public void neverBuiltIsStale() {
        assertTrue(Freshness.stale(0, NOW));
    }

    @Test
    public void freshForSixHours() {
        assertFalse(Freshness.stale(NOW - 5 * HOUR, NOW));
        assertTrue(Freshness.stale(NOW - 6 * HOUR, NOW));
    }

    @Test
    public void clockGoingBackIsStale() {
        assertTrue(Freshness.stale(NOW + HOUR, NOW));
    }

    @Test
    public void failureRetriesInTenMinutes() {
        long builtAt = Freshness.afterFailure(NOW);
        assertFalse(Freshness.stale(builtAt, NOW + 9 * 60 * 1000L));
        assertTrue(Freshness.stale(builtAt, NOW + Freshness.RETRY_MS));
    }
}
