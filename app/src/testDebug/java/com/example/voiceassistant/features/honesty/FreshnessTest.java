package com.example.voiceassistant.features.honesty;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Test;

/** Market hours on the fake clock, the stale rule, and how an age is spoken. */
public class FreshnessTest {
    @After
    public void tearDown() {
        HonestyClock.reset();
    }

    @Test
    public void marketHoursFollowTheFakeClockAndTheHolidayList() {
        assertTrue(Freshness.marketOpen(HonestyClock.at(17, 11, 50)));
        assertFalse("after the close", Freshness.marketOpen(HonestyClock.at(17, 16, 0)));
        assertFalse("before the open", Freshness.marketOpen(HonestyClock.at(17, 9, 0)));
        assertFalse("Saturday", Freshness.marketOpen(HonestyClock.at(21, 11, 0)));
        assertFalse("Guru Nanak Jayanti is an NSE holiday", Freshness.marketOpen(HonestyClock.at(24, 11, 0)));
        HonestyClock.set(17, 11, 50);
        assertTrue(Freshness.marketOpenNow());
        HonestyClock.set(17, 18, 0);
        assertFalse(Freshness.marketOpenNow());
    }

    @Test
    public void aPriceIsStaleOnlyInMarketHoursAndOnlyPastTheLimit() {
        long now = HonestyClock.at(17, 11, 50);
        assertFalse(Freshness.stale(HonestyClock.at(17, 11, 42), now));
        assertFalse("exactly 30 minutes is still fine", Freshness.stale(now - Freshness.STALE_MS, now));
        assertTrue(Freshness.stale(HonestyClock.at(17, 11, 10), now));
        assertTrue("yesterday's close is stale while the market is open", Freshness.stale(HonestyClock.at(16, 15, 30), now));
        long after = HonestyClock.at(17, 18, 0);
        assertFalse("after the close the last close is the right price", Freshness.stale(HonestyClock.at(17, 15, 30), after));
        assertFalse("an unknown trade time is not judged", Freshness.stale(0, now));
    }

    @Test
    public void ageIsSpokenWithTimeDayAndSource() {
        long now = HonestyClock.at(17, 11, 50);
        assertEquals("as of 11:42 am", Freshness.asOf(HonestyClock.at(17, 11, 42), now, false));
        assertEquals("as of yesterday 3:30 pm", Freshness.asOf(HonestyClock.at(16, 15, 30), now, false));
        assertEquals("as of Friday 3:30 pm", Freshness.asOf(HonestyClock.at(13, 15, 30), now, false));
        assertEquals("as of 1 Nov 3:30 pm", Freshness.asOf(HonestyClock.at(1, 15, 30), now, false));
        assertEquals("as of 11:42 am, from Yahoo Finance", Freshness.asOfFrom(HonestyClock.at(17, 11, 42), now, Sources.YAHOO, false));
        String ta = Freshness.asOf(HonestyClock.at(16, 15, 30), now, true);
        assertTrue(ta, ta.contains("நேற்று") && ta.contains("நிலவரப்படி"));
    }

    @Test
    public void theRefusalSendsTheUserToTheBrokerAppInBothLanguages() {
        assertTrue(Freshness.delayed(false).contains("broker app"));
        assertTrue(Freshness.delayed(true).contains("ப்ரோக்கர்"));
        assertFalse(Freshness.delayed(false).toLowerCase().contains("sir"));
    }

    @Test
    public void agesAreShort() {
        assertEquals("12 minutes", Freshness.age(12 * 60_000L, false));
        assertEquals("3 hours", Freshness.age(3 * 3_600_000L, false));
        assertEquals("2 days", Freshness.age(50 * 3_600_000L, false));
    }
}
