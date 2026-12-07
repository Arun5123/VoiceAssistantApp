package com.example.voiceassistant.features.tamil;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;

public class TamilHolidaysTest {
    @Test
    public void countsMatchGovernmentOrders() {
        // Both orders list 24 entries, one of them the bank-only annual closing. In 2027 Independence
        // Day and Milad-un-Nabi share 15 August, so that order has 22 distinct holiday dates.
        assertEquals(23, TamilHolidays.countInYear(2026));
        assertEquals(22, TamilHolidays.countInYear(2027));
    }

    @Test
    public void weekdaysInTheOrdersMatch() {
        // The orders print the weekday next to each date; spot-check our transcription.
        assertEquals(java.time.DayOfWeek.SUNDAY, LocalDate.of(2026, 11, 8).getDayOfWeek());
        for (TamilHolidays.Holiday h : TamilHolidays.ALL) {
            assertTrue(h.english, TamilHolidays.covers(h.date.getYear()));
        }
        assertEquals("Deepavali", TamilHolidays.on(LocalDate.of(2026, 11, 8)).get(0).english);
        assertEquals("Thai Poosam", TamilHolidays.on(LocalDate.of(2027, 1, 22)).get(0).english);
    }

    @Test
    public void nextHoliday() {
        assertEquals("Deepavali", TamilHolidays.next(LocalDate.of(2026, 10, 30)).english);
        assertEquals("Christmas", TamilHolidays.next(LocalDate.of(2026, 11, 8)).english);
        assertEquals("New Year's Day", TamilHolidays.next(LocalDate.of(2026, 12, 25)).english);
        // The bank-only closing on 1 April is skipped.
        assertEquals("Good Friday", TamilHolidays.next(LocalDate.of(2026, 3, 31)).english);
        assertNull(TamilHolidays.next(LocalDate.of(2027, 12, 25)));
    }

    @Test
    public void namedHolidays() {
        LocalDate oct = LocalDate.of(2026, 10, 30);
        assertEquals(LocalDate.of(2027, 1, 15), TamilHolidays.named("when is pongal holiday", oct).date);
        assertEquals(LocalDate.of(2026, 11, 8), TamilHolidays.named("is diwali a holiday", oct).date);
        assertEquals(LocalDate.of(2027, 4, 14), TamilHolidays.named("tamil new year holiday", oct).date);
        assertEquals(LocalDate.of(2027, 1, 1), TamilHolidays.named("new year holiday", oct).date);
        assertEquals(LocalDate.of(2027, 5, 17), TamilHolidays.named("bakrid holiday", oct).date);
        assertEquals(LocalDate.of(2027, 8, 15), TamilHolidays.named("milad un nabi holiday", oct).date);
        assertEquals(LocalDate.of(2027, 12, 25), TamilHolidays.named("christmas holiday", LocalDate.of(2027, 12, 26)).date);
        assertNull(TamilHolidays.named("holiday", oct));
    }

    @Test
    public void monthLists() {
        assertEquals(5, TamilHolidays.inMonth(2026, 1).size());
        assertEquals(4, TamilHolidays.inMonth(2027, 10).size());
        assertEquals(0, TamilHolidays.inMonth(2026, 7).size());
    }
}
