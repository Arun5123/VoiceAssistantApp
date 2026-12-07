package com.example.voiceassistant.features.honesty;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** Every spoken price says its age and source; a delayed price is refused in market hours. */
public class ServedTest {
    @Before
    public void setUp() {
        HonestyClock.reset();
    }

    @After
    public void tearDown() {
        HonestyClock.reset();
        Served.end();
    }

    @Test
    public void aFreshPriceSaysItsAgeAndSource() {
        HonestyClock.set(17, 11, 50);
        Served.begin();
        Served.note(Sources.YAHOO, HonestyClock.at(17, 11, 42), false);
        String t = Served.finish("TCS 4,120 rupees.", false);
        assertTrue(t, t.startsWith("TCS 4,120 rupees."));
        assertTrue(t, t.contains("as of 11:42 am") && t.contains("Yahoo Finance"));
    }

    @Test
    public void theOldestOfSeveralPricesIsTheOneStamped() {
        HonestyClock.set(17, 11, 50);
        Served.begin();
        Served.note(Sources.YAHOO, HonestyClock.at(17, 11, 42), false);
        Served.note(Sources.YAHOO, HonestyClock.at(17, 11, 30), false);
        assertTrue(Served.finish("x", false).contains("as of 11:30 am"));
    }

    @Test
    public void everyPriceTooOldInMarketHoursIsRefusedNotQuoted() {
        HonestyClock.set(17, 11, 50);
        Served.begin();
        Served.note(Sources.YAHOO, HonestyClock.at(17, 10, 0), false);
        String t = Served.finish("TCS 4,120 rupees.", false);
        assertEquals(Freshness.delayed(false), t);
        assertFalse(t.contains("4,120"));
        Served.begin();
        Served.note(Sources.YAHOO, HonestyClock.at(17, 10, 0), false);
        assertEquals(Freshness.delayed(true), Served.finish("TCS 4,120", true));
    }

    @Test
    public void someDelayedPricesAreLeftOutAndSaid() {
        HonestyClock.set(17, 11, 50);
        Served.begin();
        Served.note(Sources.YAHOO, HonestyClock.at(17, 11, 45), false);
        Served.note(Sources.YAHOO, HonestyClock.at(17, 9, 30), false);
        String t = Served.finish("Nifty 24,000.", false);
        assertTrue(t, t.contains("Nifty 24,000.") && t.contains("left them out") && t.contains("as of 11:45 am"));
    }

    @Test
    public void afterTheCloseTheLastClosingPriceIsNotRefused() {
        HonestyClock.set(17, 18, 0);
        Served.begin();
        Served.note(Sources.YAHOO, HonestyClock.at(17, 15, 30), false);
        String t = Served.finish("TCS 4,120.", false);
        assertTrue(t, t.contains("as of 3:30 pm") && !t.contains("delayed"));
    }

    @Test
    public void aCopyFromAFailedRefreshSaysSo() {
        HonestyClock.set(17, 18, 0);
        Served.begin();
        Served.note(Sources.YAHOO, HonestyClock.at(17, 15, 30), true);
        String t = Served.finish("TCS 4,120.", false);
        assertTrue(t, t.contains("couldn't refresh") && t.contains("last good copy"));
    }

    @Test
    public void softFinishNeverRefusesAndStampOnlyAnswersWithoutPrices() {
        HonestyClock.set(17, 11, 50);
        Served.begin();
        Served.note(Sources.YAHOO, HonestyClock.at(17, 10, 0), false);
        assertEquals("Added TCS to your watchlist.", Served.finishSoft("Added TCS to your watchlist.", false));
        Served.begin();
        assertEquals("no price noted: the text as it was", "Hello.", Served.finish("Hello.", false));
        Served.note(Sources.YAHOO, 1, false); // outside a session: nothing happens
    }

    @Test
    public void tamilStampAndNoSir() {
        HonestyClock.set(17, 11, 50);
        Served.begin();
        Served.note(Sources.YAHOO, HonestyClock.at(17, 11, 42), false);
        String t = Served.finish("டிசிஎஸ் 4,120 ரூபாய்.", true);
        assertTrue(t, t.contains("நிலவரப்படி") && t.contains("Yahoo Finance"));
        assertFalse(t.toLowerCase().contains("sir"));
        assertFalse(t.contains("சார்"));
    }

    @Test
    public void aCardRowAndPeekCarryTheSameStamp() {
        HonestyClock.set(17, 11, 50);
        String[] row = Served.cardRow(HonestyClock.at(17, 11, 42), Sources.YAHOO, false);
        assertEquals("Data", row[0]);
        assertEquals("as of 11:42 am, from Yahoo Finance", row[1]);
        Served.begin();
        assertEquals("", Served.peek(false));
        Served.note(Sources.YAHOO, HonestyClock.at(17, 11, 42), false);
        assertTrue(Served.peek(false).contains("as of 11:42 am"));
    }
}
