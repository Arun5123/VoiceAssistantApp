package com.example.voiceassistant.features.fundamentals;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** The sentence parser: what each phrase asks, and what it leaves alone. */
public class FundIntentTest {
    private static void is(String phrase, FundIntent.Type type, String name, String word) {
        FundIntent i = FundIntent.parse(phrase);
        assertNotNull("not parsed: " + phrase, i);
        assertEquals(phrase, type, i.type);
        assertEquals(phrase, name, i.name);
        if (word != null) assertEquals(phrase, word, i.word);
    }

    private static void no(String... phrases) {
        for (String p : phrases) assertNull("should not be ours: " + p, FundIntent.parse(p));
    }

    @Test
    public void analyse() {
        is("analyse TCS", FundIntent.Type.ANALYSE, "tcs", null);
        is("analyze Infosys", FundIntent.Type.ANALYSE, "infosys", null);
        is("fundamentals of Infosys", FundIntent.Type.ANALYSE, "infosys", null);
        is("fundamental analysis of Tata Power", FundIntent.Type.ANALYSE, "tata power", null);
        is("tell me everything about ITC", FundIntent.Type.ANALYSE, "itc", null);
        is("give me all the details of Reliance", FundIntent.Type.ANALYSE, "reliance", null);
        is("analyse Kaynes Technology share", FundIntent.Type.ANALYSE, "kaynes technology", null);
        is("how are the fundamentals of HDFC Bank", FundIntent.Type.ANALYSE, "hdfc bank", null);
    }

    @Test
    public void directQuestions() {
        is("PE of Infosys", FundIntent.Type.PE, "infosys", null);
        is("what is the P/E ratio of TCS", FundIntent.Type.PE, "tcs", null);
        is("what's Reliance PE", FundIntent.Type.PE, "reliance", null);
        is("is TCS expensive", FundIntent.Type.EXPENSIVE, "tcs", null);
        is("is Infosys cheap right now", FundIntent.Type.EXPENSIVE, "infosys", null);
        is("profit of Reliance last quarter", FundIntent.Type.PROFIT, "reliance", "profit");
        is("what is the revenue of TCS", FundIntent.Type.PROFIT, "tcs", "revenue");
        is("is Infosys profit growing", FundIntent.Type.PROFIT, "infosys", "profit");
        is("how much profit did Wipro make", FundIntent.Type.PROFIT, "wipro", "profit");
        is("is Tata Power's debt high", FundIntent.Type.DEBT, "tata power", null);
        is("what is the debt of Adani Ports", FundIntent.Type.DEBT, "adani ports", null);
        is("does Reliance have a lot of debt", FundIntent.Type.DEBT, "reliance", null);
        is("promoter holding in Adani Ports", FundIntent.Type.HOLDER, "adani ports", "promoter");
        is("did FIIs buy or sell HDFC Bank", FundIntent.Type.HOLDER, "hdfc bank", "fii");
        is("are FIIs buying TCS", FundIntent.Type.HOLDER, "tcs", "fii");
        is("what are DIIs doing in ITC", FundIntent.Type.HOLDER, "itc", "dii");
        is("shareholding pattern of Reliance", FundIntent.Type.HOLDER, "reliance", "all");
        is("who owns Infosys", FundIntent.Type.HOLDER, "infosys", "all");
        is("is any promoter share pledged in Adani Ports", FundIntent.Type.PLEDGE, "adani ports", null);
        is("are Zee promoter shares pledged", FundIntent.Type.PLEDGE, "zee", null);
        is("promoter pledge of Vedanta", FundIntent.Type.PLEDGE, "vedanta", null);
        is("market cap of ITC", FundIntent.Type.MCAP, "itc", null);
        is("EPS of TCS", FundIntent.Type.METRIC, "tcs", "eps");
        is("book value of ITC", FundIntent.Type.METRIC, "itc", "pb");
        is("ROE of Infosys", FundIntent.Type.METRIC, "infosys", "roe");
    }

    @Test
    public void compareAndPortfolio() {
        FundIntent i = FundIntent.parse("compare TCS and Infosys");
        assertEquals(FundIntent.Type.COMPARE, i.type);
        assertEquals("tcs", i.name);
        assertEquals("infosys", i.other);
        i = FundIntent.parse("TCS vs Infosys");
        assertEquals("infosys", i.other);
        i = FundIntent.parse("which is cheaper TCS or Infosys");
        assertEquals(FundIntent.Type.COMPARE, i.type);
        is("analyse my portfolio", FundIntent.Type.PORTFOLIO, "", "analyse");
        is("analyze my stocks", FundIntent.Type.PORTFOLIO, "", "analyse");
        is("which of my stocks is most expensive", FundIntent.Type.PORTFOLIO, "", "dear");
        is("which of my stocks is the cheapest", FundIntent.Type.PORTFOLIO, "", "cheap");
        is("which of my stocks has the highest pe", FundIntent.Type.PORTFOLIO, "", "dear");
    }

    @Test
    public void everydayPhrasesAreLeftAlone() {
        no("how is TCS doing", "TCS share price", "dividend yield of Reliance", "when are TCS results", "tell me about Infosys", "how is my portfolio",
                "analyse my WhatsApp messages", "analyse my day", "is petrol expensive", "is gold cheap", "market cap of bitcoin", "is the iPhone expensive",
                "compare iPhone and Samsung", "compare apples and oranges", "profit of my shop", "what is the pe ratio", "what is PE", "what is a promoter",
                "is my gold pledged", "who owns that car", "everything about the moon", "fundamentals of cooking", "debt of the country", "is India's debt high",
                "what is the debt to equity ratio", "add Infosys to my watchlist", "what is my profit", "how much profit did I make", "analyse this photo",
                "buy 10 shares of TCS", "is the market cheap");
    }
}
