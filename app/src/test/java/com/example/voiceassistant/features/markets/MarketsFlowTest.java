package com.example.voiceassistant.features.markets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.trader.NseCalendar;

import org.junit.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Parsers, the scan loop, the schedule, the stored form and the wording. */
public class MarketsFlowTest {

    private static final String CHART = "{\"chart\":{\"result\":[{\"meta\":{\"currency\":\"INR\",\"symbol\":\"RELIANCE.NS\",\"regularMarketTime\":1796119085,"
            + "\"longName\":\"Reliance Industries Limited\"},\"timestamp\":[1796000000,1796086400,1796172800],"
            + "\"indicators\":{\"quote\":[{\"open\":[10,11,null],\"high\":[12,12,13],\"low\":[9,10,11],\"close\":[11,11.5,12.5],\"volume\":[100,null,300]}]}}],\"error\":null}}";

    @Test
    public void chartParsesAndDropsDaysWithMissingNumbers() {
        Candles c = Candles.parse(CHART);
        assertNotNull(c);
        assertEquals(1, c.size()); // day 2 has no volume, day 3 no open
        assertEquals("RELIANCE.NS", c.symbol);
        assertEquals("Reliance Industries Limited", c.name);
        assertEquals(11.0, c.close[0], 0.0);
        assertNull(Candles.parse("{\"chart\":{\"result\":null,\"error\":{\"code\":\"Not Found\"}}}"));
        assertNull(Candles.parse(null));
        assertNull(Candles.parse("<html>"));
    }

    @Test
    public void nifty200ListNeedsAboutTwoHundred() {
        StringBuilder sb = new StringBuilder("Company Name,Industry,Symbol,Series,ISIN Code\n");
        for (int i = 0; i < 200; i++) sb.append("Company ").append(i).append(" Ltd.,Services,SYM").append(i).append(",EQ,INE00").append(i).append("\n");
        List<String[]> rows = MarketsData.parseNifty200(sb.toString());
        assertEquals(200, rows.size());
        assertEquals("SYM0.NS", rows.get(0)[0]);
        assertEquals("Company 0", rows.get(0)[1]);
        assertTrue(MarketsData.parseNifty200("Company Name,Industry,Symbol,Series,ISIN Code\nA Ltd.,x,A,EQ,I\n").isEmpty());
        assertTrue(MarketsData.parseNifty200("<html>").isEmpty());
        assertTrue(MarketsData.parseNifty200(null).isEmpty());
        assertEquals(200, MarketsData.decodeUniverse(MarketsData.encodeUniverse(rows)).size());
    }

    @Test
    public void usUniverseIsAboutAHundredUniqueSymbols() {
        List<String> s = UsUniverse.symbols();
        assertTrue("size " + s.size(), s.size() >= 95 && s.size() <= 105);
        assertEquals(s.size(), new java.util.HashSet<>(s).size());
    }

    // ------------------------------------------------------------------ scan loop

