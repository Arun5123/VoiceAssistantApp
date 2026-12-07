package com.example.voiceassistant.features.markets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/** Breakout rules on synthetic candles. */
public class BreakoutRulesTest {

    /** {@code days} quiet days around 100 (high 101, close 100, volume 1000), then the last day given. */
    static Candles series(int days, double open, double high, double close, double volume) {
        List<double[]> rows = new ArrayList<>();
        List<Long> times = new ArrayList<>();
        for (int i = 0; i < days; i++) {
            rows.add(new double[]{100, 101, 99, 100, 1000});
            times.add(1_700_000_000L + i * 86_400L);
        }
        rows.add(new double[]{open, high, Math.min(open, close) - 0.5, close, volume});
        times.add(1_700_000_000L + days * 86_400L);
        return new Candles("TEST.NS", "Test Ltd", 0, rows, times);
    }

    @Test
    public void closeAboveTwentyDayHighOnVolumeIsABreakout() {
        Breakout b = BreakoutRules.evaluate("IN", "TEST.NS", "Test", series(40, 100.5, 104, 103.5, 2000), 1.0);
        assertNotNull(b);
        assertTrue(b.has(Breakout.RANGE));
        assertFalse(b.has(Breakout.GAP));
        assertEquals(2.0, b.volumeRatio, 0.001);
        assertEquals(3.5, b.dayPct, 0.001);
    }

    @Test
    public void thinVolumeIsNoBreakout() {
        assertNull(BreakoutRules.evaluate("IN", "TEST.NS", "Test", series(40, 100.5, 104, 103.5, 1400), 1.0));
    }

    @Test
    public void closeBelowTheRangeHighIsNoBreakout() {
        assertNull(BreakoutRules.evaluate("IN", "TEST.NS", "Test", series(40, 100, 105, 100.5, 5000), 1.0));
    }

    @Test
    public void intradayVolumeIsScaledBySessionFraction() {
        // half the session gone and already 1,000 = 2x the pace of the average day (1,000 full day): pass at 0.5, fail at 1.0
        Candles c = series(40, 100.5, 104, 103.5, 800);
        assertNull(BreakoutRules.evaluate("IN", "T", "T", c, 1.0));
        assertNotNull(BreakoutRules.evaluate("IN", "T", "T", c, 0.5));
    }

    @Test
    public void newFiftyTwoWeekHighNeedsAYearOfHistory() {
        Candles longer = series(230, 100.2, 103, 102.9, 900);
        Breakout b = BreakoutRules.evaluate("US", "TEST", "Test", longer, 1.0);
        assertNotNull(b);
        assertTrue(b.has(Breakout.HIGH52));
        assertFalse(b.has(Breakout.RANGE)); // volume too low for the range signal
        assertNull(BreakoutRules.evaluate("US", "TEST", "Test", series(100, 100.2, 103, 102.9, 900), 1.0)); // too short a history
    }

    @Test
    public void gapUpOverTwoPercentThatHoldsIsASignal() {
        Breakout b = BreakoutRules.evaluate("IN", "T", "T", series(30, 103, 103.5, 103.2, 900), 1.0);
        assertNotNull(b);
        assertTrue(b.has(Breakout.GAP));
        assertEquals(3.0, b.gapPct, 0.001);
    }

    @Test
    public void gapThatFadesIsNotASignal() {
        assertNull(BreakoutRules.evaluate("IN", "T", "T", series(30, 103, 103.5, 100.5, 900), 1.0));
    }

    @Test
    public void tooLittleHistoryGivesNothing() {
        assertNull(BreakoutRules.evaluate("IN", "T", "T", series(10, 103, 110, 109, 9000), 1.0));
    }

    @Test
    public void rankKeepsTheStrongestTen() {
        List<Breakout> all = new ArrayList<>();
        for (int i = 0; i < 15; i++) {
            List<String> sig = new ArrayList<>();
            sig.add(Breakout.RANGE);
            all.add(new Breakout("IN", "S" + i + ".NS", "S" + i, sig, i, 100, 1, 2, 0));
        }
        List<Breakout> top = BreakoutRules.rank(all, BreakoutRules.TOP);
        assertEquals(10, top.size());
        assertEquals("S14.NS", top.get(0).symbol);
        assertEquals("S5.NS", top.get(9).symbol);
    }

    @Test
    public void moreSignalsScoreHigher() {
        Breakout one = BreakoutRules.evaluate("IN", "T", "T", series(30, 100.5, 104, 103.5, 2000), 1.0);
        Breakout two = BreakoutRules.evaluate("IN", "T", "T", series(30, 103, 106, 105.5, 2000), 1.0);
        assertTrue(two.score > one.score);
        assertEquals(2, two.signals.size());
    }
}
