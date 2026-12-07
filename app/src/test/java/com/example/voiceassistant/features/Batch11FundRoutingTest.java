package com.example.voiceassistant.features;

import static org.junit.Assert.fail;

import org.junit.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Batch 11 fundamentals feature: its phrases reach it through the real registry order, and it takes nothing that
 * belonged to the share features (invest), the trader, the interest schemes, other finance features, built-ins or the web answers.
 */
public class Batch11FundRoutingTest {
    private static final Map<String, String> OURS = new LinkedHashMap<>();

    private static void p(String... phrases) {
        for (String s : phrases) OURS.put(s, "FundFeature");
    }

    static {
        p("analyse TCS", "analyze Infosys", "analyse Infosys share", "fundamentals of Infosys", "tell me everything about ITC", "give me all the details of Reliance",
                "fundamental analysis of Tata Power", "how are the fundamentals of HDFC Bank", "analyse Kaynes Technology share",
                "PE of Infosys", "what is the PE ratio of TCS", "what is the P/E of Reliance", "is TCS expensive", "is Infosys cheap", "is Tata Steel overvalued",
                "profit of Reliance last quarter", "what is the revenue of TCS", "is Infosys profit growing", "how much profit did Wipro make",
                "is Tata Power's debt high", "what is the debt of Adani Ports", "does Reliance have a lot of debt",
                "promoter holding in Adani Ports", "did FIIs buy or sell HDFC Bank", "are FIIs buying TCS", "what are DIIs doing in ITC", "shareholding pattern of Reliance",
                "who owns Infosys", "is any promoter share pledged in Adani Ports", "are Vedanta promoter shares pledged", "promoter pledge of Vedanta",
                "market cap of ITC", "market capitalisation of Infosys", "EPS of TCS", "book value of ITC", "ROE of Infosys", "price to book of HDFC Bank",
                "compare TCS and Infosys", "compare TCS with Infosys", "TCS vs Infosys", "which is cheaper TCS or Infosys",
                "analyse my portfolio", "analyze my stocks", "which of my stocks is most expensive", "which of my stocks is the cheapest", "which of my stocks has the highest PE");
    }

    /** Neighbours that keep their owner ("-" = built-in or web answer). */
    private static final Map<String, String> KEPT = new LinkedHashMap<>();

    private static void k(String owner, String... phrases) {
        for (String s : phrases) KEPT.put(s, owner);
    }

    static {
        k("InvestFeature", "how is TCS doing", "TCS share price", "how is Reliance doing", "dividend yield of Reliance", "how is HDFC Bank doing", "how is my portfolio",
                "how is my watchlist", "add Infosys to my watchlist", "I bought 10 TCS at 3500", "when is the ITC dividend", "any dividends coming", "how is the market",
                "any investment ideas", "what is the price of Infosys share");
        k("TraderFeature(early)", "when are TCS results", "TCS results date", "news on Reliance", "top gainers today", "market breadth", "how is the IT sector doing",
                "which of my stocks hit a 52 week high", "tell me when Reliance crosses 3000", "NSE holidays");
        k("WhatsAppFeature", "analyse my WhatsApp messages");
        k("SchemesFeature", "best interest scheme", "PPF interest rate", "my FD gives 6.5 percent");
        k("-", "tell me about Infosys", "who is the CEO of TCS", "what is a dividend", "what is the stock market", "what is PE", "what is a promoter",
                "analyse my day", "is petrol expensive", "is gold cheap", "market cap of bitcoin", "is the iPhone expensive", "compare iPhone and Samsung",
                "compare apples and oranges", "profit of my shop", "is my gold pledged", "everything about the moon", "fundamentals of cooking", "is India's debt high",
                "what is the debt to equity ratio", "what is my profit", "gold rate today", "petrol price", "how is the weather", "what is the repo rate", "what is an IPO",
                "exam results today", "what is capital gains tax");
    }

    private static String owner(String spoken) {
        return Batch9CollisionTest.firstMatch(Batch9CollisionTest.prepare(spoken)).replace("(early)", "");
    }

    @Test
    public void fundamentalsPhrasesReachTheFundamentalsFeature() {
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
            String want = e.getValue().replace("(early)", "");
            String got = owner(e.getKey());
            if (!got.equals(want)) problems.add("'" + e.getKey() + "': expected " + want + " but got " + got);
        }
        if (!problems.isEmpty()) fail(problems.size() + " routing problems:\n" + String.join("\n", problems));
    }

    @Test
    public void commonCommandsAreNotStolenByFundamentals() {
        List<String> problems = new ArrayList<>();
        for (String s : Batch9CollisionTest.COMMON) {
            String got = owner(s);
            if (got.equals("FundFeature")) problems.add("'" + s + "' taken by " + got);
        }
        if (!problems.isEmpty()) fail(problems.size() + " stolen:\n" + String.join("\n", problems));
    }
}
