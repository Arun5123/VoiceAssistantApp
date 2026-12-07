package com.example.voiceassistant.features.missed;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.time.LocalDate;

public class DueDatesTest {
    private static final LocalDate OCT_25 = LocalDate.of(2026, 10, 25);

    @Test
    public void numericDayFirst() {
        assertEquals(LocalDate.of(2026, 11, 2), DueDates.parse("02-11-2026", OCT_25));
        assertEquals(LocalDate.of(2026, 11, 2), DueDates.parse("2/11/26", OCT_25));
        assertEquals(LocalDate.of(2026, 11, 2), DueDates.parse("02.11", OCT_25));
    }

    @Test
    public void monthNames() {
        assertEquals(LocalDate.of(2026, 11, 12), DueDates.parse("12 Nov", OCT_25));
        assertEquals(LocalDate.of(2026, 11, 12), DueDates.parse("12-Nov-2026", OCT_25));
        assertEquals(LocalDate.of(2026, 11, 12), DueDates.parse("12th November", OCT_25));
        assertEquals(LocalDate.of(2026, 11, 3), DueDates.parse("Nov 3, 2026", OCT_25));
        assertEquals(LocalDate.of(2026, 11, 3), DueDates.parse("Nov 3", OCT_25));
    }

    @Test
    public void yearRollsOverInDecember() {
        assertEquals(LocalDate.of(2027, 1, 5), DueDates.parse("05 Jan", LocalDate.of(2026, 12, 20)));
        assertEquals(LocalDate.of(2026, 10, 20), DueDates.parse("20 Oct", OCT_25)); // overdue stays this year
    }

    @Test
    public void nonsenseIsNull() {
        assertNull(DueDates.parse("31-02-2026", OCT_25));
        assertNull(DueDates.parse("soon", OCT_25));
        assertNull(DueDates.parse("12 Abc", OCT_25));
        assertNull(DueDates.parse(null, OCT_25));
    }
}
