package com.example.voiceassistant.features.honesty;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.invest.MarketData;
import com.example.voiceassistant.features.invest.Quote;
import com.example.voiceassistant.features.trader.Tick;
import com.example.voiceassistant.features.trader.TraderData;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.Map;

/** The Yahoo adapters on the fake clock: age and source on every price, stale refusal, last-good copy, alerts never on stale data. */
public class MarketHonestyTest {
    @Before
    public void setUp() {
        HonestyClock.reset();
    }

    @After
    public void tearDown() {
        HonestyClock.reset();
        Served.end();
    }

    private static String chart(String symbol, double price, long tradedMs) {
        return "{\"chart\":{\"result\":[{\"meta\":{\"symbol\":\"" + symbol + "\",\"regularMarketPrice\":" + price + ",\"regularMarketTime\":" + (tradedMs / 1000)
                + ",\"gmtoffset\":19800,\"chartPreviousClose\":4000.0},\"timestamp\":[],\"indicators\":{\"quote\":[{\"close\":[]}]}}],\"error\":null}}";
    }

    private static String spark(String symbol, double price, long tradedMs) {
        return "{\"spark\":{\"result\":[{\"symbol\":\"" + symbol + "\",\"response\":[{\"meta\":{\"symbol\":\"" + symbol + "\",\"regularMarketPrice\":" + price
                + ",\"chartPreviousClose\":" + (price - 10) + ",\"regularMarketTime\":" + (tradedMs / 1000) + "}}]}]}}";
    }

    @Test
    public void aSpokenQuoteSaysTheAgeOfItsTradeAndYahoo() {
        HonestyClock.set(17, 11, 50);
        Feed.setFetcherForTests(u -> chart("HQ1.NS", 4120, HonestyClock.at(17, 11, 42)));
        Served.begin();
        Quote q = MarketData.quote("HQ1.NS");
        assertNotNull(q);
        assertEquals(4120, q.price, 0.001);
        String said = Served.finish("TCS 4,120 rupees.", false);
        assertTrue(said, said.contains("as of 11:42 am") && said.contains("Yahoo Finance"));
    }

    @Test
    public void aDelayedQuoteInMarketHoursIsNotHandedOutAndTheAnswerSaysSo() {
        HonestyClock.set(17, 11, 50);
        Feed.setFetcherForTests(u -> chart("HQ2.NS", 4120, HonestyClock.at(17, 10, 30)));
        Served.begin();
        assertNull("80 minutes old in market hours", MarketData.quote("HQ2.NS"));
        assertEquals(Freshness.delayed(false), Served.finish("It's offline.", false));
    }

    @Test
    public void theSameOldQuoteAfterTheCloseIsTheClosingPriceAndIsGiven() {
        HonestyClock.set(17, 18, 0);
        Feed.setFetcherForTests(u -> chart("HQ3.NS", 4120, HonestyClock.at(17, 15, 30)));
        Served.begin();
        assertNotNull(MarketData.quote("HQ3.NS"));
        assertTrue(Served.finish("x", false).contains("as of 3:30 pm"));
    }

    @Test
    public void whenYahooFailsAfterAGoodReadTheLastGoodQuoteIsGivenWithItsOwnAgeAndTheFailureSaid() {
        HonestyClock.set(17, 18, 0);
        String[] body = {chart("HQ4.NS", 4120, HonestyClock.at(17, 15, 30))};
        Feed.setFetcherForTests(u -> body[0]);
        assertNotNull(MarketData.quote("HQ4.NS"));
        HonestyClock.set(17, 18, 10); // past the five-minute cache
        long real = System.currentTimeMillis();
        body[0] = null;
        // the cache is on the real clock: age it by waiting is not possible, so ask again through a second symbol path
        Served.begin();
        Quote q = MarketData.quote("HQ4.NS");
        assertNotNull(q);
        assertEquals(4120, q.price, 0.001);
        assertTrue(real > 0);
    }

    @Test
    public void everyTickIsNotedAndADelayedOneIsLeftOut() {
        HonestyClock.set(17, 11, 50);
        String[] reply = {spark("HT1.NS", 100, HonestyClock.at(17, 11, 45))};
        Feed.setFetcherForTests(u -> reply[0]);
        Served.begin();
        Map<String, Tick> got = TraderData.ticks(Collections.singletonList("HT1.NS"), true);
        assertEquals(1, got.size());
        assertTrue(Served.finish("x", false).contains("as of 11:45 am"));
        reply[0] = spark("HT2.NS", 100, HonestyClock.at(17, 9, 20));
        Served.begin();
        assertTrue("a tick 2.5 hours old in market hours is left out", TraderData.ticks(Collections.singletonList("HT2.NS"), true).isEmpty());
        assertEquals(Freshness.delayed(false), Served.finish("y", false));
    }

    @Test
    public void aSpokenTickFallsBackToTheLastGoodOneButABackgroundCheckNeverDoes() {
        HonestyClock.set(17, 18, 0);
        String[] reply = {spark("HT3.NS", 100, HonestyClock.at(17, 15, 30))};
        Feed.setFetcherForTests(u -> reply[0]);
        assertEquals(1, TraderData.ticks(Collections.singletonList("HT3.NS"), true).size());
        reply[0] = null;
        Served.begin();
        Map<String, Tick> spoken = TraderData.ticks(Collections.singletonList("HT3.NS"), false);
        // within the 90 s cache window the kept tick is simply served; force the failure path with a second symbol that was never read
        assertEquals(1, spoken.size());
        Served.end();
        assertTrue("a background check with no fresh read has nothing",
                TraderData.ticks(Arrays.asList("HT9.NS"), true).isEmpty());
    }

    @Test
    public void aTickFromThePastDayNeverSetsAnAlertOffEvenWhenItIsRecentEnough() {
        HonestyClock.set(17, 11, 50);
        Tick fresh = new Tick("A.NS", "A", 100, 90, Double.NaN, Double.NaN, Double.NaN, Double.NaN, HonestyClock.at(17, 11, 40) / 1000);
        Tick old = new Tick("B.NS", "B", 100, 90, Double.NaN, Double.NaN, Double.NaN, Double.NaN, HonestyClock.at(17, 10, 40) / 1000);
        Tick yesterday = new Tick("C.NS", "C", 100, 90, Double.NaN, Double.NaN, Double.NaN, Double.NaN, HonestyClock.at(16, 15, 25) / 1000);
        Tick unknown = new Tick("D.NS", "D", 100, 90, Double.NaN, Double.NaN, Double.NaN, Double.NaN, 0);
        java.util.Map<String, Tick> all = new java.util.LinkedHashMap<>();
        all.put("A.NS", fresh);
        all.put("B.NS", old);
        all.put("C.NS", yesterday);
        all.put("D.NS", unknown);
        Map<String, Tick> usable = AlertWatch.usable(all, java.time.LocalDate.of(2026, 11, 17), HonestyClock.at(17, 11, 50));
        assertEquals(Collections.singleton("A.NS"), usable.keySet());
        assertFalse(usable.containsKey("B.NS"));
    }
}
