package com.example.voiceassistant.features.invest;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

public class MarketParseTest {
    private static final LocalDate T = Fixtures.TODAY;

    @Test
    public void miniJsonReadsObjectsArraysAndEscapes() {
        Object o = MiniJson.parse("{\"a\":[1,2.5,null,true],\"b\":{\"c\":\"x\\\"y\\u0041\"},\"n\":-3e2}");
        assertEquals(4, MiniJson.arr(o, "a").size());
        assertEquals(2.5, MiniJson.num(MiniJson.arr(o, "a").get(1)), 0);
        assertTrue(Double.isNaN(MiniJson.num(MiniJson.arr(o, "a").get(2))));
        assertEquals("x\"yA", MiniJson.str(MiniJson.obj(o, "b"), "c"));
        assertEquals(-300, MiniJson.num(o, "n"), 0);
        assertNull(MiniJson.parse("<!DOCTYPE html><html>"));
        assertNull(MiniJson.parse("{\"a\":"));
        assertNull(MiniJson.parse(null));
        assertTrue(o instanceof Map);
    }

    @Test
    public void quoteReadsPriceChangeTrendAndRange() {
        Quote q = Fixtures.quote("ITC.NS", 285, 280, 250, 300, 412, 252);
        assertNotNull(q);
        assertEquals("ITC.NS", q.symbol);
        assertFalse(q.index);
        assertEquals(T, q.day);
        assertEquals(285, q.price, 0.001);
        assertEquals(280, q.prevClose, 0.001); // the null candle is skipped; chartPreviousClose (a year back) is not used
        assertEquals(5, q.dayChange(), 0.001);
        assertEquals(1.786, q.dayPct(), 0.01);
        assertEquals(14.0, q.monthPct(), 0.01);
        assertEquals(-5.0, q.yearPct(), 0.01);
        assertEquals((285 - 252) / 160.0, q.position(), 0.001);
    }

    @Test
    public void dividendsAreTrailingTwelveMonthsOnly() {
        Quote q = Fixtures.quote("ITC.NS", 290, 280, 250, 300, 412, 252);
        assertEquals(3, q.dividends.size());
        assertEquals(14.5, q.trailingDividend(T), 0.001); // the one 500 days back is left out
        assertEquals(5.0, q.yieldPct(T), 0.001);
        assertEquals(8.0, q.lastDividend().amount, 0);
        assertEquals(T.minusDays(170), q.lastDividend().exDate);
    }

    @Test
    public void badRepliesGiveNoQuote() {
        assertNull(Quote.parse(null));
        assertNull(Quote.parse("Too Many Requests"));
        assertNull(Quote.parse("{\"chart\":{\"result\":null,\"error\":{\"code\":\"Not Found\"}}}"));
        assertNull(Quote.parse("{\"chart\":{\"result\":[{\"meta\":{\"symbol\":\"X\"}}]}}"));
    }

    @Test
    public void indexIsRecognised() {
        Quote q = Quote.parse(Fixtures.chart("^NSEI", "INDEX", 25144, 25299, 22600, 25800, 26373, 22180));
        assertTrue(q.index);
    }

    @Test
    public void searchPrefersTheNseListing() {
        Stock s = SymbolSearch.pick(Fixtures.SEARCH);
        assertEquals("ZYDUSWELL.NS", s.symbol);
        assertEquals("Zydus Wellness", s.name);
        assertNull(SymbolSearch.pick("{\"quotes\":[{\"symbol\":\"AAPL\",\"quoteType\":\"EQUITY\"}]}"));
        assertNull(SymbolSearch.pick("Too Many Requests"));
        // A bundled share keeps its spoken name.
        assertEquals("Infosys", SymbolSearch.pick("{\"quotes\":[{\"symbol\":\"INFY.NS\",\"quoteType\":\"EQUITY\",\"longname\":\"Infosys Limited\"}]}").name);
    }

    @Test
    public void bseListGivesDividendsOnly() {
        List<DividendEvent> events = DividendEvent.parse(Fixtures.BSE);
        assertEquals(3, events.size()); // the split and the row with a bad date are dropped
        assertEquals("ZZBSEONLY", events.get(0).code); // soonest first
        DividendEvent itc = events.get(1);
        assertEquals(LocalDate.of(2026, 11, 16), itc.exDate);
        assertEquals(6.5, itc.amount, 0);
        assertEquals("interim", itc.kind);
        assertEquals("ITC|2026-11-16", itc.key());
        assertEquals(0, events.get(0).amount, 0);
        assertTrue(DividendEvent.parse("<html>").isEmpty());
        assertTrue(DividendEvent.parse("{}").isEmpty());
    }

    @Test
    public void eventsMatchSharesByCodeOrCompanyName() {
        List<DividendEvent> events = DividendEvent.parse(Fixtures.BSE);
        assertTrue(events.get(1).isFor(Symbols.known("itc")));
        assertTrue(events.get(0).isFor(Symbols.known("coal india"))); // code differs, company name matches
        assertFalse(events.get(1).isFor(Symbols.known("tcs")));
        assertFalse(events.get(1).isFor(Symbols.NIFTY));
        List<DividendEvent> mine = DividendEvent.forStocks(events, Arrays.asList(Symbols.known("tcs"), Symbols.known("itc")), T, T.plusDays(10));
        assertEquals(1, mine.size()); // TCS is 19 days away
        assertEquals("ITC", mine.get(0).code);
    }

    @Test
    public void symbolsKnowSpokenNamesAndForgiveSmallSlips() {
        assertEquals("RELIANCE.NS", Symbols.known("reliance").symbol);
        assertEquals("RELIANCE.NS", Symbols.known("the Reliance Industries shares").symbol);
        assertEquals("LT.NS", Symbols.known("l and t").symbol);
        assertEquals("M&M.NS", Symbols.known("mahindra and mahindra").symbol);
        assertEquals("^NSEI", Symbols.known("nifty 50").symbol);
        assertNull(Symbols.known("ravi"));
        assertNull(Symbols.known("infosis")); // routing never guesses
        assertEquals("INFY.NS", Symbols.find("infosis").symbol);
        assertEquals("RELIANCE.NS", Symbols.find("relianse").symbol);
        assertNull(Symbols.find("ravi"));
        assertNull(Symbols.find("gold"));
        assertEquals("TCS", Symbols.bySymbol("tcs.ns").name);
        assertEquals("Reliance Industries", Stock.spokenName("RELIANCE INDUSTRIES LTD"));
        assertEquals("tata consultancy services", Stock.plainName("Tata Consultancy Services Ltd."));
    }
}
