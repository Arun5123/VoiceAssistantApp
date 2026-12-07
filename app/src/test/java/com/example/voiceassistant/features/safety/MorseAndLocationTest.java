package com.example.voiceassistant.features.safety;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

public class MorseAndLocationTest {
    private static final long U = MorseSos.UNIT_MS;

    @Test public void singleSos() {
        long[] p = MorseSos.pattern(1);
        assertArrayEquals(new long[]{
                U, U, U, U, U, 3 * U,                       // S + letter gap
                3 * U, U, 3 * U, U, 3 * U, 3 * U,           // O + letter gap
                U, U, U, U, U}, p);                         // S
        assertEquals(17, p.length);
    }

    @Test public void threeRepeatsWithWordGaps() {
        long[] p = MorseSos.pattern(3);
        assertEquals(17 * 3 + 2, p.length);
        assertEquals(7 * U, p[17]);
        assertEquals(1, p.length % 2); // starts and ends with "on"
        assertEquals(3 * (27 * U) + 2 * 7 * U, MorseSos.totalMs(p));
    }

    @Test public void bestFixPrefersAccurateFreshOne() {
        long now = 1_000_000_000L;
        LocationFix staleAccurate = new LocationFix(1, 1, 5, now - 10 * 60_000);
        LocationFix freshCoarse = new LocationFix(2, 2, 900, now - 5_000);
        LocationFix freshGps = new LocationFix(3, 3, 12, now - 20_000);
        assertSame(freshGps, LocationFix.best(Arrays.asList(staleAccurate, freshCoarse, freshGps), now));
    }

    @Test public void bestFixFallsBackToNewestStale() {
        long now = 1_000_000_000L;
        LocationFix old = new LocationFix(1, 1, 5, now - 60 * 60_000);
        LocationFix newer = new LocationFix(2, 2, 50, now - 10 * 60_000);
        assertSame(newer, LocationFix.best(Arrays.asList(old, newer), now));
        assertNull(LocationFix.best(Collections.emptyList(), now));
    }

    @Test public void unknownAccuracyLosesToKnown() {
        long now = 1_000_000_000L;
        LocationFix unknown = new LocationFix(1, 1, 0, now);
        LocationFix known = new LocationFix(2, 2, 2000, now);
        assertSame(known, LocationFix.best(Arrays.asList(unknown, known), now));
    }

    @Test public void mapsLink() {
        assertEquals("https://maps.google.com/?q=-1.500000,80.123457",
                new LocationFix(-1.5, 80.1234567, 0, 0).mapsLink());
    }
}
