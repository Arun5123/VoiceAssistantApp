package com.example.voiceassistant.features.invest;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.answers.QueryRewriter;
import com.example.voiceassistant.features.invest.InvestIntent.Type;
import com.example.voiceassistant.utils.TextMatcher;

import org.junit.Test;

public class InvestIntentTest {
    /** Same steps as SpeechProcessor before routing. */
    static String prepare(String spoken) {
        String normalized = TextMatcher.normalize(spoken.replaceAll("(?<=\\d),(?=\\d)", "")).replace(" dot ", ".");
        return QueryRewriter.clean(normalized);
    }

    private static InvestIntent parse(String spoken) {
        return InvestIntent.parse(prepare(spoken));
    }

    private static void is(Type type, String name, String spoken) {
        InvestIntent i = parse(spoken);
        assertNotNull("'" + spoken + "' not recognised", i);
        assertEquals(spoken, type, i.type);
        assertEquals(spoken, name, i.name);
    }

    @Test
    public void prices() {
        is(Type.QUOTE, "reliance", "How is Reliance doing?");
        is(Type.QUOTE, "tcs", "TCS share price");
        is(Type.QUOTE, "nifty", "Nifty today");
        is(Type.QUOTE, "sensex", "Sensex");
        is(Type.QUOTE, "infosys", "What's the share price of Infosys?");
        is(Type.QUOTE, "itc", "how's ITC doing today");
        is(Type.QUOTE, "zydus wellness", "what is the stock price of Zydus Wellness"); // unknown name: "stock" said
        is(Type.QUOTE, "tata motors", "how is Tata Motors share doing");
        is(Type.QUOTE, "hdfc bank", "price of HDFC Bank");
        is(Type.QUOTE, "tcs", "TCS today");
        is(Type.MARKET, "", "How is the market?");
        is(Type.MARKET, "", "how is the stock market today");
        is(Type.MARKET, "", "market update");
    }

    @Test
    public void watchlistAndHoldings() {
        is(Type.WATCH_ADD, "infosys", "Add Infosys to my watchlist");
        is(Type.WATCH_ADD, "infosys and tcs", "add Infosys and TCS to my watch list");
        is(Type.WATCH_REMOVE, "itc", "remove ITC from my watchlist");
        is(Type.WATCH_SHOW, "", "How is my watchlist?");
        is(Type.WATCH_SHOW, "", "what's on my watchlist");
        is(Type.WATCH_CLEAR, "", "clear my watchlist");
        is(Type.PORTFOLIO, "", "How is my portfolio?");
        is(Type.PORTFOLIO, "", "how are my stocks doing");
        is(Type.PORTFOLIO, "", "what stocks do I have");
        is(Type.HOLD_REMOVE, "tcs", "remove TCS from my portfolio");

        InvestIntent buy = parse("I bought 10 TCS at 3500");
        assertEquals(Type.BUY, buy.type);
        assertEquals("tcs", buy.name);
        assertEquals(10, buy.quantity, 0);
        assertEquals(3500, buy.price, 0);
        buy = parse("I bought 10 shares of Infosys at 1,520 rupees");
        assertEquals("infosys", buy.name);
        assertEquals(1520, buy.price, 0);
        buy = parse("I bought 25 ITC for 280.50 each");
        assertEquals(280.5, buy.price, 0);
        buy = parse("I bought ten shares of Zydus Wellness");
        assertEquals(Type.BUY, buy.type);
        assertEquals(10, buy.quantity, 0);
        assertTrue(Double.isNaN(buy.price));
        InvestIntent sell = parse("I sold 5 TCS at 3800");
        assertEquals(Type.SELL, sell.type);
        assertEquals(5, sell.quantity, 0);
        assertEquals(3800, sell.price, 0);
        assertTrue(Double.isNaN(parse("I sold 5 TCS").price));
    }

    @Test
    public void dividendsIdeasAndAlerts() {
        is(Type.DIVIDENDS, "", "Any dividends coming?");
        is(Type.DIVIDENDS, "", "any dividends coming up this week");
        is(Type.DIVIDENDS, "", "which companies are paying dividends");
        is(Type.DIVIDEND_OF, "itc", "When is the ITC dividend?");
        is(Type.DIVIDEND_OF, "infosys", "did Infosys announce a dividend");
        is(Type.YIELD, "coal india", "dividend yield of Coal India");
        is(Type.YIELD, "", "what is the dividend yield of my portfolio");
        is(Type.IDEAS, "", "Any investment ideas?");
        is(Type.IDEAS, "", "give me some stock tips");
        is(Type.IDEAS, "", "where should I invest");
        is(Type.ALERTS_OFF, "", "stop dividend alerts");
        is(Type.ALERTS_ON, "", "turn on dividend alerts");
    }

    @Test
    public void tradingOrdersAreRecognisedSoTheyCanBeRefused() {
        is(Type.TRADE, "tcs", "buy 10 shares of TCS");
        is(Type.TRADE, "my infosys", "sell my Infosys shares");
        is(Type.TRADE, "reliance", "buy Reliance");
    }

    @Test
    public void otherThingsAreLeftAlone() {
        String[] notOurs = {"how is Ravi doing", "gold rate today", "petrol price", "dollar rate", "is the iPhone in stock",
                "what is Paytm", "open Paytm", "what is a dividend", "explain dividend yield", "add this movie to my watchlist",
                "add Inception to my Netflix watchlist", "I bought milk for 50 rupees", "I bought 2 shirts for 1500", "buy milk",
                "order a pizza", "sell my old phone", "send my portfolio to Ravi", "share ideas with the team", "how is the weather",
                "what's the price of gold", "bitcoin price", "how are you", "what is the capital of France", "titan", "tell me about Infosys",
                "who is the CEO of TCS", "call Reliance customer care", "how far is the market", "is the market open near me", "stock up on rice",
                "how is my day looking", "what's on my shopping list", "add milk to my shopping list", "pay Ravi 200", "how much did I spend on Zomato",
                "order from Swiggy", "recharge my Airtel number", "when is my LIC premium due"};
        for (String s : notOurs) {
            InvestIntent i = parse(s);
            assertNull("'" + s + "' wrongly taken as " + (i == null ? "" : i.type), i);
        }
    }
}
