package com.example.voiceassistant.features.invest;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class PortfolioTest {
    private static final Stock TCS = Symbols.known("tcs");
    private static final Stock ITC = Symbols.known("itc");
    private static final Stock INFY = Symbols.known("infosys");

    @Test
    public void buyingAveragesTheCost() {
        List<Portfolio.Holding> h = Portfolio.buy(new ArrayList<>(), TCS, 10, 3500);
        h = Portfolio.buy(h, TCS, 10, 3700);
        h = Portfolio.buy(h, ITC, 100, 280);
        assertEquals(2, h.size());
        assertEquals(20, Portfolio.find(h, TCS).quantity, 0);
        assertEquals(3600, Portfolio.find(h, TCS).cost, 0.001);
    }

    @Test
    public void sellingKeepsTheCostAndRemovesAnEmptyHolding() {
        List<Portfolio.Holding> h = Portfolio.buy(new ArrayList<>(), TCS, 10, 3500);
        h = Portfolio.sell(h, TCS, 4);
        assertEquals(6, Portfolio.find(h, TCS).quantity, 0);
        assertEquals(3500, Portfolio.find(h, TCS).cost, 0);
        h = Portfolio.sell(h, TCS, 99);
        assertNull(Portfolio.find(h, TCS));
        assertTrue(Portfolio.sell(h, ITC, 1).isEmpty());
    }

    @Test
    public void summaryHasValueGainBestAndWorst() {
        List<Portfolio.Holding> h = Portfolio.buy(new ArrayList<>(), TCS, 10, 3500);
        h = Portfolio.buy(h, ITC, 100, 300);
        h = Portfolio.buy(h, INFY, 5, 1500);
        Map<String, Quote> quotes = new HashMap<>();
        quotes.put(TCS.symbol, Fixtures.quote(TCS.symbol, 3850, 3800, 3600, 3400, 4000, 3000)); // +10%
        quotes.put(ITC.symbol, Fixtures.quote(ITC.symbol, 285, 287, 260, 400, 412, 252));       // -5%
        Portfolio.Summary s = Portfolio.summarize(h, quotes);
        assertEquals(38500 + 28500, s.value, 0.01);
        assertEquals(35000 + 30000, s.invested, 0.01);
        assertEquals(2000, s.gain, 0.01);
        assertEquals(10 * 50 - 100 * 2, s.dayChange, 0.01);
        assertSame(TCS, s.best.holding.stock);
        assertSame(ITC, s.worst.holding.stock);
        assertEquals(1, s.unpriced.size()); // Infosys had no quote
        assertEquals(3.077, s.gainPct(), 0.01);
    }

    @Test
    public void storedTextRoundTrips() {
        List<Portfolio.Holding> h = Portfolio.buy(new ArrayList<>(), TCS, 10, 3500.5);
        h = Portfolio.buy(h, new Stock("ZYDUSWELL.NS", "Zydus\tWellness"), 2.5, 1800);
        List<Portfolio.Holding> back = Portfolio.decode(Portfolio.encode(h));
        assertEquals(2, back.size());
        assertEquals(3500.5, back.get(0).cost, 0.0001);
        assertEquals("Zydus Wellness", back.get(1).stock.name);
        assertEquals(2.5, back.get(1).quantity, 0.0001);
        assertTrue(Portfolio.decode("garbage\nTCS.NS\tTCS\tx\ty\n").isEmpty());
        assertTrue(Portfolio.decode(null).isEmpty());
        List<Stock> watch = Portfolio.decodeStocks(Portfolio.encodeStocks(java.util.Arrays.asList(TCS, ITC)));
        assertEquals(java.util.Arrays.asList(TCS, ITC), watch);
        assertEquals("ITC", watch.get(1).name);
    }
}