    private static Candles candlesFor(String symbol, boolean breakout, long lastDay) {
        List<double[]> rows = new ArrayList<>();
        List<Long> times = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            rows.add(new double[]{100, 101, 99, 100, 1000});
            times.add(lastDay - (40 - i) * 86_400L);
        }
        rows.add(breakout ? new double[]{100.5, 104, 100, 103.5, 2500} : new double[]{100, 101, 99, 100, 1000});
        times.add(lastDay);
        return new Candles(symbol, symbol, 0, rows, times);
    }

    private static final long NOON_IST_WED = ZonedDateTime.of(2026, 12, 2, 18, 0, 0, 0, ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli();
    private static final long WED_EPOCH = ZonedDateTime.of(2026, 12, 2, 10, 0, 0, 0, ZoneId.of("Asia/Kolkata")).toInstant().getEpochSecond();

    private static List<String[]> universe(int n) {
        List<String[]> u = new ArrayList<>();
        for (int i = 0; i < n; i++) u.add(new String[]{"S" + i + ".NS", "Share " + i});
        return u;
    }

    @Test
    public void scanFindsBreakoutsPausesAndRanksThem() {
        List<Long> pauses = new ArrayList<>();
        MarketsScan.Result r = MarketsScan.run("IN", universe(60), s -> candlesFor(s, s.equals("S3.NS") || s.equals("S40.NS"), WED_EPOCH), NOON_IST_WED, pauses::add);
        assertTrue(r.usable());
        assertEquals(2, r.top.size());
        assertEquals("close", r.kind);
        assertEquals(LocalDate.of(2026, 12, 2), r.sessionDay);
        assertEquals(59, pauses.size());
        assertTrue(pauses.contains(MarketsScan.BATCH_PAUSE_MS));
        assertTrue(pauses.contains(MarketsScan.GAP_MS));
    }

    @Test
    public void scanStopsWhenTheSourceKeepsFailingAndRestsOnce() {
        List<Long> pauses = new ArrayList<>();
        MarketsScan.Result r = MarketsScan.run("IN", universe(60), s -> null, NOON_IST_WED, pauses::add);
        assertTrue(r.aborted);
        assertFalse(r.usable());
        assertTrue(pauses.contains(MarketsScan.REST_MS));
        assertTrue(r.tried <= MarketsScan.ABORT_AFTER);
    }

    @Test
    public void scanWithTooManyGapsIsNotTrusted() {
        int[] n = {0};
        MarketsScan.Result r = MarketsScan.run("IN", universe(20), s -> n[0]++ % 2 == 0 ? candlesFor(s, true, WED_EPOCH) : null, NOON_IST_WED, ms -> { });
        assertFalse(r.aborted);
        assertEquals(10, r.failed);
        assertFalse(r.usable()); // half the shares unread: the list would mislead
    }

    @Test
    public void holidayCandlesFromAnEarlierDayAreNotTodaysBreakouts() {
        long monday = WED_EPOCH - 2 * 86_400L;
        MarketsScan.Result r = MarketsScan.run("IN", universe(30), s -> candlesFor(s, true, s.equals("S0.NS") ? WED_EPOCH : monday), NOON_IST_WED, ms -> { });
        assertEquals(LocalDate.of(2026, 11, 30), r.sessionDay); // the day most shares last traded
        assertEquals(10, r.top.size()); // top ten of the 29 on that day; S0's odd day is left out
        for (Breakout b : r.top) assertFalse(b.symbol.equals("S0.NS"));
    }

    @Test
    public void replacementRule() {
        LocalDate d = LocalDate.of(2026, 12, 2);
        assertTrue(MarketsScan.shouldReplace("", "", "close", d));
        assertTrue(MarketsScan.shouldReplace("close", "2026-12-01", "intraday", d));
        assertTrue(MarketsScan.shouldReplace("intraday", "2026-12-02", "close", d));
        assertFalse(MarketsScan.shouldReplace("close", "2026-12-02", "intraday", d));
        assertFalse(MarketsScan.shouldReplace("close", "2026-12-03", "close", d));
        assertFalse(MarketsScan.shouldReplace("", "", "close", null));
    }

    // ------------------------------------------------------------------ schedule

    private static long ist(int y, int mo, int d, int h, int mi) {
        return ZonedDateTime.of(y, mo, d, h, mi, 0, 0, ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli();
    }

    @Test
    public void closeScanIsDueAfterThreeFiftyAndRunsOnce() {
        NseCalendar cal = NseCalendar.bundled();
        Map<MarketsSchedule.Task, Long> none = MarketsSchedule.noRuns();
        long at = ist(2026, 12, 2, 15, 55);
        assertTrue(MarketsSchedule.due(at, cal, none).contains(MarketsSchedule.Task.INDIA_CLOSE));
        assertFalse(MarketsSchedule.due(ist(2026, 12, 2, 15, 40), cal, none).contains(MarketsSchedule.Task.INDIA_CLOSE));
        Map<MarketsSchedule.Task, Long> ran = MarketsSchedule.noRuns();
        ran.put(MarketsSchedule.Task.INDIA_CLOSE, ist(2026, 12, 2, 15, 51));
        assertFalse(MarketsSchedule.due(at, cal, ran).contains(MarketsSchedule.Task.INDIA_CLOSE));
        assertFalse(MarketsSchedule.due(ist(2026, 12, 2, 20, 0), cal, none).contains(MarketsSchedule.Task.INDIA_CLOSE)); // past the grace period
    }

    @Test
    public void nothingIsDueOnAWeekendExceptNothing() {
        NseCalendar cal = NseCalendar.bundled();
        assertTrue(MarketsSchedule.due(ist(2026, 12, 5, 12, 40), cal, MarketsSchedule.noRuns()).isEmpty());
        assertFalse(MarketsSchedule.ratesWindow(ist(2026, 12, 6, 12, 0)));
        assertFalse(MarketsSchedule.ratesWindow(ist(2026, 12, 2, 8, 59)));
        assertTrue(MarketsSchedule.ratesWindow(ist(2026, 12, 2, 23, 30)));
        assertFalse(MarketsSchedule.ratesWindow(ist(2026, 12, 2, 23, 45)));
    }

    @Test
    public void usCloseScanFollowsNewYorkTime() {
        NseCalendar cal = NseCalendar.bundled();
        // 16:20 New York on Wednesday 2 December (winter, UTC-5) is 02:50 India time on Thursday
        long at = ist(2026, 12, 3, 3, 0);
        assertTrue(MarketsSchedule.due(at, cal, MarketsSchedule.noRuns()).contains(MarketsSchedule.Task.US_CLOSE));
        // summer: 16:20 New York (UTC-4) is 01:50 India time
        long summer = ist(2026, 7, 2, 2, 0);
        assertTrue(MarketsSchedule.due(summer, cal, MarketsSchedule.noRuns()).contains(MarketsSchedule.Task.US_CLOSE));
    }

    @Test
    public void ratesEveryHalfHourAndNextWake() {
        NseCalendar cal = NseCalendar.bundled();
        long at = ist(2026, 12, 2, 11, 0);
        assertTrue(MarketsSchedule.due(at, cal, MarketsSchedule.noRuns()).contains(MarketsSchedule.Task.RATES));
        Map<MarketsSchedule.Task, Long> ran = MarketsSchedule.noRuns();
        ran.put(MarketsSchedule.Task.RATES, ist(2026, 12, 2, 10, 45));
        assertFalse(MarketsSchedule.due(at, cal, ran).contains(MarketsSchedule.Task.RATES));
        assertEquals(ist(2026, 12, 2, 11, 30), MarketsSchedule.next(at, cal));
        // Saturday morning: the next wake is Monday 9:00 India time
        assertEquals(ist(2026, 12, 7, 9, 0), MarketsSchedule.next(ist(2026, 12, 5, 10, 0), cal));
    }

    @Test
    public void sessionFraction() {
        assertEquals(1.0, MarketsSchedule.sessionFraction("IN", ist(2026, 12, 2, 16, 0)), 0.0001);
        assertEquals(0.5, MarketsSchedule.sessionFraction("IN", ist(2026, 12, 2, 12, 22)), 0.01);
        assertEquals(0.25, MarketsSchedule.sessionFraction("IN", ist(2026, 12, 2, 9, 20)), 0.0001);
    }

    // ------------------------------------------------------------------ stored form

    @Test
    public void snapshotRoundTrips() {
        List<String> sig = new ArrayList<>();
        sig.add(Breakout.RANGE);
        sig.add(Breakout.GAP);
        List<Breakout> in = new ArrayList<>();
        in.add(new Breakout("IN", "TCS.NS", "Tata Consultancy", sig, 55.5, 3500.25, 2.5, 2.2, 2.1));
        List<FxRate> fx = new ArrayList<>();
        fx.add(new FxRate("USD", 92.51, 92.29, "Yahoo Finance"));
        MarketsSnapshot s = MarketsSnapshot.empty().withBreakouts("IN", in, 1000, "close", "2026-12-02").withFx(fx, 2000)
                .withMetals(MetalMath.rows(2000, 1990, 30, 29, 83, 3.6725), 3000);
        MarketsSnapshot back = MarketsSnapshot.decode(s.encode());
        assertEquals(1, back.breakoutsIndia.size());
        assertEquals("TCS.NS", back.breakoutsIndia.get(0).symbol);
        assertEquals(2, back.breakoutsIndia.get(0).signals.size());
        assertEquals(1000, back.indiaAsOf);
        assertEquals("close", back.indiaScanKind);
        assertEquals("2026-12-02", back.indiaScanDay);
        assertEquals(92.51, back.dollar().rate, 0.0001);
        assertEquals(6, back.metals.size());
        assertTrue(back.metal("GOLD", "INDIA").estimated);
        assertTrue(back.breakoutsUs.isEmpty());
        assertTrue(MarketsSnapshot.decode(null).isEmpty());
        assertTrue(MarketsSnapshot.decode("garbage\nT\tindiaAsOf\tnope\nBI\tbad").breakoutsIndia.isEmpty());
    }

    // ------------------------------------------------------------------ wording

    private static MarketsSnapshot sample(boolean stale) {
        List<String> sig = new ArrayList<>();
        sig.add(Breakout.RANGE);
        sig.add(Breakout.HIGH52);
        List<String> gap = new ArrayList<>();
        gap.add(Breakout.GAP);
        List<Breakout> in = new ArrayList<>();
        in.add(new Breakout("IN", "TCS.NS", "Tata Consultancy", sig, 55, 3500, 2.5, 2.2, Double.NaN));
        in.add(new Breakout("IN", "INFY.NS", "Infosys", gap, 30, 1500, 3.1, 1.1, 2.6));
        List<Breakout> us = new ArrayList<>();
        us.add(new Breakout("US", "AAPL", "Apple Inc.", sig, 50, 230, 1.5, 1.9, Double.NaN));
        List<FxRate> fx = new ArrayList<>();
        fx.add(new FxRate("USD", 92.57, 92.29, "Yahoo Finance"));
        fx.add(new FxRate("EUR", 101.05, 100.46, "Yahoo Finance"));
        fx.add(new FxRate("JPY", 0.5788, 0.5781, "Yahoo Finance"));
        fx.add(new FxRate("DXY", 104.1, 104.4, "Yahoo Finance"));
        long t = ist(2026, 12, 2, 16, 5);
        MarketsSnapshot s = MarketsSnapshot.empty().withBreakouts("IN", in, t, "close", "2026-12-02").withBreakouts("US", us, t, "intraday", "2026-12-02")
                .withFx(fx, t).withMetals(MetalMath.rows(3679, 3660, 45, 45, 92.5, 3.6725), t);
        return stale ? s.staleAt(t + 200 * 3_600_000L) : s.staleAt(t + 600_000L);
    }

    private static void clean(String text) {
        assertNotNull(text);
        for (String bad : new String[]{"null", "NaN", "%s", "%d", "{", "}", "undefined", "Infinity"}) assertFalse(bad + " in: " + text, text.contains(bad));
    }

    @Test
    public void breakoutAnswerIsHonestAndShort() {
        String en = MarketsText.breakouts("IN", sample(false), 5, 0, false);
        clean(en);
        assertTrue(en, en.contains("Tata Consultancy"));
        assertTrue(en, en.contains("for information only, not trading advice"));
        assertTrue(en, en.contains("Wednesday's close"));
        assertTrue(en, en.contains("52-week high"));
        String ta = MarketsText.breakouts("IN", sample(false), 5, 0, true);
        clean(ta);
        assertTrue(ta, ta.contains("வர்த்தக ஆலோசனை அல்ல"));
        String us = MarketsText.breakouts("US", sample(false), 5, 0, false);
        assertTrue(us, us.contains("Apple") && !us.contains("Inc."));
        assertTrue(us, us.contains("so far on Wednesday"));
        assertNull(MarketsText.breakouts("IN", MarketsSnapshot.empty(), 5, 0, false));
    }

    @Test
    public void staleDataSaysSo() {
        assertTrue(MarketsText.breakouts("IN", sample(true), 5, 0, false).contains("older data"));
        assertTrue(MarketsText.currencies(sample(true), false).contains("older data"));
        assertFalse(MarketsText.currencies(sample(false), false).contains("older data"));
    }

    @Test
    public void rupeeWording() {
        String en = MarketsText.currencies(sample(false), false);
        clean(en);
        assertTrue(en, en.startsWith("The rupee weakened 0.3 percent against the dollar."));
        assertTrue(en, en.contains("100 yen"));
        assertTrue(en, en.contains("dollar index"));
        clean(MarketsText.currencies(sample(false), true));
        assertTrue(MarketsText.currency(sample(false), "EUR", false).contains("euro"));
        assertNull(MarketsText.currency(sample(false), "SGD", false));
        assertNull(MarketsText.currencies(MarketsSnapshot.empty(), false));
    }

    @Test
    public void goldWordingMarksEstimates() {
        String dubai = MarketsText.metals(sample(false), "GOLD", "DUBAI", false);
        clean(dubai);
        assertTrue(dubai, dubai.contains("dirhams a gram"));
        assertTrue(dubai, dubai.contains("estimates"));
        assertTrue(dubai, dubai.contains("22 carat"));
        String usa = MarketsText.metals(sample(false), "GOLD", "USA", false);
        assertFalse(usa, usa.contains("estimates")); // the international price is a real quote
        String all = MarketsText.metals(sample(false), null, null, false);
        clean(all);
        assertTrue(all, all.contains("in India") && all.contains("in Dubai") && all.contains("Silver"));
        clean(MarketsText.metals(sample(false), null, null, true));
        assertNull(MarketsText.metals(MarketsSnapshot.empty(), "GOLD", null, false));
    }

    @Test
    public void briefLine() {
        String b = MarketsText.brief(sample(false), false);
        clean(b);
        assertTrue(b, b.contains("estimate") && b.contains("one dollar"));
    }
}
