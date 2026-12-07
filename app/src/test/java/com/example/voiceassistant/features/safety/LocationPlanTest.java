package com.example.voiceassistant.features.safety;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** The SOS location fallback chain and the one follow-up text. */
public class LocationPlanTest {
    private static final long NOW = 1_793_347_200_000L;
    private static final List<LocationFix> NONE = Collections.emptyList();

    private static LocationFix fix(double lat, float acc, long ageMs) {
        return new LocationFix(lat, 80.27, acc, NOW - ageMs);
    }

    @Test public void freshFixWins() {
        LocationFix fresh = fix(13.08, 15, 5_000);
        LocationFix last = fix(13.00, 5, 5 * 60_000);
        LocationFix saved = fix(12.90, 5, 10 * 60_000);
        LocationPlan.Choice c = LocationPlan.choose(Arrays.asList(fresh), Arrays.asList(last), saved, NOW);
        assertSame(fresh, c.fix);
        assertEquals(LocationPlan.Source.FRESH, c.source);
        assertFalse(c.stale(NOW));
    }

    @Test public void sharperRecentLastKnownBeatsCoarseFresh() {
        LocationFix fresh = fix(13.08, 900, 5_000);
        LocationFix last = fix(13.00, 8, 40_000);
        LocationPlan.Choice c = LocationPlan.choose(Arrays.asList(fresh), Arrays.asList(last), null, NOW);
        assertSame(last, c.fix);
        assertEquals(LocationPlan.Source.LAST_KNOWN, c.source);
    }

    @Test public void recentLastKnownBeatsOldSaved() {
        LocationFix last = fix(13.00, 30, 60_000);
        LocationFix saved = fix(12.90, 5, 60 * 60_000);
        LocationPlan.Choice c = LocationPlan.choose(NONE, Arrays.asList(last), saved, NOW);
        assertSame(last, c.fix);
        assertEquals(LocationPlan.Source.LAST_KNOWN, c.source);
    }

    @Test public void locationOffFallsBackToSaved() {
        // Location switched off: Android returns nothing, only Jarvis's cache is left.
        LocationFix saved = fix(12.90, 20, 3 * 60 * 60_000);
        LocationPlan.Choice c = LocationPlan.choose(NONE, NONE, saved, NOW);
        assertSame(saved, c.fix);
        assertEquals(LocationPlan.Source.SAVED, c.source);
        assertTrue(c.stale(NOW));
    }

    @Test public void newerSavedBeatsOlderLastKnown() {
        LocationFix last = fix(13.00, 5, 2 * 60 * 60_000);
        LocationFix saved = fix(12.90, 50, 20 * 60_000);
        assertSame(saved, LocationPlan.choose(NONE, Arrays.asList(last), saved, NOW).fix);
    }

    @Test public void staleLastKnownNewerThanSavedIsUsed() {
        LocationFix last = fix(13.00, 5, 20 * 60_000);
        LocationFix saved = fix(12.90, 5, 2 * 60 * 60_000);
        LocationPlan.Choice c = LocationPlan.choose(NONE, Arrays.asList(last), saved, NOW);
        assertSame(last, c.fix);
        assertEquals(LocationPlan.Source.LAST_KNOWN, c.source);
    }

    @Test public void nothingAtAll() {
        LocationPlan.Choice c = LocationPlan.choose(null, null, null, NOW);
        assertNull(c.fix);
        assertEquals(LocationPlan.Source.NONE, c.source);
        assertTrue(c.stale(NOW));
    }

    @Test public void followUpNeededOnlyForMissingOldOrCoarse() {
        assertTrue(LocationPlan.needsFollowUp(null, NOW));
        assertTrue(LocationPlan.needsFollowUp(fix(13, 10, 30 * 60_000), NOW));
        assertTrue(LocationPlan.needsFollowUp(fix(13, 900, 10_000), NOW));
        assertTrue(LocationPlan.needsFollowUp(fix(13, 0, 10_000), NOW));
        assertFalse(LocationPlan.needsFollowUp(fix(13, 12, 10_000), NOW));
    }

    @Test public void worthUpdate() {
        LocationFix old = fix(13.0, 10, 40 * 60_000);
        LocationFix coarse = fix(13.0, 800, 5_000);
        LocationFix gps = fix(13.0005, 12, 1_000);
        // Any current fix beats nothing or an old one.
        assertTrue(LocationPlan.worthUpdate(null, coarse, NOW));
        assertTrue(LocationPlan.worthUpdate(old, coarse, NOW));
        // A sharp fix beats a coarse one at the same place.
        assertTrue(LocationPlan.worthUpdate(coarse, gps, NOW));
        // Same quality, same place: no second text.
        assertFalse(LocationPlan.worthUpdate(gps, fix(13.0006, 15, 0), NOW));
        // An old candidate is never sent as an "update".
        assertFalse(LocationPlan.worthUpdate(null, old, NOW));
        assertFalse(LocationPlan.worthUpdate(coarse, null, NOW));
    }

    @Test public void movedFarIsWorthUpdate() {
        LocationFix sent = fix(13.00, 40, 30_000);
        LocationFix moved = fix(13.01, 40, 1_000); // about 1.1 km north
        assertTrue(LocationPlan.worthUpdate(sent, moved, NOW));
    }

    @Test public void holdForSharperFix() {
        assertEquals(0, LocationPlan.holdMs(fix(13, 20, 0)));
        assertTrue(LocationPlan.holdMs(fix(13, 900, 0)) > 0);
        assertTrue(LocationPlan.holdMs(fix(13, 0, 0)) > 0);
    }

    @Test public void distance() {
        double d = LocationPlan.distanceM(new LocationFix(13.0, 80.0, 0, 1), new LocationFix(13.01, 80.0, 0, 1));
        assertTrue(d > 1_100 && d < 1_120);
    }

    @Test public void plausible() {
        assertTrue(LocationPlan.plausible(fix(13, 10, 0)));
        assertFalse(LocationPlan.plausible(null));
        assertFalse(LocationPlan.plausible(new LocationFix(0, 0, 10, NOW)));
        assertFalse(LocationPlan.plausible(new LocationFix(Double.NaN, 80, 10, NOW)));
        assertFalse(LocationPlan.plausible(new LocationFix(13, 80, 10, 0)));
        assertFalse(LocationPlan.plausible(new LocationFix(95, 80, 10, NOW)));
    }

    @Test public void keeperRefreshDue() {
        assertTrue(LocationKeeper.refreshDue(null, NOW));
        assertTrue(LocationKeeper.refreshDue(fix(13, 10, LocationKeeper.REFRESH_MS), NOW));
        assertFalse(LocationKeeper.refreshDue(fix(13, 10, 5 * 60_000), NOW));
    }
}
