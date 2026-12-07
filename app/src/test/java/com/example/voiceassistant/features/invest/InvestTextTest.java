package com.example.voiceassistant.features.invest;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

public class InvestTextTest {
    private static final LocalDate T = Fixtures.TODAY;
    private static final Stock TCS = Symbols.known("tcs");
    private static final Stock ITC = Symbols.known("itc");
    private static final Stock COAL = Symbols.known("coal india");

    private static void has(String text, String... parts) {
        for (String p : parts) assertTrue("missing '" + p + "' in: " + text, text.contains(p));
        assertFalse(text, text.toLowerCase().contains("sir"));
        assertFalse(text, text.contains("NaN"));
    }

    private static void tamilOnly(String text) {
        assertFalse("English words left in: " + text, text.matches(".*\\b(?:rupees|percent|today|tomorrow|shares?|dividend|your|the)\\b.*"));
        assertFalse(text, text.contains("NaN"));
    }

    @Test
    public void quoteSaysPriceChangeTrendAndRange() {
        Quote q = Fixtures.quote("RELIANCE.NS", 1339.1, 1339.7, 1300, 1510.9, 1611.8, 1152.2);
        String s = InvestText.quote("Reliance Industries", q, T, false);
        has(s, "Reliance Industries is at 1,339 rupees", "flat on the day", "up 3 percent over the past month", "down 11.4 percent over the past year",
                "52-week range is 1,152 to 1,612");
        tamilOnly(InvestText.quote("Reliance Industries", q, T, true));
    }

    @Test
    public void quoteNearHighAndLowAndAfterHours() {
        Quote high = Fixtures.quote("TCS.NS", 3990, 3900, 3600, 3400, 4000, 3000);
        has(InvestText.quote("TCS", high, T, false), "up 90 rupees, 2.3 percent today", "near its 52-week high of 4,000");
        Quote low = Fixtures.quote("ITC.NS", 255.5, 260, 280, 400, 412, 252);
        has(InvestText.quote("ITC", low, T, false), "ITC is at 255.50 rupees", "down 4.50 rupees, 1.7 percent today", "near its 52-week low of 252");
        // Asked on Sunday: the price is Friday's close.
        has(InvestText.quote("ITC", low, T.plusDays(2), false), "ITC closed at 255.50 rupees on Friday, 13 November", "on the day");
        tamilOnly(InvestText.quote("ITC", low, T.plusDays(2), true));
    }

    @Test
    public void indexIsSpokenInPoints() {
        Quote n = Quote.parse(Fixtures.chart("^NSEI", "INDEX", 25144, 25299, 22600, 25800, 26373, 22180));
        String s = InvestText.quote("Nifty 50", n, T, false);
        has(s, "Nifty 50 is at 25,144.", "down 155 points, 0.6 percent today");
        assertFalse(s, s.contains("rupees"));
        Map<String, Quote> quotes = new HashMap<>();
        quotes.put("^NSEI", n);
        has(InvestText.market(Arrays.asList(Symbols.NIFTY, Symbols.SENSEX), quotes, T, false), "Today: Nifty 50 25,144, down 0.6 percent", "over the past month");
        assertEquals(InvestText.offline(false), InvestText.market(Arrays.asList(Symbols.NIFTY), new HashMap<>(), T, false));
    }

    @Test
    public void watchlistAndPortfolio() {
        Map<String, Quote> quotes = new HashMap<>();
        quotes.put(TCS.symbol, Fixtures.quote(TCS.symbol, 3850, 3800, 3600, 3400, 4000, 3000));
        quotes.put(ITC.symbol, Fixtures.quote(ITC.symbol, 285, 287, 260, 400, 412, 252));
        has(InvestText.watchlist(Arrays.asList(TCS, ITC, COAL), quotes, false), "Your watchlist: TCS 3,850, up 1.3 percent and ITC 285, down 0.7 percent",
                "couldn't get a price for Coal India");
        has(InvestText.watchlist(new ArrayList<>(), quotes, false), "watchlist is empty");
        tamilOnly(InvestText.watchlist(Arrays.asList(TCS, ITC, COAL), quotes, true));

        List<Portfolio.Holding> h = Portfolio.buy(Portfolio.buy(new ArrayList<>(), TCS, 10, 3500), ITC, 100, 300);
        String s = InvestText.portfolio(Portfolio.summarize(h, quotes), false);
        has(s, "worth 67,000 rupees", "a gain of 2,000 rupees, 3.1 percent", "65,000 rupees you put in", "On the day it's up 300 rupees",
                "best is TCS, up 10 percent", "worst is ITC, down 5 percent");
        tamilOnly(InvestText.portfolio(Portfolio.summarize(h, quotes), true));
        has(InvestText.portfolio(Portfolio.summarize(new ArrayList<>(), quotes), false), "I bought 10 TCS at 3500");
        assertEquals(InvestText.offline(false), InvestText.portfolio(Portfolio.summarize(h, new HashMap<>()), false));
    }

