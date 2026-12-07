package com.example.voiceassistant.features.schemes;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.schemes.Schemes.Scheme;

import org.junit.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** The static rate table says its as-of date and reminds when it is older than 90 days (batch 12, decision 15). */
public class SchemesHonestyTest {
    private static final List<Scheme> TABLE = Schemes.all(null);

    @Test
    public void theTableSpeaksItsAsOfDate() {
        String s = SchemeText.best(TABLE, LocalDate.of(2026, 11, 17), false);
        assertTrue(s, s.contains("as of 1 October 2026"));
        assertTrue(SchemeText.best(TABLE, LocalDate.of(2026, 11, 17), true).contains("2026 அக்டோபர் 1 நிலவரம்"));
    }

    @Test
    public void youngTableIsQuietOldTableAsksToBeChecked() {
        LocalDate young = LocalDate.of(2026, 11, 17);
        assertFalse(SchemeText.best(TABLE, young, false).contains("reviewed every quarter"));
        LocalDate lastQuietDay = Schemes.SMALL_SAVINGS_AS_OF.plusDays(90);
        assertFalse("day 90 is still fine", SchemeText.staleNote(lastQuietDay, false).contains("more than 90 days"));
        String old = SchemeText.staleNote(Schemes.SMALL_SAVINGS_AS_OF.plusDays(91), false);
        assertTrue(old, old.contains("reviewed every quarter") && old.contains("from 1 October 2026, more than 90 days ago"));
        assertTrue(SchemeText.best(TABLE, LocalDate.of(2027, 1, 20), false).contains("more than 90 days ago"));
    }

    @Test
    public void theQuarterEndStillTriggersTheNoteAsBefore() {
        assertEquals("", SchemeText.staleNote(LocalDate.of(2026, 12, 20).minusDays(60), false));
        assertTrue(SchemeText.staleNote(Schemes.SMALL_SAVINGS_UNTIL.plusDays(1), false).contains("reviewed every quarter"));
    }

    @Test
    public void bankRatesOlderThan90DaysSaySoWithTheirMonth() {
        String fd = SchemeText.fdRates(TABLE, new ArrayList<>(), LocalDate.of(2026, 11, 17), false);
        assertTrue(fd, fd.contains("Some bank rates here are from June 2026, more than 90 days ago"));
        String ta = SchemeText.fdRates(TABLE, new ArrayList<>(), LocalDate.of(2026, 11, 17), true);
        assertTrue(ta, ta.contains("90 நாட்களுக்கு மேல் பழையவை"));
        assertFalse(ta.contains("சார்"));
        assertEquals(LocalDate.of(2026, 6, 1), Schemes.oldestBankAsOf());
    }

    @Test
    public void aFreshBankTableWouldNotNag() {
        String fd = SchemeText.fdRates(TABLE, new ArrayList<>(), LocalDate.of(2026, 8, 1), false);
        assertFalse(fd, fd.contains("more than 90 days ago"));
    }
}
