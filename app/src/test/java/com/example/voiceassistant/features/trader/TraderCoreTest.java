package com.example.voiceassistant.features.trader;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.invest.Portfolio;
import com.example.voiceassistant.features.invest.Stock;
import com.example.voiceassistant.features.invest.Symbols;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Pure maths, parsers, schedules and wording of the trader feature (no Android, no network). */
public class TraderCoreTest {
    private static final Stock RELIANCE = new Stock("RELIANCE.NS", "Reliance");
    private static final Stock TCS = new Stock("TCS.NS", "TCS");

    private static String spark(String symbol, double price, double prev, long time) {
        return "{\"spark\":{\"result\":[{\"symbol\":\"" + symbol + "\",\"response\":[{\"meta\":{\"symbol\":\"" + symbol + "\",\"regularMarketPrice\":" + price
                + ",\"chartPreviousClose\":" + prev + ",\"regularMarketTime\":" + time + ",\"fiftyTwoWeekHigh\":3350.0,\"fiftyTwoWeekLow\":1976.8,"
                + "\"regularMarketDayHigh\":" + (price + 5) + ",\"regularMarketDayLow\":" + (price - 5) + ",\"longName\":\"Tata Consultancy Services Limited\"}}]}]}}";
    }

    private static Map<String, Tick> ticks(Object... kv) {
        Map<String, Tick> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 3) m.put((String) kv[i], Tick.of((String) kv[i], (Double) kv[i + 1], (Double) kv[i + 2]));
        return m;
    }

    private static void clean(String text) {
        assertNotNull(text);
        assertFalse(text, text.toLowerCase().matches("(?s).*\\bsir\\b.*"));
        assertFalse(text, text.contains("null") || text.contains("NaN"));
    }

    // ------------------------------------------------------------------ ticks and alerts

    @Test
    public void sparkReplyIsParsed() {
        Map<String, Tick> m = Tick.parse(spark("TCS.NS", 2407.5, 2442.4, 1794563889L));
        Tick t = m.get("TCS.NS");
        assertEquals(2407.5, t.price, 0);
        assertEquals(-1.43, t.dayPct(), 0.01);
        assertEquals(1976.8, t.low52, 0);
        assertFalse(t.atHigh52());
        assertTrue(Tick.parse("<html>nope</html>").isEmpty());
        assertTrue(Tick.parse("{\"spark\":{\"result\":[{\"symbol\":\"X\",\"response\":[{\"meta\":{\"symbol\":\"X\"}}]}]}}").isEmpty());
    }

    @Test
    public void alertsFireOnTheRightSide() {
        Tick t = Tick.of("RELIANCE.NS", 3010, 2950);
        assertTrue(new PriceAlert(1, RELIANCE, PriceAlert.Kind.ABOVE, 3000, Double.NaN).fires(t));
        assertFalse(new PriceAlert(1, RELIANCE, PriceAlert.Kind.BELOW, 3000, Double.NaN).fires(t));
        assertTrue(new PriceAlert(1, RELIANCE, PriceAlert.Kind.BELOW, 3100, Double.NaN).fires(t));
        // CROSS from below fires only upward, from above only downward
        assertTrue(new PriceAlert(1, RELIANCE, PriceAlert.Kind.CROSS, 3000, 2950).fires(t));
        assertFalse(new PriceAlert(1, RELIANCE, PriceAlert.Kind.CROSS, 3000, 3050).fires(t));
        assertTrue(new PriceAlert(1, RELIANCE, PriceAlert.Kind.CROSS, 3000, 3050).fires(Tick.of("RELIANCE.NS", 2990, 2950)));
        assertTrue(new PriceAlert(1, RELIANCE, PriceAlert.Kind.MOVE, 2, Double.NaN).fires(t)); // +2.03 percent
        assertFalse(new PriceAlert(1, RELIANCE, PriceAlert.Kind.MOVE, 3, Double.NaN).fires(t));
        assertTrue(new PriceAlert(1, RELIANCE, PriceAlert.Kind.MOVE, 3, Double.NaN).fires(Tick.of("RELIANCE.NS", 2850, 2950))); // falls count too
    }

    @Test
    public void checkKeepsWaitingAlertsAndLearnsTheSide() {
        List<PriceAlert> alerts = Arrays.asList(new PriceAlert(1, RELIANCE, PriceAlert.Kind.CROSS, 3000, Double.NaN),
                new PriceAlert(2, TCS, PriceAlert.Kind.BELOW, 2000, Double.NaN));
        PriceAlert.Result r = PriceAlert.check(alerts, ticks("RELIANCE.NS", 2950.0, 2940.0, "TCS.NS", 2400.0, 2390.0));
        assertTrue(r.fired.isEmpty());
        assertEquals(2, r.waiting.size());
        assertEquals(2950, r.waiting.get(0).ref, 0);
        assertTrue(r.changed);
        PriceAlert.Result r2 = PriceAlert.check(r.waiting, ticks("RELIANCE.NS", 3001.0, 2940.0));
        assertEquals(1, r2.fired.size());
        assertEquals(1, r2.waiting.size());
        assertEquals(2, r2.waiting.get(0).id);
    }

    @Test
    public void alertsRoundTripAndSpeak() {
        List<PriceAlert> alerts = Arrays.asList(new PriceAlert(7, RELIANCE, PriceAlert.Kind.CROSS, 3000, 2950.5), new PriceAlert(8, TCS, PriceAlert.Kind.MOVE, 3, Double.NaN));
        List<PriceAlert> back = PriceAlert.decode(PriceAlert.encode(alerts));
        assertEquals(2, back.size());
        assertEquals(7, back.get(0).id);
        assertEquals(2950.5, back.get(0).ref, 1e-6);
        assertTrue(Double.isNaN(back.get(1).ref));
        assertEquals(PriceAlert.Kind.MOVE, back.get(1).kind);
        assertEquals(2, PriceAlert.symbols(alerts).size());
        assertTrue(PriceAlert.decode("garbage\nmore\t\t").isEmpty());
        for (boolean ta : new boolean[] {false, true}) {
            clean(PriceAlert.list(alerts, ta));
            clean(PriceAlert.list(new ArrayList<>(), ta));
            clean(alerts.get(0).fired(Tick.of("RELIANCE.NS", 3005, 2950), ta));
            clean(alerts.get(1).fired(Tick.of("TCS.NS", 2300, 2400), ta));
            clean(PriceAlert.firedText(alerts, ticks("RELIANCE.NS", 3005.0, 2950.0, "TCS.NS", 2300.0, 2400.0), ta));
        }
        assertTrue(alerts.get(0).fired(Tick.of("RELIANCE.NS", 3005, 2950), false).contains("crossed"));
    }

    // ------------------------------------------------------------------ calendar and schedule

    @Test
    public void calendarKnowsHolidaysAndExpiry() {
        NseCalendar cal = NseCalendar.bundled();
        assertFalse(cal.isTradingDay(LocalDate.of(2026, 11, 10)));
        assertFalse(cal.isTradingDay(LocalDate.of(2026, 11, 14))); // Saturday
        assertTrue(cal.isTradingDay(LocalDate.of(2026, 11, 13)));
        assertEquals(LocalDate.of(2026, 11, 11), cal.tradingDayFrom(LocalDate.of(2026, 11, 10)));
        assertEquals("Guru Nanak Jayanti", cal.holiday(LocalDate.of(2026, 11, 24)));
        // Nifty weekly expiry Tuesday; the monthly one (last Tuesday, 24 Nov) is a holiday: the Monday before
        assertEquals(LocalDate.of(2026, 11, 17), cal.weeklyExpiry(NseCalendar.Exchange.NSE, LocalDate.of(2026, 11, 13)));
        assertEquals(LocalDate.of(2026, 11, 23), cal.monthlyExpiry(NseCalendar.Exchange.NSE, YearMonth.of(2026, 11)));
        assertEquals(LocalDate.of(2026, 11, 19), cal.weeklyExpiry(NseCalendar.Exchange.BSE, LocalDate.of(2026, 11, 14)));
        assertTrue(cal.isOpen(LocalDateTime.of(2026, 11, 13, 10, 0)));
        assertFalse(cal.isOpen(LocalDateTime.of(2026, 11, 13, 15, 30)));
        assertTrue(cal.official(2026));
        assertFalse(cal.official(2027));
        assertTrue(cal.covers(2027));
        assertFalse(cal.covers(2028));
    }

    @Test
    public void nseHolidayReplyIsParsedAndMerged() {
        String json = "{\"CM\":[{\"tradingDate\":\"26-Jan-2027\",\"weekDay\":\"Tuesday\",\"description\":\"Republic Day\"},"
                + "{\"tradingDate\":\"06-Mar-2027\",\"weekDay\":\"Saturday\",\"description\":\"Holi*\"},{\"tradingDate\":\"bad\",\"description\":\"x\"}],\"CBM\":[]}";
        Map<LocalDate, String> got = NseCalendar.parse(json);
        assertEquals(2, got.size());
        assertEquals("Holi", got.get(LocalDate.of(2027, 3, 6)));
        NseCalendar merged = NseCalendar.merged(NseCalendar.encode(got));
        assertTrue(merged.official(2027));
        assertNull("the expected Good Friday is replaced by NSE's list", merged.holiday(LocalDate.of(2027, 3, 26)));
        assertEquals("Republic Day", merged.holiday(LocalDate.of(2027, 1, 26)));
        assertTrue(NseCalendar.parse("<html>").isEmpty());
    }

    @Test
    public void scheduleStaysInsideMarketHours() {
        NseCalendar cal = NseCalendar.bundled();
        LocalDate fri = LocalDate.of(2026, 11, 13);
        assertNull(MarketSchedule.next(fri.atTime(10, 0), cal, false, false, false));
        assertEquals(fri.atTime(10, 10), MarketSchedule.next(fri.atTime(10, 0), cal, true, false, false).withSecond(0));
        assertEquals(fri.atTime(9, 20), MarketSchedule.next(fri.atTime(8, 0), cal, true, false, false));
        // after the last check of the day the next one is the next trading day (Monday 16th) at 9:20
        assertEquals(LocalDate.of(2026, 11, 16).atTime(9, 20), MarketSchedule.next(fri.atTime(15, 31), cal, true, false, false));
        // only the closing note: 15:35 today, then the next trading day
        assertEquals(fri.atTime(15, 35), MarketSchedule.next(fri.atTime(12, 0), cal, false, false, true));
        assertEquals(LocalDate.of(2026, 11, 16).atTime(15, 35), MarketSchedule.next(fri.atTime(16, 0), cal, false, false, true));
        // Tuesday 24 November is a holiday: from Monday evening the next wake-up is Wednesday
        assertEquals(LocalDate.of(2026, 11, 25).atTime(9, 20), MarketSchedule.next(LocalDate.of(2026, 11, 23).atTime(16, 0), cal, true, false, false));
        // due: nothing on a weekend or holiday, nothing before 9:20
        assertTrue(MarketSchedule.due(LocalDate.of(2026, 11, 14).atTime(10, 0), cal, true, true, null, true, null).nothing());
        assertTrue(MarketSchedule.due(LocalDate.of(2026, 11, 24).atTime(10, 0), cal, true, true, null, true, null).nothing());
        assertTrue(MarketSchedule.due(fri.atTime(9, 10), cal, true, true, null, true, null).nothing());
        MarketSchedule.Due d = MarketSchedule.due(fri.atTime(9, 21), cal, true, true, null, true, null);
        assertTrue(d.alerts && d.openBrief && !d.closeBrief);
        assertFalse(MarketSchedule.due(fri.atTime(9, 21), cal, true, true, fri, true, null).openBrief); // already sent today
        assertTrue(MarketSchedule.due(fri.atTime(15, 36), cal, true, true, fri, true, null).closeBrief);
        assertFalse(MarketSchedule.due(fri.atTime(15, 36), cal, true, true, fri, true, null).alerts); // alerts stop at 15:34
        assertFalse(MarketSchedule.due(fri.atTime(17, 0), cal, false, false, null, true, null).closeBrief); // too late for the note
        // no wake-up is ever outside 9:20-15:35 on a trading day
        LocalDateTime t = fri.atTime(0, 1);
        for (int i = 0; i < 80; i++) {
            LocalDateTime n = MarketSchedule.next(t, cal, true, true, true);
            assertTrue(cal.isTradingDay(n.toLocalDate()));
            assertFalse(n.toLocalTime().isBefore(java.time.LocalTime.of(9, 20)));
            assertFalse(n.toLocalTime().isAfter(java.time.LocalTime.of(15, 35)));
            t = n;
        }
    }

    // ------------------------------------------------------------------ calculators

    @Test
    public void calculatorsAddUp() {
        assertEquals(500, Calc.positionSize(500000, 1, 410, 400));
        assertEquals(2, Calc.riskReward(410, 400, 430), 1e-9);
        assertEquals(1161695, Calc.sip(5000, 12, 10), 50);
        assertEquals(176234, Calc.lumpSum(100000, 12, 5), 1);
        assertEquals(14.87, Calc.cagr(100000, 200000, 5), 0.01);
        assertEquals(8997, Calc.emi(1000000, 9, 20), 1);
        // tax: 12.5 percent over the 1.25 lakh exemption, 20 percent short term, both with 4 percent cess
        assertEquals(9750, Calc.gainsTax(200000, true, 0), 0.5);
        assertEquals(20800, Calc.gainsTax(100000, false, 0), 0.5);
        assertEquals(0, Calc.gainsTax(100000, true, 0), 0);
        Calc.Charges ch = Calc.charges(Calc.Segment.DELIVERY, 100, 410, 420, Calc.Brokerage.TYPICAL);
        assertTrue(ch.total > 0 && ch.total < 150);
        assertTrue(Calc.fdAfterTax(500000, 7, 3, 30) < Calc.fdAfterTax(500000, 7, 3, 0));
        for (boolean ta : new boolean[] {false, true}) {
            clean(Calc.positionSizeText(500000, 1, 410, 400, ta));
            clean(Calc.positionSizeText(1000, 1, 410, 400, ta));
            clean(Calc.riskRewardText(410, 400, 430, ta));
            clean(Calc.riskRewardText(410, 400, 390, ta));
            for (Calc.Segment s : Calc.Segment.values()) clean(Calc.chargesText(s, 100, 410, 415, Calc.Brokerage.TYPICAL, ta));
            clean(Calc.chargesText(Calc.Segment.INTRADAY, 100, 410, 415, new Calc.Brokerage(20, Double.NaN), ta));
            clean(Calc.chargesText(Calc.Segment.INTRADAY, 100, 410, 415, new Calc.Brokerage(Double.NaN, 0.05), ta));
            clean(Calc.sipText(5000, 12, 10, ta));
            clean(Calc.lumpSumText(100000, 12, 5, ta));
            clean(Calc.cagrText(100000, 200000, 5, ta));
            clean(Calc.cagrText(100000, 50000, 5, ta));
            clean(Calc.emiText(1000000, 9, 20, ta));
            clean(Calc.fdVsDebtText(500000, 3, 7, 7.5, 30, true, ta));
            clean(Calc.gainsTaxText(200000, true, ta));
            clean(Calc.gainsTaxText(100000, true, ta));
            clean(Calc.gainsTaxText(100000, false, ta));
        }
        assertTrue(Calc.gainsTaxText(200000, true, false).contains(Calc.AS_OF));
        assertTrue(Calc.gainsTaxText(200000, true, true).contains(Calc.AS_OF_TA));
        assertTrue(Calc.fdVsDebtText(500000, 3, 7, 7.5, 30, false, false).contains(Calc.AS_OF));
    }

    // ------------------------------------------------------------------ journal

    @Test
    public void journalKeepsScore() {
        LocalDate d = LocalDate.of(2026, 11, 13);
        Journal.Trade win = Journal.close(Journal.open(1, TCS, true, 10, 100, 95, 115, d.minusDays(3)), 112, d);
        Journal.Trade loss = Journal.close(Journal.open(2, RELIANCE, true, 10, 200, Double.NaN, Double.NaN, d.minusDays(2)), 190, d);
        Journal.Trade past = Journal.close(Journal.open(3, TCS, true, 10, 100, 95, Double.NaN, d.minusDays(2)), 90, d);
        Journal.Trade open = Journal.open(4, RELIANCE, false, 5, 300, 310, 280, d);
        assertEquals(120, win.pnl(), 1e-9);
        assertEquals(-100, loss.pnl(), 1e-9);
        assertTrue(loss.tags.contains(Journal.NO_STOP));
        assertTrue(past.tags.contains(Journal.PAST_STOP));
        assertFalse(win.tags.contains(Journal.NO_STOP));
        List<Journal.Trade> all = Arrays.asList(win, loss, past, open);
        Journal.Stats s = Journal.stats(Journal.closed(all, null, null));
        assertEquals(3, s.closed);
        assertEquals(1, s.wins);
        assertEquals(2, s.losses);
        assertEquals(1.0 / 3 * 100, s.winRate(), 1e-9);
        assertEquals(-80, s.net, 1e-9);
        assertEquals(1, Journal.open(all).size());
        assertSame(open, Journal.openIn(all, RELIANCE));
        assertEquals(Journal.NO_STOP, Journal.mistakes(Journal.closed(all, null, null)).get(0).tag.equals(Journal.PAST_STOP) ? Journal.NO_STOP : Journal.mistakes(Journal.closed(all, null, null)).get(0).tag);
        List<Journal.Trade> back = Journal.decode(Journal.encode(all));
        assertEquals(4, back.size());
        assertEquals(past.tags, back.get(2).tags);
        assertTrue(back.get(3).open());
        assertFalse(back.get(3).isLong);
        assertEquals("FOMO", Journal.tagFor("fomo"));
        assertEquals(Journal.NO_STOP, Journal.tagFor("no stop loss"));
        assertEquals("", Journal.tagFor("this is a very long sentence that is not a tag"));
        for (boolean ta : new boolean[] {false, true}) {
            clean(Journal.logged(win, ta));
            clean(Journal.logged(loss, ta));
            clean(Journal.exited(past, ta));
            clean(Journal.openTrades(Journal.open(all), ticks("RELIANCE.NS", 290.0, 300.0), d, ta));
            clean(Journal.openTrades(new ArrayList<>(), new LinkedHashMap<>(), d, ta));
            clean(Journal.statsText(s, 1, ta));
            clean(Journal.statsText(Journal.stats(new ArrayList<>()), 0, ta));
            clean(Journal.mistakesText(Journal.mistakes(Journal.closed(all, null, null)), 3, ta));
            clean(Journal.review(all, d, 7, ta));
            clean(Journal.describe(open, d, ta));
        }
        assertTrue(Journal.decode("junk\n\t\t").isEmpty());
    }

    private static void assertSame(Object a, Object b) {
        org.junit.Assert.assertSame(a, b);
    }

    // ------------------------------------------------------------------ movers, sectors, markets

    private static final String INDICES = "{\"data\":[{\"index\":\"NIFTY 50\",\"last\":25144.3,\"percentChange\":-0.61,\"advances\":\"11\",\"declines\":\"38\"},"
            + "{\"index\":\"NIFTY 500\",\"last\":23000,\"percentChange\":-0.4,\"advances\":\"150\",\"declines\":\"340\"},"
            + "{\"index\":\"INDIA VIX\",\"last\":14.2,\"percentChange\":3.1},"
            + "{\"index\":\"NIFTY IT\",\"last\":38000,\"percentChange\":1.8,\"advances\":\"8\",\"declines\":\"2\"},"
            + "{\"index\":\"NIFTY BANK\",\"last\":57000,\"percentChange\":-1.2,\"advances\":\"2\",\"declines\":\"10\"},"
            + "{\"index\":\"NIFTY AUTO\",\"last\":27000,\"percentChange\":0.3,\"advances\":\"9\",\"declines\":\"6\"},"
            + "{\"index\":\"NIFTY PHARMA\",\"last\":21000,\"percentChange\":-0.4,\"advances\":\"5\",\"declines\":\"15\"},"
            + "{\"index\":\"NIFTY METAL\",\"last\":9000,\"percentChange\":0.0,\"advances\":\"5\",\"declines\":\"5\"}]}";

    @Test
    public void sectorsAndBreadthAreSpoken() {
        Map<String, Movers.Index> idx = Movers.parseIndices(INDICES);
        assertEquals(8, idx.size());
        assertTrue(idx.get("NIFTY IT").sector);
        assertFalse(idx.get("NIFTY 50").sector);
        assertEquals("NIFTY IT", Movers.sectorIndex("it"));
        assertEquals("NIFTY PSU BANK", Movers.sectorIndex("psu banks"));
        assertNull(Movers.sectorIndex("sports"));
        for (boolean ta : new boolean[] {false, true}) {
            String sectors = Movers.sectors(idx, ta);
            clean(sectors);
            clean(Movers.sector(idx, "NIFTY IT", ta));
            clean(Movers.breadth(idx, ta));
            assertNull(Movers.sector(idx, "NIFTY CEMENT", ta));
        }
        assertTrue(Movers.sectors(idx, false).startsWith("Strongest sectors: IT up 1.8 percent"));
        assertTrue(Movers.breadth(idx, false).contains("150 shares are up and 340 are down"));
        assertNull(Movers.sectors(Movers.parseIndices("{}"), false));
    }

    @Test
    public void moversAreRanked() {
        List<Stock> nifty = Movers.nifty50();
        assertEquals(50, nifty.size());
        Map<String, Tick> t = new LinkedHashMap<>();
        double[] moves = {3.2, 2.1, 1.0, 0.2, -0.3, -1.5, -2.2, -3.1};
        for (int i = 0; i < moves.length; i++) t.put(nifty.get(i).symbol, Tick.of(nifty.get(i).symbol, 100 + moves[i], 100));
        String en = Movers.topMovers(nifty, t, true, true, null, false);
        assertTrue(en, en.contains("Top Nifty 50 gainers today"));
        assertTrue(en, en.contains("Of the 8 shares, 3 are up and 5 are down") || en.contains("4 are up"));
        clean(en);
        clean(Movers.topMovers(nifty, t, true, true, "on Friday", true));
        clean(Movers.topMovers(nifty, t, false, true, "on Friday", false));
        assertNull("too few prices means offline", Movers.topMovers(nifty, new LinkedHashMap<>(), true, true, null, false));
        List<Stock> parsed = Movers.parseList("Company Name,Industry,Symbol,Series,ISIN Code\n" + csvRows(50));
        assertEquals(50, parsed.size());
        assertTrue(Movers.parseList("Company Name,Industry,Symbol,Series,ISIN Code\nA,B,C,EQ,I").isEmpty());
        assertTrue(Movers.parseList("<html>").isEmpty());
    }

    private static String csvRows(int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append("Company ").append(i).append(" Ltd.,Industry,CODE").append(i).append(",EQ,INE00").append(i).append("\n");
        return sb.toString();
    }

    @Test
    public void fiftyTwoWeekHighsOfMyStocks() {
        Map<String, Tick> m = new LinkedHashMap<>();
        m.put("TCS.NS", new Tick("TCS.NS", "", 3350, 3300, 3350, 2000, 3352, 3310, 0));
        m.put("RELIANCE.NS", new Tick("RELIANCE.NS", "", 1560, 1500, 1600, 1200, 1570, 1540, 0));
        for (boolean ta : new boolean[] {false, true}) {
            String s = Movers.extremes(Arrays.asList(TCS, RELIANCE), m, true, ta);
            clean(s);
            clean(Movers.extremes(Arrays.asList(TCS, RELIANCE), m, false, ta));
            clean(Movers.extremes(new ArrayList<>(), m, true, ta));
        }
        String en = Movers.extremes(Arrays.asList(TCS, RELIANCE), m, true, false);
        assertTrue(en, en.startsWith("One of your stocks touched its 52-week high today: TCS"));
        assertTrue(en, en.contains("Within 3 percent of it: Reliance"));
    }

    @Test
    public void otherMarketsAreSpoken() {
        Map<String, Tick> m = new LinkedHashMap<>();
        m.put(Markets.GOLD, Tick.of(Markets.GOLD, 4000, 3950));
        m.put(Markets.USDINR, Tick.of(Markets.USDINR, 90, 89.5));
        m.put(Markets.SILVER, Tick.of(Markets.SILVER, 50, 49));
        m.put(Markets.BRENT, Tick.of(Markets.BRENT, 80, 81));
        m.put(Markets.WTI, Tick.of(Markets.WTI, 76, 76));
        m.put(Markets.BTC_INR, Tick.of(Markets.BTC_INR, 8000000, 7900000));
        m.put(Markets.BTC_USD, Tick.of(Markets.BTC_USD, 90000, 89000));
        m.put(Markets.ETH_INR, Tick.of(Markets.ETH_INR, 300000, 290000));
        m.put(Markets.SP500, Tick.of(Markets.SP500, 6000, 5950));
        m.put(Markets.DOW, Tick.of(Markets.DOW, 44000, 44100));
        m.put(Markets.NASDAQ, Tick.of(Markets.NASDAQ, 20000, 19900));
        for (Markets.Asset a : Markets.Asset.values()) {
            for (boolean ta : new boolean[] {false, true}) clean(Markets.speak(a, m, System.currentTimeMillis() / 1000, ta));
            assertNull(Markets.speak(a, new LinkedHashMap<>(), 0, false));
        }
        // 4000 dollars an ounce at 90 rupees: 4000 * 90 / 31.1035 * 10 = about 1,15,740 for 10 grams (Indian grouping), said to the nearest ten
        String gold = Markets.speak(Markets.Asset.GOLD_METAL, m, 0, false);
        assertTrue(gold, gold.contains("1,15,74") || gold.contains("1,15,75") || gold.contains("1,15,73"));
        assertTrue(gold, gold.contains("before import duty and GST"));
        for (Markets.Asset a : Markets.Asset.values()) assertFalse(a.symbols.size() > 20);
    }

    // ------------------------------------------------------------------ the open and close notes

    @Test
    public void briefsSpeakIndicesStocksAndPortfolio() {
        Map<String, Tick> m = new LinkedHashMap<>();
        m.put(Symbols.NIFTY.symbol, Tick.of(Symbols.NIFTY.symbol, 25144, 25299));
        m.put(Symbols.SENSEX.symbol, Tick.of(Symbols.SENSEX.symbol, 82000, 82500));
        m.put("TCS.NS", Tick.of("TCS.NS", 2450, 2400));
        m.put("RELIANCE.NS", Tick.of("RELIANCE.NS", 2900, 2950));
        List<Stock> followed = Arrays.asList(TCS, RELIANCE);
        List<Portfolio.Holding> holdings = Arrays.asList(new Portfolio.Holding(TCS, 10, 2300), new Portfolio.Holding(RELIANCE, 10, 2800));
        for (boolean ta : new boolean[] {false, true}) {
            for (boolean closing : new boolean[] {false, true}) {
                clean(Brief.text(closing, m, followed, holdings, ta));
                clean(Brief.text(closing, m, new ArrayList<>(), new ArrayList<>(), ta));
            }
        }
        String open = Brief.text(false, m, followed, holdings, false);
        assertTrue(open, open.startsWith("The market is open."));
        assertTrue(open, open.contains("From your stocks: TCS up 2.1 percent and Reliance down 1.7 percent"));
        assertTrue(open, open.contains("Your portfolio is flat on the day")); // +500 and -500
        assertTrue(Brief.text(true, m, followed, holdings, false).startsWith("The market has closed."));
        assertNull(Brief.text(false, new LinkedHashMap<>(), followed, holdings, false));
        List<Stock> many = new ArrayList<>();
        for (int i = 0; i < 40; i++) many.add(new Stock("S" + i + ".NS", "S" + i));
        assertEquals(20, Brief.symbols(many).size());
    }

    // ------------------------------------------------------------------ results, IPOs, calendar words

    @Test
    public void resultsAndIpos() {
        String json = "[{\"symbol\":\"TCS\",\"company\":\"Tata Consultancy Services Limited\",\"purpose\":\"Financial Results/Dividend\",\"date\":\"12-Jan-2027\"},"
                + "{\"symbol\":\"TCS\",\"company\":\"Tata Consultancy Services Limited\",\"purpose\":\"Financial Results/Dividend\",\"date\":\"08-Oct-2026\"},"
                + "{\"symbol\":\"SANDHAR\",\"company\":\"Sandhar Technologies Limited\",\"purpose\":\"Financial Results\",\"date\":\"16-Nov-2026\"},"
                + "{\"symbol\":\"ITC\",\"company\":\"ITC Limited\",\"purpose\":\"Fund raising\",\"date\":\"16-Nov-2026\"},{\"symbol\":\"X\",\"date\":\"nodate\"}]";
        List<Events.Meeting> all = Events.parseMeetings(json);
        assertEquals(4, all.size());
        LocalDate today = LocalDate.of(2026, 11, 14);
        assertEquals(LocalDate.of(2027, 1, 12), Events.nextResults(all, "TCS", today).day);
        assertNull(Events.nextResults(all, "ITC", today));
        assertTrue(Events.parseMeetings("<html>").isEmpty());
        for (boolean ta : new boolean[] {false, true}) {
            clean(Events.resultsOf("TCS", Events.nextResults(all, "TCS", today), true, today, ta));
            clean(Events.resultsOf("ITC", null, true, today, ta));
            clean(Events.resultsBetween(all, Arrays.asList(TCS), today, today.plusDays(7), today, ta));
            clean(Events.resultsBetween(new ArrayList<>(), new ArrayList<>(), today, today, today, ta));
            clean(Events.ipos(new ArrayList<>(), ta));
        }
        String week = Events.resultsBetween(all, Arrays.asList(new Stock("SANDHAR.NS", "Sandhar")), today, today.plusDays(7), today, false);
        assertTrue(week, week.contains("From your stocks: Sandhar on Monday") || week.contains("From your stocks: Sandhar"));
        List<Events.Ipo> ipos = Events.parseIpos("[{\"companyName\":\"Acme Foods Limited\",\"issuePrice\":\"Rs.100 to Rs.105\",\"issueEndDate\":\"18-Nov-2026\"}]");
        assertEquals(1, ipos.size());
        for (boolean ta : new boolean[] {false, true}) clean(Events.ipos(ipos, ta));
        assertTrue(Events.parseIpos("[]").isEmpty());
    }

    @Test
    public void calendarWordsAreHonestAboutTheirSource() {
        NseCalendar cal = NseCalendar.bundled();
        LocalDate today = LocalDate.of(2026, 11, 14);
        for (boolean ta : new boolean[] {false, true}) {
            for (CalendarText.Span s : CalendarText.Span.values()) {
                clean(CalendarText.holidays(cal, today, s, YearMonth.of(2026, 12), ta));
                clean(CalendarText.holidays(cal, today, s, YearMonth.of(2027, 3), ta));
                clean(CalendarText.holidays(cal, today, s, YearMonth.of(2029, 3), ta));
            }
            clean(CalendarText.isOpen(cal, today.atTime(10, 0), today, ta));
            clean(CalendarText.isOpen(cal, today.atTime(10, 0), LocalDate.of(2026, 11, 24), ta));
            clean(CalendarText.isOpen(cal, today.atTime(10, 0), LocalDate.of(2026, 11, 16), ta));
            clean(CalendarText.isOpen(cal, today.atTime(10, 0), LocalDate.of(2029, 11, 16), ta));
            for (CalendarText.Contract c : CalendarText.Contract.values()) clean(CalendarText.expiry(cal, today, c, ta));
            clean(CalendarText.expiryToday(cal, LocalDate.of(2026, 11, 17), ta));
            clean(CalendarText.expiryToday(cal, today, ta));
        }
        String next = CalendarText.holidays(cal, today, CalendarText.Span.NEXT, YearMonth.of(2026, 11), false);
        assertTrue(next, next.contains("Tuesday 24 November, Guru Nanak Jayanti"));
        assertTrue(next, next.contains("read on 13 November 2026"));
        String y27 = CalendarText.holidays(cal, today, CalendarText.Span.YEAR, YearMonth.of(2027, 1), false);
        assertTrue(y27, y27.contains("had not published its 2027 list as of 13 November 2026"));
        assertTrue(CalendarText.isOpen(cal, today.atTime(10, 0), LocalDate.of(2026, 11, 24), false).contains("Guru Nanak Jayanti"));
        assertTrue(CalendarText.isOpen(cal, today.atTime(10, 0), today, false).contains("weekend"));
        assertTrue(CalendarText.isOpen(cal, LocalDate.of(2026, 11, 13).atTime(10, 0), LocalDate.of(2026, 11, 13), false).startsWith("Yes, the market is open right now"));
        assertTrue(CalendarText.expiry(cal, today, CalendarText.Contract.NIFTY, false).contains("since September 2025"));
        assertTrue(CalendarText.expiryToday(cal, LocalDate.of(2026, 11, 17), false).startsWith("Yes, it's expiry day today"));
    }

    // ------------------------------------------------------------------ fixed sentences

    @Test
    public void fixedSentencesHaveTamilAndNeverSaySir() {
        PriceAlert a = new PriceAlert(1, RELIANCE, PriceAlert.Kind.ABOVE, 3000, Double.NaN);
        Tick now = Tick.of("RELIANCE.NS", 2950, 2900);
        for (boolean ta : new boolean[] {false, true}) {
            for (TraderIntent.Type t : TraderIntent.Type.values()) clean(TraderText.usage(t, ta));
            clean(TraderText.offline(ta));
            clean(TraderText.alertSet(a, now, true, ta));
            clean(TraderText.alertSet(a, null, false, ta));
            clean(TraderText.alreadyThere(a, Tick.of("RELIANCE.NS", 3100, 3000), ta));
            clean(TraderText.alertDuplicate(a, ta));
            clean(TraderText.alertFull(ta));
            clean(TraderText.alertsRemoved(Arrays.asList(a), ta));
            clean(TraderText.alertsRemoved(new ArrayList<>(), ta));
            clean(TraderText.alertsRemoved(Arrays.asList(a, a), ta));
            for (boolean on : new boolean[] {true, false}) {
                clean(TraderText.briefsSet(true, false, on, ta));
                clean(TraderText.briefsSet(false, true, on, ta));
                clean(TraderText.briefsSet(true, true, on, ta));
            }
            Journal.Trade t = Journal.open(1, TCS, true, 1, 100, 90, 120, LocalDate.of(2026, 11, 13));
            clean(TraderText.tradeRejected(t, ta));
            clean(TraderText.noOpenTrade(TCS, ta));
            clean(TraderText.tagged(t, "FOMO", ta));
            clean(TraderText.noTrades(ta));
            clean(TraderText.headlines("TCS", Arrays.asList("TCS wins deal", "TCS results"), ta));
            clean(TraderText.headlines("TCS", new ArrayList<>(), ta));
        }
        assertFalse(TraderText.usage(TraderIntent.Type.SIP, true).equals(TraderText.usage(TraderIntent.Type.SIP, false)));
        assertTrue(TraderText.alertSet(a, now, true, true).matches("(?s).*[\\u0B80-\\u0BFF].*"));
        assertTrue(TraderText.alertSet(a, now, false, false).contains("next trading day"));
    }
}