    @Test
    public void dividendAnswers() {
        List<DividendEvent> events = DividendEvent.parse(Fixtures.BSE);
        Quote q = Fixtures.quote("ITC.NS", 290, 280, 250, 300, 412, 252);
        List<DividendEvent> itc = DividendEvent.forStocks(events, Arrays.asList(ITC), T, T.plusDays(60));
        String s = InvestText.dividendOf("ITC", q, itc, true, new Portfolio.Holding(ITC, 100, 250), T, 60, false);
        has(s, "ITC has declared an interim dividend of 6.50 rupees a share", "goes ex-dividend on Monday", "own the share before that day",
                "On your 100 shares that's about 650 rupees", "last one was 8 rupees a share");
        s = InvestText.dividendOf("ITC", q, new ArrayList<>(), true, null, T, 60, false);
        has(s, "no ITC ex-dividend date on the exchange calendar for the next 60 days", "paid 14.50 rupees a share", "yield of about 5 percent");
        has(InvestText.dividendOf("ITC", q, new ArrayList<>(), false, null, T, 60, false), "couldn't get the exchange's dividend calendar");
        has(InvestText.yieldOf("ITC", q, T, false), "paid 14.50 rupees a share", "price of 290 rupees", "about 5 percent");
        tamilOnly(InvestText.yieldOf("ITC", q, T, true));

        List<Stock> mine = Arrays.asList(ITC, TCS);
        has(InvestText.upcoming(DividendEvent.forStocks(events, mine, T, T.plusDays(30)), mine, events, T, 30, false),
                "ITC: an interim dividend of 6.50 rupees a share, ex-date on Monday", "TCS: a final dividend of 30 rupees a share, ex-date on 2 December");
        has(InvestText.upcoming(new ArrayList<>(), Arrays.asList(Symbols.known("wipro")), events, T, 30, false),
                "None of your watchlist or holding stocks", "2 companies go ex-dividend in the next 7 days");
        has(InvestText.upcoming(new ArrayList<>(), new ArrayList<>(), events, T, 30, false), "Add your stocks to the watchlist");
        has(InvestText.noTrading(false), "I don't place trades");
        has(InvestText.disclaimer(false), "information, not investment advice");
    }

    @Test
    public void dailyCheckAnnouncesEachNoticeOnceAndAgainWhenClose() {
        List<DividendEvent> events = DividendEvent.parse(Fixtures.BSE);
        List<Stock> mine = Arrays.asList(ITC, TCS);
        List<DividendAlerts.Alert> first = DividendAlerts.plan(events, mine, T, new HashSet<>(), new HashSet<>());
        assertEquals(2, first.size());
        assertTrue(first.get(0).soon);   // ITC, 3 days away
        assertFalse(first.get(1).soon);  // TCS, newly declared, 19 days away
        List<Portfolio.Holding> holdings = Portfolio.buy(new ArrayList<>(), ITC, 100, 250);
        String text = DividendAlerts.text(first, holdings, T, false);
        has(text, "ITC goes ex-dividend on Monday, ₹6.50 a share (about ₹650 on your 100 shares)", "newly declared: TCS: a final dividend of 30 rupees a share");
        // Told already: nothing the next day.
        HashSet<String> announced = new HashSet<>(Arrays.asList("ITC|2026-11-16", "TCS|2026-12-02"));
        HashSet<String> soon = new HashSet<>(Arrays.asList("ITC|2026-11-16"));
        assertTrue(DividendAlerts.plan(events, mine, T.plusDays(1), announced, soon).isEmpty());
        // TCS comes within three days: once more.
        List<DividendAlerts.Alert> later = DividendAlerts.plan(events, mine, LocalDate.of(2026, 11, 30), announced, soon);
        assertEquals(1, later.size());
        assertTrue(later.get(0).soon);
        assertEquals("TCS", later.get(0).stock.name);
        // Nothing for shares the user doesn't follow, or after the ex-date.
        assertTrue(DividendAlerts.plan(events, Arrays.asList(Symbols.known("wipro")), T, new HashSet<>(), new HashSet<>()).isEmpty());
        assertTrue(DividendAlerts.plan(events, mine, LocalDate.of(2026, 12, 3), new HashSet<>(), new HashSet<>()).isEmpty());
        assertEquals(new HashSet<>(Arrays.asList("TCS|2026-12-02")), DividendAlerts.prune(announced, LocalDate.of(2026, 11, 25)));
    }

