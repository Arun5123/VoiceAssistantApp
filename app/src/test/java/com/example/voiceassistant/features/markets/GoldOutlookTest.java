package com.example.voiceassistant.features.markets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** COMEX gold in dollars and rupees, landed price, and the quick-reference direction. */
public class GoldOutlookTest {

    @Test
    public void rupeesFromComex() {
        GoldOutlook g = GoldOutlook.of(2650, 2600, 84.5, 0.2);
        // 2650 * 84.5 / 31.1034768 * 10
        assertEquals(71993.4, g.comexInrPer10g, 1);
        assertEquals(1.923, g.comexPct, 0.01);
        // (1.01923 * 1.002 - 1) * 100
        assertEquals(2.127, g.inrPct, 0.01);
        assertEquals(g.comexInrPer10g * 1.06 * 1.03, g.landed24, 0.01);
        assertEquals(g.landed24 * 0.916, g.landed22, 0.01);
    }

    @Test
    public void quickReference() {
        assertEquals(GoldOutlook.Direction.STRONG_UP, GoldOutlook.direction(1.5, 0.3));
        assertEquals(GoldOutlook.Direction.UP_SMALLER, GoldOutlook.direction(1.5, -0.3));
        assertEquals(GoldOutlook.Direction.UP, GoldOutlook.direction(1.5, 0.01));
        assertEquals(GoldOutlook.Direction.STRONG_DOWN, GoldOutlook.direction(-2, -0.4));
        assertEquals(GoldOutlook.Direction.DOWN_SMALLER, GoldOutlook.direction(-2, 0.4));
        assertEquals(GoldOutlook.Direction.DOWN, GoldOutlook.direction(-2, Double.NaN));
        assertEquals(GoldOutlook.Direction.SLIGHT_UP, GoldOutlook.direction(0.05, 0.3));
        assertEquals(GoldOutlook.Direction.SLIGHT_DOWN, GoldOutlook.direction(0.05, -0.3));
        assertEquals(GoldOutlook.Direction.FLAT, GoldOutlook.direction(0.05, 0.01));
        assertEquals(GoldOutlook.Direction.UNKNOWN, GoldOutlook.direction(Double.NaN, 0.3));
    }

    @Test
    public void missingInputs() {
        assertNull(GoldOutlook.of(Double.NaN, 2600, 84, 0));
        GoldOutlook noFx = GoldOutlook.of(2650, Double.NaN, Double.NaN, Double.NaN);
        assertTrue(Double.isNaN(noFx.comexInrPer10g));
        assertTrue(Double.isNaN(noFx.landed24));
        assertEquals(GoldOutlook.Direction.UNKNOWN, noFx.direction);
        for (GoldOutlook.Direction d : GoldOutlook.Direction.values()) {
            assertFalse(GoldOutlook.says(d, false).isEmpty());
            assertFalse(GoldOutlook.says(d, true).isEmpty());
        }
    }
}
