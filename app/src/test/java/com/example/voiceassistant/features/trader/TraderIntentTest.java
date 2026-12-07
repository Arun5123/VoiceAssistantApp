package com.example.voiceassistant.features.trader;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class TraderIntentTest {
    /** Saturday 14 November 2026. */
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 14);

    private static TraderIntent p(String s) {
        return TraderIntent.parse(s, TODAY);
    }

    private static void is(String phrase, TraderIntent.Type type) {
        TraderIntent i = p(phrase);
        if (i == null || i.type != type) fail("'" + phrase + "': expected " + type + " but got " + (i == null ? "null" : i.type));
    }

    @Test
    public void alerts() {
        TraderIntent i = p("Tell me when Reliance crosses 3000");
        assertEquals(TraderIntent.Type.ALERT_ADD, i.type);
        assertEquals("reliance", i.name);
        assertEquals(PriceAlert.Kind.CROSS, i.kind);
        assertEquals(3000, i.num("level"), 0);
        i = p("tell me when Reliance falls below 2,800");
        assertEquals(PriceAlert.Kind.BELOW, i.kind);
        assertEquals(2800, i.num("level"), 0);
        i = p("alert me if TCS goes above 3500");
        assertEquals(PriceAlert.Kind.ABOVE, i.kind);
        i = p("tell me when Infosys moves 3 percent");
        assertEquals(PriceAlert.Kind.MOVE, i.kind);
        assertEquals(3, i.num("level"), 0);
        i = p("notify me when HDFC Bank falls 2% today");
        assertEquals(PriceAlert.Kind.MOVE, i.kind);
        i = p("set a price alert for Zydus Wellness at 1900");
        assertEquals(TraderIntent.Type.ALERT_ADD, i.type);
        assertEquals("zydus wellness", i.name);
        i = p("tell me when nifty crosses 25000");
        assertEquals("nifty", i.name);
        is("what are my price alerts", TraderIntent.Type.ALERT_LIST);
        is("show my price alerts", TraderIntent.Type.ALERT_LIST);
        is("delete all my price alerts", TraderIntent.Type.ALERT_CLEAR);
        is("delete the Reliance price alert", TraderIntent.Type.ALERT_REMOVE);
        is("remove my alert for TCS", TraderIntent.Type.ALERT_REMOVE);
        is("cancel the price alert for Infosys", TraderIntent.Type.ALERT_REMOVE);
    }

    @Test
    public void everydaySentencesAreNotAlerts() {
        for (String s : new String[] {"tell me when Ravi reaches home", "tell me when it reaches 5", "tell me when the rice cooker is done", "let me know when I reach the office",
                "set an alert for 5 pm", "set an alarm for 6", "turn off battery alerts", "delete all alerts", "what are my alerts", "tell me when the bus reaches 100"}) {
            assertNull(s, p(s));
        }
    }

    @Test
    public void briefs() {
        is("give me a market open brief every morning", TraderIntent.Type.BRIEF_ON);
        is("turn on the market close brief", TraderIntent.Type.BRIEF_ON);
        is("stop the market closing note", TraderIntent.Type.BRIEF_OFF);
        is("give me the market closing brief", TraderIntent.Type.BRIEF_NOW);
        is("turn on the opening bell note", TraderIntent.Type.BRIEF_ON);
        assertEquals("open", p("turn on the market open brief").word);
        assertEquals("close", p("turn on the market closing brief").word);
        assertEquals("both", p("turn off the market brief every day").word);
        assertNull(p("good morning briefing"));
        assertNull(p("give me my daily briefing"));
        assertNull(p("how did the market close today"));
    }

    @Test
    public void moversAndSectors() {
        assertEquals("gainers", p("top gainers today").word);
        assertEquals("losers", p("what are the top losers today").word);
        assertEquals("both", p("show me the top gainers and losers").word);
        assertEquals("both", p("top movers today").word);
        is("which stocks are up the most", TraderIntent.Type.MOVERS);
        is("market breadth", TraderIntent.Type.BREADTH);
        is("what is the india vix", TraderIntent.Type.BREADTH);
        is("how are the sectors doing", TraderIntent.Type.SECTORS);
        is("which sectors are strong today", TraderIntent.Type.SECTORS);
        is("which sector is doing the best", TraderIntent.Type.SECTORS);
        is("how is the IT sector doing", TraderIntent.Type.SECTOR);
        is("how are pharma stocks doing", TraderIntent.Type.SECTOR);
        is("nifty auto", TraderIntent.Type.SECTOR);
        is("which of my stocks hit a 52 week high", TraderIntent.Type.EXTREMES);
        assertEquals("low", p("any of my stocks at a 52-week low").word);
        assertNull(p("which sector is best for a career"));
        assertNull(p("who is the biggest loser"));
        assertNull(p("how is the weather today"));
    }

    @Test
    public void otherMarkets() {
        assertEquals("GOLD_METAL", p("international gold price").word);
        assertEquals("GOLD_METAL", p("gold price in dollars").word);
        assertEquals("GOLD_METAL", p("how is gold doing").word);
        assertEquals("SILVER_METAL", p("international silver price").word);
        assertEquals("CRUDE", p("crude oil price").word);
        assertEquals("CRUDE", p("what is the brent price").word);
        assertEquals("DOLLAR", p("usd inr").word);
        assertEquals("DOLLAR", p("how is the rupee doing").word);
        assertEquals("DOLLAR", p("rupee vs dollar today").word);
        assertEquals("BITCOIN", p("bitcoin price").word);
        assertEquals("BITCOIN", p("how is bitcoin doing").word);
        assertEquals("ETHEREUM", p("ethereum price").word);
        assertEquals("US", p("how is wall street doing").word);
        assertEquals("US", p("nasdaq today").word);
        assertEquals("GLOBAL", p("global markets").word);
        assertNull(p("gold rate today"));
        assertNull(p("gold price in chennai"));
        assertNull(p("dollar rate"));
        assertNull(p("petrol price"));
        assertNull(p("cooking oil price"));
        assertNull(p("convert 100 dollars to rupees"));
    }

    @Test
    public void journal() {
        TraderIntent i = p("log trade: bought 50 Tata Power at 410, stop loss 400, target 430");
        assertEquals(TraderIntent.Type.LOG_TRADE, i.type);
        assertEquals("tata power", i.name);
        assertEquals(50, i.num("qty"), 0);
        assertEquals(410, i.num("entry"), 0);
        assertEquals(400, i.num("stop"), 0);
        assertEquals(430, i.num("target"), 0);
        assertEquals("long", i.word);
        i = p("log a trade sold short 100 infosys at 1500 stop 1530");
        assertEquals("short", i.word);
        assertEquals("infosys", i.name);
        assertEquals(1530, i.num("stop"), 0);
        assertEquals(false, i.has("target"));
        i = p("log trade bought 10 tcs at 3500 no stop loss");
        assertEquals(false, i.has("stop"));
        i = p("exited Tata Power at 425");
        assertEquals(TraderIntent.Type.EXIT_TRADE, i.type);
        assertEquals("tata power", i.name);
        assertEquals(425, i.num("price"), 0);
        is("I closed my TCS position at 3900", TraderIntent.Type.EXIT_TRADE);
        is("square off Reliance trade at 2950", TraderIntent.Type.EXIT_TRADE);
        is("what trades are open", TraderIntent.Type.TRADES_OPEN);
        is("show my open trades", TraderIntent.Type.TRADES_OPEN);
        is("what is my win rate", TraderIntent.Type.STATS);
        is("show my trading stats", TraderIntent.Type.STATS);
        is("what are my biggest trading mistakes", TraderIntent.Type.MISTAKES);
        is("weekly trade review", TraderIntent.Type.REVIEW);
        is("review my trades", TraderIntent.Type.REVIEW);
        assertEquals(30, p("monthly trade review").num("days"), 0);
        i = p("tag my last trade as fomo");
        assertEquals(TraderIntent.Type.TAG_TRADE, i.type);
        assertEquals("FOMO", i.word);
        is("delete my last trade", TraderIntent.Type.DELETE_TRADE);
        assertNull(p("I closed the door at 5"));
        assertNull(p("close the app"));
        assertNull(p("close my account"));
    }

    @Test
    public void calculators() {
        TraderIntent i = p("position size with capital 5 lakh risk 1 percent entry 410 stop loss 400");
        assertEquals(TraderIntent.Type.POSITION_SIZE, i.type);
        assertEquals(500000, i.num("capital"), 0);
        assertEquals(1, i.num("risk"), 0);
        assertEquals(410, i.num("entry"), 0);
        assertEquals(400, i.num("stop"), 0);
        i = p("risk reward entry 410 stop loss 400 target 430");
        assertEquals(TraderIntent.Type.RISK_REWARD, i.type);
        assertEquals(430, i.num("target"), 0);
        i = p("brokerage for intraday buying 100 shares at 410 and selling at 415");
        assertEquals(TraderIntent.Type.CHARGES, i.type);
        assertEquals("INTRADAY", i.word);
        assertEquals(100, i.num("qty"), 0);
        assertEquals(410, i.num("buy"), 0);
        assertEquals(415, i.num("sell"), 0);
        i = p("sip of 5000 a month at 12 percent for 10 years");
        assertEquals(TraderIntent.Type.SIP, i.type);
        assertEquals(5000, i.num("amount"), 0);
        assertEquals(12, i.num("rate"), 0);
        assertEquals(10, i.num("years"), 0);
        i = p("what will 1 lakh become at 12 percent in 5 years");
        assertEquals(TraderIntent.Type.LUMP_SUM, i.type);
        assertEquals(100000, i.num("amount"), 0);
        i = p("cagr if 1 lakh became 2 lakh in 5 years");
        assertEquals(TraderIntent.Type.CAGR, i.type);
        assertEquals(100000, i.num("start"), 0);
        assertEquals(200000, i.num("end"), 0);
        assertEquals(5, i.num("years"), 0);
        i = p("emi for a loan of 10 lakh at 9 percent for 20 years");
        assertEquals(TraderIntent.Type.EMI, i.type);
        assertEquals(1000000, i.num("amount"), 0);
        i = p("emi on 5 lakh at 10 percent for 36 months");
        assertEquals(3, i.num("years"), 1e-9);
        i = p("fd or debt fund for 5 lakh for 3 years");
        assertEquals(TraderIntent.Type.FD_VS_DEBT, i.type);
        assertEquals(500000, i.num("amount"), 0);
        i = p("tax on 2 lakh long term gain");
        assertEquals(TraderIntent.Type.TAX, i.type);
        assertEquals("long", i.word);
        assertEquals(200000, i.num("gain"), 0);
        assertEquals("", p("capital gains tax on 3 lakh profit").word);
        assertNotNull(p("sip calculator"));
        assertNull(p("what is sip"));
        assertNull(p("when is my emi due"));
        assertNull(p("what is capital gains tax"));
        assertNull(p("how much will 1 lakh become in nsc"));
    }

    @Test
    public void calendarAndNews() {
        is("nse holidays", TraderIntent.Type.HOLIDAYS);
        assertEquals("NEXT", p("when is the next market holiday").word);
        assertEquals("MONTH", p("market holidays this month").word);
        assertEquals(12, p("stock market holidays in december").num("month"), 0);
        assertEquals("YEAR", p("nse holidays 2027").word);
        assertEquals(2027, p("nse holidays 2027").num("year"), 0);
        is("is the market open tomorrow", TraderIntent.Type.MARKET_OPEN);
        assertEquals("2026-11-15", p("is the market open tomorrow").word);
        assertEquals("2026-11-16", p("is the market open on monday").word);
        assertEquals("2026-12-25", p("is the market open on 25th december").word);
        assertEquals("2026-11-14", p("is the stock market open today").word);
        assertEquals("NIFTY", p("when is the nifty expiry").word);
        assertEquals("SENSEX", p("sensex expiry day").word);
        assertEquals("BANK_NIFTY", p("bank nifty expiry").word);
        is("is today expiry day", TraderIntent.Type.EXPIRY_TODAY);
        TraderIntent i = p("when are TCS results");
        assertEquals(TraderIntent.Type.RESULTS_OF, i.type);
        assertEquals("tcs", i.name);
        is("when will Infosys announce results", TraderIntent.Type.RESULTS_OF);
        is("tcs results date", TraderIntent.Type.RESULTS_OF);
        is("results calendar this week", TraderIntent.Type.RESULTS_CALENDAR);
        is("which companies are reporting results today", TraderIntent.Type.RESULTS_CALENDAR);
        i = p("news on Reliance");
        assertEquals(TraderIntent.Type.NEWS, i.type);
        assertEquals("reliance", i.name);
        is("any news about TCS share", TraderIntent.Type.NEWS);
        is("why is tcs falling", TraderIntent.Type.NEWS);
        is("Infosys share news", TraderIntent.Type.NEWS);
        is("any ipo open", TraderIntent.Type.IPO);
        is("upcoming ipos", TraderIntent.Type.IPO);
        assertNull(p("what is an ipo"));
        assertNull(p("exam results today"));
        assertNull(p("election results"));
        assertNull(p("today's news"));
        assertNull(p("when does my passport expire"));
        assertNull(p("when does my insurance expire"));
        assertNull(p("holidays in 2027"));
        assertNull(p("is the shop open"));
        assertNull(p("news about the weather"));
    }

    /** The speech pipeline's normalizer drops "%" and "tell me", so the sentence arrives bare. */
    @Test
    public void percentSignsAndTellMeMayBeGone() {
        TraderIntent i = p("when infosys moves 3");
        assertEquals(PriceAlert.Kind.MOVE, i.kind);
        assertEquals(3, i.num("level"), 0);
        i = p("when reliance crosses 3000");
        assertEquals(PriceAlert.Kind.CROSS, i.kind);
        i = p("alert me when tcs falls below 2400");
        assertEquals(PriceAlert.Kind.BELOW, i.kind);
        i = p("sip of 5000 per month at 12 for 10 years");
        assertEquals(TraderIntent.Type.SIP, i.type);
        assertEquals(12, i.num("rate"), 0);
        i = p("position size capital 5 lakh risk 1 entry 410 stop loss 400");
        assertEquals(1, i.num("risk"), 0);
        assertEquals(TraderIntent.Type.EMI, p("emi for a loan of 10 lakh at 9 for 20 years").type);
        assertEquals(TraderIntent.Type.LUMP_SUM, p("what will 1 lakh become at 12 in 5 years").type);
        assertEquals("tcs", p("when are tcs's results").name);
        assertNull(p("when the shop closes at 9"));
        assertNull(p("when it reaches 5"));
        assertNull(p("if ravi falls 3"));
    }

    @Test
    public void numbersAreCleaned() {
        assertEquals("tell me when tcs crosses 350000", TraderIntent.clean("Tell me when TCS crosses ₹3.5 lakh"));
        assertEquals("5000 a month", TraderIntent.clean("5k a month"));
        assertEquals("buy 100 at 2500", TraderIntent.clean("buy 100 at Rs. 2,500"));
        List<String> none = new ArrayList<>();
        assertEquals(0, none.size());
    }
}
