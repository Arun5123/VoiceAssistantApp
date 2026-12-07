package com.example.voiceassistant.features.markets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** What the markets feature takes, and what it must leave to others. */
public class MarketsIntentTest {

    private static MarketsIntent p(String s) {
        MarketsIntent i = MarketsIntent.parse(s);
        assertNotNull(s, i);
        return i;
    }

    @Test
    public void breakouts() {
        assertEquals("BOTH", p("today's breakouts").word);
        assertEquals("BOTH", p("Show me breakout stocks").word);
        assertEquals("IN", p("breakout stocks in India").word);
        assertEquals("IN", p("any nifty breakouts today").word);
        assertEquals("US", p("US breakout stocks").word);
        assertEquals("US", p("which stocks are breaking out in america").word);
        assertEquals(MarketsIntent.Type.BREAKOUTS, p("what are today's breakout stocks").type);
    }

    @Test
    public void goldAndSilver() {
        MarketsIntent d = p("gold rate today in Dubai");
        assertEquals(MarketsIntent.Type.METALS, d.type);
        assertEquals("GOLD", d.word);
        assertEquals("DUBAI", d.region);
        assertEquals("INDIA", p("gold price in India").region);
        assertEquals("USA", p("what is the gold price in the US").region);
        assertEquals("SILVER", p("silver rate in dubai").word);
        assertEquals("", p("gold and silver rates today").word);
        assertEquals("GOLD", p("22 carat gold rate").word);
        assertEquals("SILVER", p("how is silver doing in india today").word);
        assertEquals("INDIA", p("gold and silver rates in india today").region);
    }

    @Test
    public void currencies() {
        assertEquals(MarketsIntent.Type.FX_ALL, p("rupee update").type);
        assertEquals("USD", p("how is the rupee doing against the dollar today").word);
        assertEquals(MarketsIntent.Type.FX_ALL, p("currency update").type);
        assertEquals(MarketsIntent.Type.FX_ALL, p("currency rates today").type);
        MarketsIntent e = p("rupee against the euro");
        assertEquals(MarketsIntent.Type.FX_ONE, e.type);
        assertEquals("EUR", e.word);
        assertEquals("GBP", p("how is the rupee doing against the pound").word);
        assertEquals("AED", p("dirham rate today").word);
        assertEquals("EUR", p("euro rate today").word);
    }

    @Test
    public void switchesAndRefresh() {
        assertEquals(MarketsIntent.Type.AUTO_OFF, p("stop the market scans").type);
        assertEquals(MarketsIntent.Type.AUTO_ON, p("turn on the breakout scan updates").type);
        assertEquals(MarketsIntent.Type.AUTO_ON, p("start the market scans").type);
        assertEquals(MarketsIntent.Type.REFRESH, p("refresh the market data").type);
        assertEquals(MarketsIntent.Type.REFRESH, p("scan the market again").type);
    }

    @Test
    public void leftToOthers() {
        String[] not = {
                "international gold price", "dollar rate", "what is the dollar rate today", "usd inr", "dollar to rupee", "crude oil price",
                "gold loan interest rate", "sovereign gold bond price", "gold etf price", "silver jewellery price", "gold rate in chennai",
                "tell me when gold crosses 70000", "I bought gold for 5000 rupees", "buy gold", "my gold savings",
                "I spent 250 rupees on lunch", "I bought milk for 50 rupees", "my balance this month", "convert 5 dollars to rupees",
                "what is 100 euro in rupees", "Convert 5 km to miles", "top gainers", "nifty expiry", "market holidays",
                "tell me when Reliance crosses 3000", "which sectors are strong", "my salary is 60000", "the rupee symbol",
                "what is a breakout", "why did the stock break out", "set an alert when TCS breaks out", "good morning", "silver medal winner",
                "how much is the rent", "gold", "silver", "gold rate today", "gold price", "silver price in dollars", "how is the rupee doing", "how is the rupee today", "gold price in Chennai", "what is the price of gold"
        };
        for (String s : not) {
            MarketsIntent i = MarketsIntent.parse(s);
            if (i != null && !s.equals("silver medal winner")) throw new AssertionError("should not take: " + s + " -> " + i.type);
        }
        // "silver medal winner" has no rate word and is left alone too
        assertNull(MarketsIntent.parse("silver medal winner"));
    }

    @Test
    public void longSentencesAreNotOurs() {
        assertNull(MarketsIntent.parse("my friend told me yesterday that the gold rate in dubai was very high compared to what we paid last year"));
    }
}
