package com.example.voiceassistant.features.fundamentals;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;

/** The spoken answers built from real captured data: facts, periods, honest gaps, Tamil variants, never "sir" or buy/sell calls. */
public class FundTextTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 14);

    private static void clean(String s) {
        assertFalse(s, s.toLowerCase().matches("(?s).*\\bsir\\b.*"));
        assertFalse(s, s.toLowerCase().matches("(?s).*\\b(?:you should|i recommend|buy it|sell it|good buy|must buy)\\b.*"));
        assertFalse(s, s.contains("NaN") || s.contains("null") || s.contains("Infinity"));
    }

    @Test
    public void tcsSummaryHasFiveAreasWithPeriods() {
        Fund f = Samples.fund("TCS");
        String s = FundText.summary(f, "TCS", null, TODAY, false);
        clean(s);
        assertTrue(s, s.contains("P/E is 17.1, a little below the Nifty IT at 19.4"));
        assertTrue(s.split("(?<=\\.) ").length <= 8);
        assertTrue(s, s.contains("quarter ended September 2026"));
        assertTrue(s, s.contains("13,884 crore rupees"));
        assertTrue(s, s.contains("the quarter before"));
        assertTrue(s, s.contains("Debt is very low: 0.10 times shareholders' funds, and operating profit covers interest about 70 times"));
        assertTrue(FundText.profit(Samples.fund("TCS"), "TCS", TODAY, false, true).contains("Last year's same quarter isn't in the data"));
        assertTrue(s, s.contains("Promoters hold 71.8 percent, unchanged"));
        assertTrue(s, s.contains("foreign institutions 9.0 percent"));
        assertTrue(s, s.contains("September 2026"));
    }

    @Test
    public void tcsDetailAddsRoeDebtAmountAndSources() {
        String d = FundText.detail(Samples.fund("TCS"), "TCS", null, TODAY, false);
        clean(d);
        assertTrue(d, d.contains("price to book value is 7.4"));
        assertTrue(d, d.contains("shareholders' funds"));
        assertTrue(d, d.contains("None of the promoters' shares in TCS are pledged"));
        assertTrue(d, d.contains("Sources: Yahoo Finance and NSE"));
        assertTrue(d, d.contains("year ended March 2026"));
    }

    @Test
    public void bankDebtIsNotFaked() {
        Fund f = Samples.fund("HDFCBANK");
        String s = FundText.summary(f, "HDFC Bank", null, TODAY, false);
        clean(s);
        assertTrue(s, s.contains("lender"));
        assertTrue(s, s.contains("old"));
        assertTrue(s, s.contains("June 2025"));
        assertTrue(s, s.contains("no promoter group"));
        assertFalse(s, s.contains("times its shareholders"));
    }

    @Test
    public void infosysInDollarsKeepsPercentagesAndWords() {
        Fund f = Samples.fund("INFY");
        String p = FundText.profit(f, "Infosys", TODAY, false, true);
        clean(p);
        assertTrue(p, p.contains("same quarter last year"));
        assertTrue(p, p.contains("million dollars"));
        assertTrue(p, p.contains("down"));
    }

    @Test
    public void tataPowerDebtIsHighAndCommonForThisBusiness() {
        String s = FundText.debt(Samples.fund("TATAPOWER"), "Tata Power", false, true);
        clean(s);
        assertTrue(s, s.contains("2.03 times"));
        assertTrue(s, s.contains("very high"));
        assertTrue(s, s.contains("capital-heavy"));
        assertTrue(s, s.contains("thinly"));
    }

    @Test
    public void holderAnswers() {
        Fund f = Samples.fund("TCS");
        String fii = FundText.holder(f, "TCS", "fii", false);
        clean(fii);
        assertTrue(fii, fii.contains("Foreign institutions (FIIs) held 9.0 percent of TCS at the end of September 2026"));
        assertTrue(fii, fii.contains("June 2026"));
        assertTrue(fii, fii.contains("quarterly data") && fii.contains("very small move"));
        String hdfc = FundText.holder(Samples.fund("HDFCBANK"), "HDFC Bank", "fii", false);
        assertTrue(hdfc, hdfc.contains("39.4 percent") && hdfc.contains("down 2.4 points") && hdfc.contains("net sellers"));
        String dii = FundText.holder(Samples.fund("HDFCBANK"), "HDFC Bank", "dii", false);
        assertTrue(dii, dii.contains("up 1.7 points") && dii.contains("net buyers"));
        String prom = FundText.holder(f, "TCS", "promoter", false);
        assertTrue(prom, prom.contains("71.8 percent") && prom.contains("unchanged"));
        String pl = FundText.pledge(f, "TCS", false);
        assertTrue(pl, pl.contains("None of the promoters' shares"));
        assertTrue(FundText.pledge(Samples.fund("HDFCBANK"), "HDFC Bank", false).contains("no promoter group"));
    }

    @Test
    public void pledgedSharesAreSaid() {
        Fund f = Samples.fund("TCS");
        f.pledgedPct = 72.99;
        String s = FundText.pledge(f, "JP Power", false);
        assertTrue(s, s.contains("73.0 percent") && s.contains("pledged") && s.contains("September 2026"));
    }

    @Test
    public void missingDataIsSaidNotGuessed() {
        Fund f = new Fund("XYZ");
        f.missing.add("ratios");
        f.missing.add("holdings");
        assertTrue(FundText.valuation(f, "XYZ", false, false).contains("couldn't get a P/E"));
        assertTrue(FundText.profit(f, "XYZ", TODAY, false, true).contains("couldn't get profit"));
        assertTrue(FundText.holders(f, "XYZ", false, false).contains("couldn't get the shareholding"));
        assertTrue(FundText.debt(f, "XYZ", false, false).contains("couldn't get debt"));
        assertTrue(FundText.missing(f, false).contains("shareholding"));
        assertTrue(FundText.marketCap(f, "XYZ", false).contains("couldn't get"));
        assertTrue(FundText.metric(f, "XYZ", "roe", null, TODAY, false).contains("couldn't get"));
    }

    @Test
    public void marketCapAndMetrics() {
        Fund f = Samples.fund("TCS");
        String m = FundText.marketCap(f, "TCS", false);
        assertTrue(m, m.contains("8.8 lakh crore rupees") && m.contains("large company"));
        String eps = FundText.metric(f, "TCS", "eps", new com.example.voiceassistant.features.invest.Quote("TCS.NS", "", false, 2410, 2428, 3350, 1976, 0, 0, TODAY, null), TODAY, false);
        clean(eps);
        assertTrue(eps, eps.contains("year ended March 2026") && eps.contains("136"));
        assertTrue(FundText.metric(f, "TCS", "pb", null, TODAY, false).contains("7.4 times its book value"));
        assertTrue(FundText.metric(f, "TCS", "roe", null, TODAY, false).contains("45.9 percent"));
    }

    @Test
    public void expensiveGivesFactsNotACall() {
        String s = FundText.expensive(Samples.fund("TATAPOWER"), "Tata Power", null, TODAY, false);
        clean(s);
        assertTrue(s, s.contains("well above") && s.contains("Nifty Energy"));
        assertTrue(s, s.contains("not a call"));
    }

    @Test
    public void compareSideBySide() {
        String s = FundText.compare(Samples.fund("TCS"), "TCS", Samples.fund("INFY"), "Infosys", false);
        clean(s);
        assertTrue(s, s.contains("Valuation: TCS has a P/E of 17.1 and Infosys 15.3"));
        assertTrue(s, s.contains("Infosys is the cheaper of the two"));
        assertTrue(s, s.contains("Profit, latest quarter: TCS up"));
        assertTrue(s, s.contains("Debt to equity: TCS"));
        assertTrue(s, s.contains("Holders: TCS"));
    }

    @Test
    public void portfolioRanksByPe() {
        java.util.List<FundText.Row> rows = new java.util.ArrayList<>();
        rows.add(new FundText.Row("TCS", Samples.fund("TCS")));
        rows.add(new FundText.Row("Infosys", Samples.fund("INFY")));
        rows.add(new FundText.Row("Tata Power", Samples.fund("TATAPOWER")));
        rows.add(new FundText.Row("HDFC Bank", Samples.fund("HDFCBANK")));
        String[] t = FundText.portfolio(rows, 1, true, false);
        clean(t[0]);
        assertTrue(t[0], t[0].startsWith("By P/E, the most expensive of your 4 stocks are Tata Power 26.5, HDFC Bank 17.8 and TCS 17.1."));
        assertTrue(t[0], t[0].contains("The cheapest are Infosys 15.3"));
        assertTrue(t[0], t[0].contains("couldn't reach the data for 1"));
        assertTrue(t[1], t[1].contains("Tata Power: P/E 26.5"));
    }

    @Test
    public void tamilVariantsExistAndAreClean() {
        Fund f = Samples.fund("TCS");
        String s = FundText.summary(f, "TCS", null, TODAY, true);
        clean(s);
        assertTrue(s, s.contains("செப்டம்பர் 2026"));
        assertTrue(s, s.contains("சதவீதம்"));
        assertFalse(s, s.contains("percent"));
        assertFalse(s, s.matches("(?s).*[A-Za-z]{4,} [A-Za-z]{4,} [A-Za-z]{4,}.*"));
        for (String x : new String[] {FundText.holder(f, "TCS", "fii", true), FundText.pledge(f, "TCS", true), FundText.marketCap(f, "TCS", true),
                FundText.expensive(f, "TCS", null, TODAY, true), FundText.debt(Samples.fund("HDFCBANK"), "HDFC Bank", true, true),
                FundText.compare(f, "TCS", Samples.fund("INFY"), "Infosys", true), FundText.detail(f, "TCS", null, TODAY, true),
                FundText.metric(f, "TCS", "pb", null, TODAY, true), FundText.noData("X", true), FundText.emptyList(true)}) {
            clean(x);
            assertTrue(x, x.matches("(?s).*[\\u0B80-\\u0BFF].*"));
        }
    }
}
