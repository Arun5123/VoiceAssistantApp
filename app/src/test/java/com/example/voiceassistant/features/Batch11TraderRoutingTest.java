package com.example.voiceassistant.features;

import static org.junit.Assert.fail;

import org.junit.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Batch 11 trader feature: its phrases reach it through the real registry order, and it takes nothing
 * that belonged to the share features, the interest schemes, other finance features, built-ins or the web answers.
 */
public class Batch11TraderRoutingTest {
    private static final Map<String, String> OURS = new LinkedHashMap<>();

    private static void p(String owner, String... phrases) {
        for (String s : phrases) OURS.put(s, owner);
    }

    static {
        p("TraderFeature",
                // alerts
                "tell me when Reliance crosses 3000", "tell me when Reliance falls below 2800", "alert me if TCS goes above 3500", "tell me when Infosys moves 3 percent",
                "set a price alert for Reliance at 3000", "what are my price alerts", "show my price alerts", "delete the Reliance price alert", "delete all my price alerts",
                "tell me when Nifty crosses 25000", "tell me when Infosys moves 3%", "SIP of 5,000 per month at 12% for 10 years", "when are Infosys's results",
                // notes
                "give me a market open brief every morning", "turn on the market close brief", "stop the market brief", "give me the market closing brief",
                // movers
                "top gainers today", "top losers today", "show me the top gainers and losers", "market breadth", "how are the sectors doing", "which sectors are strong today",
                "how is the IT sector doing", "which of my stocks hit a 52 week high",
                // other markets
                "international gold price", "gold price in dollars", "crude oil price", "brent crude price", "usd inr", "how is the rupee doing", "bitcoin price", "how is bitcoin doing",
                "how is wall street doing", "global markets", "silver price in dollars",
                // journal
                "log trade bought 50 Tata Power at 410 stop loss 400 target 430", "exited Tata Power at 425", "what trades are open", "what is my win rate",
                "what are my biggest trading mistakes", "weekly trade review", "tag my last trade as fomo",
                // calculators
                "position size capital 5 lakh risk 1 percent entry 410 stop loss 400", "risk reward entry 410 stop loss 400 target 430",
                "brokerage for intraday buying 100 shares at 410 and selling at 415", "SIP of 5000 a month at 12 percent for 10 years",
                "what will 1 lakh become at 12 percent in 5 years", "CAGR if 1 lakh became 2 lakh in 5 years", "EMI for a loan of 10 lakh at 9 percent for 20 years",
                "FD or debt fund for 5 lakh for 3 years", "tax on 2 lakh long term gain", "capital gains tax on 3 lakh profit",
                // calendar and news
                "NSE holidays", "when is the next market holiday", "is the market open tomorrow", "is the stock market open today", "when is the nifty expiry", "sensex expiry day",
                "is today expiry day", "when are TCS results", "TCS results date", "which companies are reporting results today", "news on Reliance", "why is TCS falling",
                "any IPO open", "upcoming IPOs");
    }

    /** Phrases next to the trader feature that keep their old owner ("-" = no feature: built-in or web answer). */
    private static final Map<String, String> KEPT = new LinkedHashMap<>();

    private static void k(String owner, String... phrases) {
        for (String s : phrases) KEPT.put(s, owner);
    }

    static {
        k("InvestFeature", "how is Reliance doing", "TCS share price", "Nifty today", "how is the market", "Sensex", "how is my portfolio", "any dividends coming",
                "add Infosys to my watchlist", "how is my watchlist", "I bought 10 TCS at 3500", "I sold 5 TCS at 3800", "buy 10 shares of TCS", "any investment ideas",
                "where should I invest", "how is HDFC Bank doing", "stop dividend alerts", "when is the ITC dividend", "how is Bank Nifty");
        k("SchemesFeature", "best interest scheme", "PPF interest rate", "where should I keep 1 lakh for 1 year", "my FD gives 6.5 percent", "how much will 1 lakh become in NSC",
                "SBI FD rate");
        k("VaultFeature", "when does my passport expire", "when does my insurance expire");
        k("InvestFeature", "how did the market close today");
        k("BillPlanFeature", "plan my bills this month", "can I afford my bills");
        k("BillDueFeature", "when is my electricity bill due");
        k("BillCardsFeature", "any bills due this week", "any bills due", "my bills", "upcoming bills"); // P16a bills merge
        k("MoneyFeature", "I spent 250 rupees on lunch", "my salary is 60000", "I bought milk for 50 rupees", "got 5000 salary");
        k("ExpensesFeature", "how much did I spend today", "when is my credit card bill due");
        k("-", "gold rate today", "dollar rate", "petrol price", "what is a dividend", "what is PPF", "what is Paytm", "home loan interest rate", "is the iPhone in stock",
                "who is the CEO of TCS", "tell me about Infosys", "add this movie to my watchlist", "buy milk", "what is the repo rate", "how is the weather",
                "open Paytm", "today's news", "cricket score", "what is an IPO", "what is SIP", "what is capital gains tax", "what is EMI", "exam results today",
                "what is the stock market", "convert 100 dollars to rupees", "how much is 100 dollars in rupees",
                "gold price in Chennai", "tell me when Ravi reaches home", "set an alert for 5 pm", "how to apply for an IPO", "news about the weather");
    }

    private static String owner(String spoken) {
        return Batch9CollisionTest.firstMatch(Batch9CollisionTest.prepare(spoken)).replace("(early)", "");
    }

    @Test
    public void traderPhrasesReachTheTrader() {
        List<String> problems = new ArrayList<>();
        for (Map.Entry<String, String> e : OURS.entrySet()) {
            String got = owner(e.getKey());
            if (!got.equals(e.getValue())) problems.add("'" + e.getKey() + "': expected " + e.getValue() + " but got " + got);
        }
        if (!problems.isEmpty()) fail(problems.size() + " routing problems:\n" + String.join("\n", problems));
    }

    @Test
    public void neighbouringPhrasesKeepTheirOwner() {
        List<String> problems = new ArrayList<>();
        for (Map.Entry<String, String> e : KEPT.entrySet()) {
            String got = owner(e.getKey());
            if (!got.equals(e.getValue())) problems.add("'" + e.getKey() + "': expected " + e.getValue() + " but got " + got);
        }
        if (!problems.isEmpty()) fail(problems.size() + " routing problems:\n" + String.join("\n", problems));
    }

    @Test
    public void commonCommandsAreNotStolenByTheTrader() {
        List<String> problems = new ArrayList<>();
        for (String s : Batch9CollisionTest.COMMON) {
            String got = owner(s);
            if (got.equals("TraderFeature")) problems.add("'" + s + "' taken by " + got);
        }
        if (!problems.isEmpty()) fail(problems.size() + " stolen:\n" + String.join("\n", problems));
    }
}