    @Test
    public void briefingLineComesFromKeptEvents() {
        List<DividendEvent> kept = DividendAlerts.decode(DividendAlerts.encode(DividendEvent.parse(Fixtures.BSE)));
        assertEquals(3, kept.size());
        List<Stock> mine = Arrays.asList(ITC, TCS);
        assertEquals("Dividend watch: ITC goes ex-dividend on Monday, ₹6.50 a share.", DividendAlerts.briefingLine(kept, mine, new ArrayList<>(), T, false));
        assertEquals("Dividend watch: ITC goes ex-dividend tomorrow, ₹6.50 a share.", DividendAlerts.briefingLine(kept, mine, new ArrayList<>(), T.plusDays(2), false));
        assertEquals("", DividendAlerts.briefingLine(kept, mine, new ArrayList<>(), T.plusDays(5), false));
        assertEquals("", DividendAlerts.briefingLine(kept, new ArrayList<>(), new ArrayList<>(), T, false));
        tamilOnly(DividendAlerts.briefingLine(kept, mine, new ArrayList<>(), T, true));
    }

    @Test
    public void ideasAreFactsWithADisclaimer() {
        List<DividendEvent> events = DividendEvent.parse(Fixtures.BSE);
        Map<String, Quote> quotes = new HashMap<>();
        quotes.put(TCS.symbol, Fixtures.quote(TCS.symbol, 3990, 3900, 3600, 3400, 4000, 3000));
        quotes.put(ITC.symbol, Fixtures.quote(ITC.symbol, 255, 260, 280, 400, 412, 252));
        List<Portfolio.Holding> h = Portfolio.buy(Portfolio.buy(new ArrayList<>(), TCS, 10, 3500), ITC, 100, 300);
        List<Stock> followed = Arrays.asList(TCS, ITC);
        List<String> facts = Ideas.facts(followed, h, quotes, events, "Your FD earns 6.5 percent; these pay more.", T, false);
        String s = Ideas.speak(facts, true, true, true, false);
        has(s, "Dividends coming up: ITC: an interim dividend of 6.50 rupees a share, ex-date on Monday", "Of your holdings, ITC has the highest dividend yield: about 5.7 percent",
                "Near their 52-week low: ITC at 255 against a low of 252", "Near their 52-week high: TCS at 3,990 against a high of 4,000",
                "Your FD earns 6.5 percent", "This is information, not investment advice.");
        assertFalse(s, s.matches(".*\\b(?:you should|i recommend|i suggest|good time to buy|buy now)\\b.*"));
        assertFalse(Ideas.speak(facts, true, true, false, false).contains("not investment advice"));
        // Nothing followed, FD unknown: says how to get started, still no advice.
        String empty = Ideas.speak(Ideas.facts(new ArrayList<>(), new ArrayList<>(), new HashMap<>(), null, "", T, false), false, false, true, false);
        has(empty, "Nothing stands out", "Add shares to your watchlist", "my FD gives 6.5 percent", "not investment advice");
        tamilOnly(Ideas.speak(Ideas.facts(followed, h, quotes, events, "", T, true), true, true, true, true));
    }
}
