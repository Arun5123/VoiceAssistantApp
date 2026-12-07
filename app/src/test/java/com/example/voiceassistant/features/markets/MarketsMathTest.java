package com.example.voiceassistant.features.markets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.trader.Tick;

import org.junit.Test;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Currency maths, gold and silver conversions, staleness, parsers. */
public class MarketsMathTest {

    @Test
    public void rupeeChange() {
        assertEquals(0.3, FxMath.changePct(92.57, 92.29), 0.01);
        assertTrue(Double.isNaN(FxMath.changePct(92.5, Double.NaN)));
        assertEquals("weaker", FxMath.direction(0.3));
        assertEquals("stronger", FxMath.direction(-0.3));
        assertEquals("flat", FxMath.direction(0.01));
        assertEquals("unknown", FxMath.direction(Double.NaN));
    }

    @Test
    public void yahooSymbols() {
        assertEquals("INR=X", FxMath.yahooSymbol("USD"));
        assertEquals("EURINR=X", FxMath.yahooSymbol("EUR"));
    }

    @Test
    public void ratesFromTicks() {
        Map<String, Tick> t = new LinkedHashMap<>();
        t.put("INR=X", Tick.of("INR=X", 92.51, 92.29));
        t.put("EURINR=X", Tick.of("EURINR=X", 101.05, 100.46));
        t.put("DX-Y.NYB", Tick.of("DX-Y.NYB", 104.1, 104.4));
        List<FxRate> r = FxMath.fromTicks(t);
        assertEquals(3, r.size());
        assertEquals("USD", r.get(0).code);
        assertTrue(r.get(0).changePct() > 0);
        assertTrue(r.get(2).index());
    }

    @Test
    public void erApiReplyAndYesterday() {
        String json = "{\"result\":\"success\",\"base_code\":\"INR\",\"rates\":{\"INR\":1,\"AED\":0.039754,\"USD\":0.010824,\"EUR\":0.0099}}";
        Map<String, Double> today = FxMath.parseErApi(json);
        assertEquals(92.39, today.get("USD"), 0.05);
        assertEquals(25.15, today.get("AED"), 0.05);
        assertFalse(today.containsKey("GBP"));
        Map<String, Double> y = new LinkedHashMap<>();
        y.put("USD", 92.0);
        List<FxRate> rates = FxMath.fromErApi(today, y);
        assertEquals(0.42, rates.get(0).changePct(), 0.05);
        assertTrue(Double.isNaN(rates.get(1).changePct())); // no yesterday stored for the others
        assertTrue(FxMath.parseErApi("{\"result\":\"error\"}").isEmpty());
        assertTrue(FxMath.parseErApi(null).isEmpty());
    }

    @Test
    public void dailySnapshotRoundTrip() {
        Map<String, Double> m = new LinkedHashMap<>();
        m.put("USD", 92.5);
        m.put("EUR", 101.25);
        Map<String, Double> back = FxMath.decodeDay(FxMath.encodeDay(m));
        assertEquals(m, back);
        assertTrue(FxMath.decodeDay("garbage;=;X=notanumber").isEmpty());
    }

    @Test
    public void historyKeepsThirtyDays() {
        Map<String, String> h = new LinkedHashMap<>();
        for (int d = 1; d <= 40; d++) h.put(String.format("2026-11-%02d", Math.min(d, 28)) + (d > 28 ? "x" + d : ""), "USD=1");
        Map<String, String> back = MarketsStore.history(MarketsStore.encodeHistory(h));
        assertEquals(30, back.size());
    }

    @Test
    public void goldConversions() {
        // 2,000 dollars an ounce at 83 rupees: 2000 * 83 / 31.1034768 = 5337.0 a gram, 53,370 for 10 g
        assertEquals(53370.0, MetalMath.indiaGold10g(2000, 83), 5);
        assertEquals(53370.0 * 0.916, MetalMath.carat22(MetalMath.indiaGold10g(2000, 83)), 5);
        assertEquals(0.916, MetalMath.PURITY_22K, 0.0001);
        assertEquals(236.1, MetalMath.dubaiGoldGram(2000, 3.6725), 0.1);
        assertEquals(30 * 83 / 31.1034768 * 1000, MetalMath.indiaSilverKg(30, 83), 0.5);
    }

    @Test
    public void rowsAndFlags() {
        List<MetalRow> rows = MetalMath.rows(2000, 1980, 30, 29.5, 83, 3.6725);
        assertEquals(6, rows.size());
        for (MetalRow m : rows) assertEquals(m.region + m.metal, !m.region.equals("USA"), m.estimated);
        MarketsSnapshot s = MarketsSnapshot.empty().withMetals(rows, 1);
        assertEquals(1.01, s.metal("GOLD", "INDIA").changePct(), 0.02);
        assertEquals(1.01, s.metal("GOLD", "USA").changePct(), 0.02);
        assertNotNull(s.metal("SILVER", "DUBAI"));
        assertNull(s.metal("SILVER", "MARS"));
    }

    @Test
    public void rowsWithoutTheRupeeRateLeaveIndiaOut() {
        List<MetalRow> rows = MetalMath.rows(2000, Double.NaN, 30, Double.NaN, Double.NaN, Double.NaN);
        for (MetalRow m : rows) assertFalse(m.region.equals("INDIA"));
        assertEquals(4, rows.size());
        assertTrue(Double.isNaN(rows.get(0).changePct()));
        assertTrue(MetalMath.rows(Double.NaN, Double.NaN, Double.NaN, Double.NaN, 83, 3.67).isEmpty());
    }

    private static long ist(int y, int mo, int d, int h, int mi) {
        return ZonedDateTime.of(y, mo, d, h, mi, 0, 0, ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli();
    }

    @Test
    public void staleness() {
        long wed = ist(2026, 12, 2, 14, 0);
        assertTrue(Staleness.rates(0, wed));
        assertFalse(Staleness.rates(wed - 3 * 3_600_000L, wed));
        assertTrue(Staleness.rates(wed - 7 * 3_600_000L, wed));
        assertFalse(Staleness.breakouts(wed - 20 * 3_600_000L, wed));
        assertTrue(Staleness.breakouts(wed - 31 * 3_600_000L, wed));
        long sat = ist(2026, 12, 5, 11, 0);
        assertFalse(Staleness.rates(sat - 20 * 3_600_000L, sat)); // Friday's evening still counts over the weekend
        assertFalse(Staleness.breakouts(ist(2026, 12, 4, 16, 0), ist(2026, 12, 7, 8, 0))); // Monday early morning
        assertTrue(Staleness.breakouts(ist(2026, 12, 4, 16, 0), ist(2026, 12, 7, 12, 0)));
    }

    @Test
    public void snapshotFlagsFollowTheClock() {
        long wed = ist(2026, 12, 2, 14, 0);
        MarketsSnapshot s = MarketsSnapshot.empty().withFx(MetalFx.one(), wed - 3_600_000L).staleAt(wed);
        assertFalse(s.fxStale);
        assertTrue(s.metalsStale);
        assertTrue(s.indiaStale);
        assertNotNull(s.dollar());
        assertFalse(s.isEmpty());
    }

    private static final class MetalFx {
        static List<FxRate> one() {
            List<FxRate> l = new java.util.ArrayList<>();
            l.add(new FxRate("USD", 92.5, 92.0, "x"));
            return l;
        }
    }
}
