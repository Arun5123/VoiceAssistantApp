package com.example.voiceassistant.features.fundamentals;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;

/** The parsers against real captured replies (Yahoo timeseries and search, NSE shareholding, XBRL, pledge, indices). */
public class FundParsersTest {
    @Test
    public void tcsRatiosAndResults() {
        Fund f = Samples.fund("TCS");
        assertEquals(17.12, f.pe, 0.01);
        assertEquals(7.43, f.pb, 0.01);
        assertEquals(8.8368e12, f.marketCap, 1e9);
        assertEquals(LocalDate.of(2026, 9, 30), f.qProfit.last().date);
        assertEquals(1.3884e11, f.qProfit.last().value, 1e7);
        assertEquals("INR", f.qProfit.last().currency);
        assertEquals(LocalDate.of(2026, 3, 31), f.aProfit.last().date);
        assertEquals(4, f.aProfit.points.size());
        assertEquals("Information Technology Services", f.industry);
        assertEquals("Tata Consultancy Services Limited", f.name);
        // Yahoo has no September 2025 quarter for TCS: no year-on-year, so the previous quarter is used
        assertNull(f.qProfit.near(LocalDate.of(2025, 9, 30)));
        double[] g = FundText.quarterGrowth(f);
        assertNotNull(g);
        assertEquals(0, g[1], 0);
        assertEquals((1.3884e11 - 1.3349e11) / 1.3349e11 * 100, g[0], 0.01);
    }

    @Test
    public void infosysReportsInDollars() {
        Fund f = Samples.fund("INFY");
        assertEquals("USD", f.qProfit.last().currency);
        double[] g = FundText.quarterGrowth(f);
        assertEquals(1, g[1], 0);
        assertEquals((8.17e8 - 8.39e8) / 8.39e8 * 100, g[0], 0.01);
        assertNull(FundText.money(new Fund.Point(LocalDate.now(), 1, "EUR"), false));
    }

    @Test
    public void bankHasOldQuartersAndNoDebtRatio() {
        Fund f = Samples.fund("HDFCBANK");
        assertTrue(f.isFinancial());
        assertEquals(LocalDate.of(2025, 6, 30), f.qProfit.last().date);
        assertTrue(Double.isNaN(f.debtToEquity()));
        assertTrue(FundText.debt(f, "HDFC Bank", false, false).contains("lender"));
        assertEquals("NIFTY PRIVATE BANK", f.benchmarkIndex);
        assertEquals(17.18, f.benchmarkPe, 0.001);
        // ROE from the year to March 2026: 7048 / 81674 crore
        assertEquals(8.63, f.roe(), 0.05);
    }

    @Test
    public void tataPowerIsUtilityWithHighDebt() {
        Fund f = Samples.fund("TATAPOWER");
        assertEquals("NIFTY ENERGY", f.benchmarkIndex);
        assertEquals(13.45, f.benchmarkPe, 0.001);
        double de = f.debtToEquity();
        assertEquals(8.4237e11 / 4.1448e11, de, 0.001);
        assertTrue(f.interestCover() > 1 && f.interestCover() < 2);
        assertTrue(Double.isNaN(f.forwardPe));
    }

    @Test
    public void shareholdingQuartersNewestFirstWithXbrlLinks() {
        java.util.List<FundParsers.Quarter> q = FundParsers.parseQuarters(Samples.read("sh_TCS.json"));
        assertEquals(LocalDate.of(2026, 9, 30), q.get(0).date);
        assertEquals(71.77, q.get(0).promoter, 0.001);
        assertEquals(28.23, q.get(0).publicHolding, 0.001);
        assertTrue(q.get(0).xbrl.startsWith("https://nsearchives.nseindia.com/corporate/xbrl/SHP_"));
        assertEquals(LocalDate.of(2026, 6, 30), q.get(1).date);
        assertTrue(FundParsers.parseQuarters("<html>Access Denied</html>").isEmpty());
        assertTrue(FundParsers.parseQuarters(null).isEmpty());
    }

    @Test
    public void institutionsFromXbrl() {
        Fund f = Samples.fund("TCS");
        assertNotNull(f.holders);
        assertEquals(71.77, f.holders.promoter, 0.001);
        assertEquals(9.01, f.holders.fii, 0.005);
        assertEquals(13.57, f.holders.dii, 0.005);
        assertEquals(5.65, f.holders.mutualFunds, 0.005);
        assertNotNull(f.holdersBefore);
        assertEquals(LocalDate.of(2026, 6, 30), f.holdersBefore.date);
        Fund h = Samples.fund("HDFCBANK");
        assertEquals(39.40, h.holders.fii, 0.005);
        assertEquals(43.63, h.holders.dii, 0.005);
        assertEquals(0, h.holders.promoter, 0.001);
        assertNull(FundParsers.parseXbrl("<xbrl/>", LocalDate.now(), 1, 1));
        assertNull(FundParsers.parseXbrl(null, LocalDate.now(), 1, 1));
    }

    @Test
    public void pledge() {
        Fund f = Samples.fund("TCS");
        assertEquals(0, f.pledgedPct, 0.0001);
        assertEquals(LocalDate.of(2026, 9, 30), f.pledgeDate);
        assertNull(FundParsers.parsePledge("{\"data\":[]}"));
        assertNull(FundParsers.parsePledge("Access Denied"));
        // a company with pledged promoter shares (JPPOWER, 2026-11-14)
        double[] p = FundParsers.parsePledge("{\"data\":[{\"shp\":\"30-Sep-2026\",\"percPromoterShares\":\"    72.99\",\"percSharesPledged\":\"30.54\"}]}");
        assertEquals(72.99, p[0], 0.001);
    }

    @Test
    public void indexPeIgnoresIndicesWithoutPe() {
        java.util.Map<String, double[]> m = FundParsers.parseIndexPe(Samples.read("allIndices.json"));
        assertEquals(19.41, m.get("NIFTY IT")[0], 0.001);
        assertEquals(20.49, m.get("NIFTY 50")[0], 0.001);
        assertFalse(m.containsKey("INDIA VIX"));
        assertTrue(FundParsers.parseIndexPe("nope").isEmpty());
    }

    @Test
    public void badRepliesGiveMissingNotCrashes() {
        Fund f = FundParsers.build("XYZ", "<html>Denied</html>", null, "[]", null, null, "garbage", null);
        assertFalse(f.hasAnything());
        assertTrue(f.missing.contains("ratios"));
        assertTrue(f.missing.contains("holdings"));
        assertTrue(f.missing.contains("pledge"));
        assertTrue(f.missing.contains("sector"));
        assertEquals("NIFTY 500", f.benchmarkIndex);
    }

    @Test
    public void benchmarkMapping() {
        assertEquals("NIFTY PSU BANK", FundParsers.benchmarkFor("SBIN", "Banks—Regional", "Financial Services"));
        assertEquals("NIFTY FINANCIAL SERVICES", FundParsers.benchmarkFor("BAJFINANCE", "Credit Services", "Financial Services"));
        assertEquals("NIFTY PHARMA", FundParsers.benchmarkFor("CIPLA", "Drug Manufacturers—Specialty & Generic", "Healthcare"));
        assertEquals("NIFTY FMCG", FundParsers.benchmarkFor("ITC", "Tobacco", "Consumer Defensive"));
        assertEquals("NIFTY 500", FundParsers.benchmarkFor("X", "", ""));
    }
}
