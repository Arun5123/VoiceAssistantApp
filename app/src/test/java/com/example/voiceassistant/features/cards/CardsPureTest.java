package com.example.voiceassistant.features.cards;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.fundamentals.Fund;
import com.example.voiceassistant.features.invest.DividendEvent;
import com.example.voiceassistant.features.invest.Portfolio;
import com.example.voiceassistant.features.invest.Quote;
import com.example.voiceassistant.features.invest.Stock;
import com.example.voiceassistant.features.trader.PriceAlert;

import org.junit.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class CardsPureTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 13);
    private static final Stock TCS = new Stock("TCS.NS", "TCS");

    private static Quote quote() {
        Quote q = new Quote("TCS.NS", "Tata Consultancy Services", false, 3512.4, 3500, 4100, 2850, 3400, 3000, TODAY,
                Arrays.asList(new Quote.Dividend(LocalDate.of(2026, 3, 1), 10), new Quote.Dividend(LocalDate.of(2026, 7, 1), 30)));
        q.dayHigh = 3530;
        q.dayLow = 3490;
        return q;
    }

    private static String value(List<String[]> rows, String label) {
        for (String[] r : rows) if (r[0].equals(label)) return r[1];
        return null;
    }

    // ------------------------------------------------------------------ Card

    @Test
    public void builderSkipsBlankRowsAndKeepsOrder() {
        Card c = Card.builder(" Title ").subtitle("sub").section("A").row("x", "1").row("y", null).row("z", "  ").note("n").build();
        assertEquals("Title", c.title);
        assertEquals(3, c.items.size());
        assertEquals(1, c.rowCount());
        assertEquals("Title".length(), c.title.length());
        assertEquals("sub\n\nA\nx: 1\nn", CardText.plain(c));
    }

    @Test
    public void sensitiveCardIsHiddenOnTheLockScreenOnly() {
        Card c = Card.builder("Balance").row("HDFC", "23,400").sensitive(true).build();
        assertEquals("Details are available after you unlock the phone.", CardText.notificationBody(c, true));
        assertTrue(CardText.notificationBody(c, false).contains("23,400"));
        Card open = Card.builder("Weather").row("Now", "31").build();
        assertTrue(CardText.notificationBody(open, true).contains("31"));
        assertTrue(CardText.lockedNotice(Card.builder("x").tamil(true).build()).contains("போனை"));
    }

    @Test
    public void nullInputsNeverCrash() {
        assertEquals("", Card.builder(null).build().title);
        assertTrue(CardText.fromText(null, null, false).items.isEmpty());
        assertTrue(StockRows.price(null, TODAY, false).isEmpty());
        assertTrue(StockRows.valuation(null, false).isEmpty());
        assertTrue(StockRows.news(null).isEmpty());
    }

    // ------------------------------------------------------------------ stock rows

    @Test
    public void priceRows() {
        List<String[]> r = StockRows.price(quote(), TODAY, false);
        assertEquals("₹3,512", value(r, "Price"));
        assertEquals("+₹12.40 (+0.4%)", value(r, "Day change"));
        assertEquals("₹3,490 - ₹3,530", value(r, "Day range"));
        assertEquals("₹2,850 - ₹4,100", value(r, "52-week range"));
        assertEquals("53% of the way up", value(r, "Position in range"));
        assertEquals("+3.3%", value(r, "1 month"));
        assertEquals("+17.1%", value(r, "1 year"));
    }

    @Test
    public void staleQuoteIsLabelledAsLastClose() {
        List<String[]> r = StockRows.price(quote(), TODAY.plusDays(2), false);
        assertNull(value(r, "Price"));
        assertEquals("₹3,512", r.get(0)[1]);
        assertTrue(r.get(0)[0].startsWith("Last close"));
    }

    @Test
    public void missingPriceNumbersAreSkipped() {
        Quote q = new Quote("X.NS", "X", false, 100, Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN, TODAY, null);
        List<String[]> r = StockRows.price(q, TODAY, false);
        assertEquals(1, r.size());
        assertEquals("₹100", r.get(0)[1]);
    }

    private static Fund fund() {
        Fund f = new Fund("TCS");
        f.pe = 17.14;
        f.pb = 6.2;
        f.marketCap = 1.27e13;
        f.sector = "Technology";
        f.benchmarkIndex = "Nifty IT";
        f.benchmarkPe = 19.4;
        f.industry = "Information Technology Services";
        f.qProfit.points.add(new Fund.Point(LocalDate.of(2025, 9, 30), 12_000e7, "INR"));
        f.qProfit.points.add(new Fund.Point(LocalDate.of(2026, 6, 30), 13_300e7, "INR"));
        f.qProfit.points.add(new Fund.Point(LocalDate.of(2026, 9, 30), 13_884e7, "INR"));
        f.qRevenue.points.add(new Fund.Point(LocalDate.of(2026, 9, 30), 66_000e7, "INR"));
        f.aProfit.points.add(new Fund.Point(LocalDate.of(2024, 3, 31), 45_000e7, "INR"));
        f.aProfit.points.add(new Fund.Point(LocalDate.of(2025, 3, 31), 48_000e7, "INR"));
        f.qDebt.points.add(new Fund.Point(LocalDate.of(2026, 9, 30), 1_000e7, "INR"));
        f.qEquity.points.add(new Fund.Point(LocalDate.of(2026, 9, 30), 10_000e7, "INR"));
        f.qOperating.points.add(new Fund.Point(LocalDate.of(2026, 9, 30), 7_000e7, "INR"));
        f.qInterest.points.add(new Fund.Point(LocalDate.of(2026, 9, 30), 100e7, "INR"));
        f.holders = new Fund.Holders(LocalDate.of(2026, 9, 30), 71.8, 9.0, 13.6, 7.2, 28.2);
        f.holdersBefore = new Fund.Holders(LocalDate.of(2026, 6, 30), 71.8, 9.1, 13.4, 7.0, 28.2);
        f.pledgedPct = 0;
        return f;
    }

    @Test
    public void valuationRows() {
        List<String[]> r = StockRows.valuation(fund(), false);
        assertEquals("17.1  (Nifty IT 19.4)", value(r, "P/E"));
        assertEquals("6.20", value(r, "P/B"));
        assertEquals("₹12.7 lakh cr", value(r, "Market cap"));
        assertEquals("Technology", value(r, "Sector"));
    }

    @Test
    public void resultsRows() {
        List<String[]> r = StockRows.results(fund(), LocalDate.of(2027, 1, 12), false);
        assertEquals("Sep 2026", value(r, "Quarter ended"));
        assertEquals("₹13,884 cr", value(r, "Net profit"));
        assertEquals("₹66,000 cr", value(r, "Revenue"));
        assertEquals("+15.7%", value(r, "Profit vs year ago"));
        assertEquals("rising", value(r, "Yearly profit"));
        assertEquals("12 Jan 2027", value(r, "Next results"));
    }

    @Test
    public void debtRowsAndLenders() {
        List<String[]> r = StockRows.debt(fund(), false);
        assertEquals("0.10x", value(r, "Debt / equity"));
        assertEquals("70.0x", value(r, "Interest cover"));
        Fund bank = fund();
        bank.industry = "Banks - Regional";
        List<String[]> b = StockRows.debt(bank, false);
        assertEquals(1, b.size());
        assertTrue(b.get(0)[1].contains("not meaningful"));
    }

    @Test
    public void holdersRows() {
        List<String[]> r = StockRows.holders(fund(), false);
        assertEquals("71.8% (unchanged)", value(r, "Promoters"));
        assertEquals("9.0% (down 0.1)", value(r, "Foreign (FII)"));
        assertEquals("13.6% (up 0.2)", value(r, "Domestic (DII)"));
        assertEquals("none", value(r, "Promoter pledge"));
        assertEquals("Sep 2026", value(r, "As of"));
    }

    @Test
    public void noPromoterGroupIsStated() {
        Fund f = fund();
        f.holders = new Fund.Holders(LocalDate.of(2026, 9, 30), 0, 39.4, 30, 20, 100);
        f.holdersBefore = null;
        List<String[]> r = StockRows.holders(f, false);
        assertEquals("none (widely held)", value(r, "Promoters"));
        assertNull(value(r, "Promoter pledge"));
    }

    @Test
    public void dividendRows() {
        DividendEvent next = new DividendEvent("TCS", "Tata Consultancy Services Limited", LocalDate.of(2026, 12, 5), 11, "interim");
        List<String[]> r = StockRows.dividends(quote(), next, TODAY, false);
        assertEquals("₹30 (ex 1 Jul 2026)", value(r, "Last dividend"));
        assertEquals("5 Dec 2026  ₹11", value(r, "Next ex-date"));
        assertNotNull(value(r, "Yield (12 months)"));
        assertEquals("none declared", value(StockRows.dividends(quote(), null, TODAY, false), "Next ex-date"));
        assertTrue(StockRows.dividends(new Quote("X", "X", false, 1, 1, 1, 1, 1, 1, TODAY, null), null, TODAY, false).isEmpty());
    }

    @Test
    public void positionRows() {
        Portfolio.Holding h = new Portfolio.Holding(TCS, 10, 3400);
        PriceAlert a = new PriceAlert(1, TCS, PriceAlert.Kind.ABOVE, 4000, Double.NaN);
        List<String[]> r = StockRows.position(h, quote(), Collections.singletonList(a), true, false);
        assertEquals("10 shares", value(r, "Holding"));
        assertEquals("₹34,000", value(r, "Invested"));
        assertEquals("+₹1,124 (+3.3%)", value(r, "Profit / loss"));
        assertEquals("above 4,000 rupees", value(r, "Alert"));
        assertEquals("on your watchlist", value(r, "Watchlist"));
        assertTrue(StockRows.position(null, quote(), null, false, false).isEmpty());
    }

    @Test
    public void tamilLabels() {
        List<String[]> r = StockRows.price(quote(), TODAY, true);
        assertNotNull(value(r, "விலை"));
        assertEquals("விலை", StockRows.heading(StockCardModel.Section.PRICE, true));
    }

    // ------------------------------------------------------------------ the model fills section by section

    @Test
    public void modelFillsSectionBySection() {
        StockCardModel m = new StockCardModel("TCS", "TCS.NS", false);
        Card first = m.toCard();
        assertEquals(StockCardModel.Section.values().length, countSections(first));
        assertEquals(StockCardModel.Section.values().length, countNotes(first, "Loading..."));
        assertFalse(first.sensitive);

        m.rows(StockCardModel.Section.PRICE, StockRows.price(quote(), TODAY, false));
        Card second = m.toCard();
        assertEquals(StockCardModel.Section.values().length - 1, countNotes(second, "Loading..."));
        assertTrue(CardText.plain(second).contains("Price: ₹3,512"));

        m.rows(StockCardModel.Section.VALUATION, new ArrayList<>());
        assertEquals(1, countNotes(m.toCard(), "Not available"));
    }

    @Test
    public void cardWithHoldingsIsSensitive() {
        StockCardModel m = new StockCardModel("TCS", "", false);
        m.rows(StockCardModel.Section.POSITION, StockRows.position(new Portfolio.Holding(TCS, 5, 3000), quote(), null, false, false));
        assertTrue(m.toCard().sensitive);
        m.message(StockCardModel.Section.POSITION, "Not in your portfolio");
        assertFalse(m.toCard().sensitive);
    }

    @Test
    public void newsBecomesBullets() {
        StockCardModel m = new StockCardModel("TCS", "", false);
        m.rows(StockCardModel.Section.NEWS, StockRows.news(Arrays.asList("A wins deal", "", "B results")));
        String text = CardText.plain(m.toCard());
        assertTrue(text.contains("• A wins deal"));
        assertTrue(text.contains("• B results"));
    }

    private static int countSections(Card c) {
        int n = 0;
        for (Card.Item i : c.items) if (i.kind == Card.Kind.SECTION) n++;
        return n;
    }

    private static int countNotes(Card c, String text) {
        int n = 0;
        for (Card.Item i : c.items) if (i.kind == Card.Kind.NOTE && i.a.equals(text)) n++;
        return n;
    }

    // ------------------------------------------------------------------ portfolio and watchlist cards

    @Test
    public void portfolioCardIsSensitiveAndListsHoldings() {
        List<Portfolio.Holding> hs = Arrays.asList(new Portfolio.Holding(TCS, 10, 3400), new Portfolio.Holding(new Stock("ITC.NS", "ITC"), 100, 450));
        java.util.Map<String, Quote> qs = new java.util.HashMap<>();
        qs.put("TCS.NS", quote());
        Portfolio.Summary s = Portfolio.summarize(hs, qs);
        Card c = ListCards.portfolio(s, false);
        assertTrue(c.sensitive);
        String t = CardText.plain(c);
        assertTrue(t.contains("TCS: 10 x"));
        assertTrue(t.contains("ITC: price not available"));
    }

    @Test
    public void watchlistCard() {
        java.util.Map<String, Quote> qs = new java.util.HashMap<>();
        qs.put("TCS.NS", quote());
        Card c = ListCards.watchlist(Arrays.asList(TCS, new Stock("ITC.NS", "ITC")), qs, false);
        assertFalse(c.sensitive);
        assertTrue(CardText.plain(c).contains("TCS: ₹3,512  +0.4%"));
        assertTrue(CardText.plain(c).contains("ITC: price not available"));
    }

    // ------------------------------------------------------------------ generic reply rule

    @Test
    public void longRepliesAndDetailRequestsGetCards() {
        String longText = new String(new char[330]).replace('\0', 'a');
        assertTrue(ReplyCards.shouldShow("what is the cheapest plan", longText));
        assertFalse(ReplyCards.shouldShow("what time is it", "It is 5 pm."));
        assertFalse(ReplyCards.shouldShow("what time is it", "It is 5 pm on Friday the thirteenth of November and the weather is fine."));
        assertTrue(ReplyCards.shouldShow("explain git rebase in detail", "A rebase moves your commits on top of another branch, rewriting history."));
        assertTrue(ReplyCards.shouldShow("show me my bills", "Your electricity bill of 1,200 rupees is due on the fifteenth of this month."));
    }

    @Test
    public void privateReadingsDoNotPopUpUnlessAsked() {
        String longText = new String(new char[400]).replace('\0', 'a');
        assertFalse(ReplyCards.shouldShow("read my last whatsapp message from ravi", longText));
        assertFalse(ReplyCards.shouldShow("read that email", longText));
        assertTrue(ReplyCards.shouldShow("show me the email in detail", longText));
    }

    @Test
    public void followUpQuestionIsStripped() {
        assertEquals("Your plan is ready.", ReplyCards.stripFollowUp("Your plan is ready. Anything else?"));
        assertEquals("Is it done?", ReplyCards.stripFollowUp("Is it done?"));
    }

    @Test
    public void sensitiveReplyIsFlagged() {
        assertTrue(ReplyCards.toCard("Money", "Your HDFC balance is 23,400 rupees.", false).sensitive);
        assertFalse(ReplyCards.toCard("Weather", "It is sunny.", false).sensitive);
    }

    @Test
    public void textBecomesRowsBulletsAndSentences() {
        Card c = ReplyCards.toCard("Developer help", "Undo the last commit\nCommand: git reset --soft HEAD~1\n- keeps your changes\n2. then recommit", false);
        List<String> f = ReplyCards.flatten(c);
        assertEquals("NOTE:Undo the last commit", f.get(0));
        assertEquals("ROW:Command=git reset --soft HEAD~1", f.get(1));
        assertEquals("NOTE:• keeps your changes", f.get(2));
        assertEquals("NOTE:• then recommit", f.get(3));
    }

    @Test
    public void titlesFollowTheCommand() {
        assertEquals("Your portfolio", ReplyCards.title("how is my portfolio", false));
        assertEquals("Developer help", ReplyCards.title("git command to undo the last commit", false));
        assertEquals("Interest schemes", ReplyCards.title("best interest scheme", false));
        assertEquals("What Jarvis can do", ReplyCards.title("what can you do", false));
        assertEquals("Jarvis", ReplyCards.title("tell me a story", false));
        assertEquals("உங்கள் போர்ட்ஃபோலியோ", ReplyCards.title("my portfolio", true));
    }

    // ------------------------------------------------------------------ voice phrases

    private static CardsIntent.Type type(String s) {
        CardsIntent i = CardsIntent.parse(s);
        return i == null ? null : i.type;
    }

    @Test
    public void intentPhrases() {
        for (String s : new String[] {"close it", "close the card", "close the pop up", "close popup", "dismiss it", "hide the pop up", "ok close that", "close it please"})
            assertEquals(s, CardsIntent.Type.CLOSE, type(s));
        for (String s : new String[] {"show that again", "show me the details", "show details", "show it again", "show the card again", "show me that in detail", "pop it up again", "show the pop up"})
            assertEquals(s, CardsIntent.Type.AGAIN, type(s));
        for (String s : new String[] {"stop showing pop ups", "no more pop ups", "turn off pop ups", "disable the popups", "don't show pop ups", "stop showing popups"})
            assertEquals(s, CardsIntent.Type.POPUPS_OFF, type(s));
        for (String s : new String[] {"show pop ups again", "turn on pop ups", "start showing pop ups", "enable pop ups"})
            assertEquals(s, CardsIntent.Type.POPUPS_ON, type(s));
        assertEquals(CardsIntent.Type.PORTFOLIO, type("show my portfolio in detail"));
        assertEquals(CardsIntent.Type.PORTFOLIO, type("portfolio details"));
        assertEquals(CardsIntent.Type.WATCHLIST, type("show my watchlist details"));
        assertEquals(CardsIntent.Type.WATCHLIST, type("show me my watch list in a pop up"));
    }

    @Test
    public void intentRejectsOtherCommands() {
        for (String s : new String[] {"close the door", "close the app", "close it all", "close whatsapp", "show me the weather", "show my photos", "show me the time",
                "how is my portfolio", "show my watchlist", "open the card game", "hide my number", "remove the alarm", "clear the notes", "show details of the bill"})
            assertNull(s, type(s));
    }
}
