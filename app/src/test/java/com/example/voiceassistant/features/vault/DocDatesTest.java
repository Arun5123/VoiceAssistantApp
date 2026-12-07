package com.example.voiceassistant.features.vault;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.time.LocalDate;
import java.util.regex.Pattern;

public class DocDatesTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 10);

    @Test
    public void printedFormats() {
        assertEquals(LocalDate.of(2026, 3, 14), DocDates.first("14/03/2026"));
        assertEquals(LocalDate.of(2026, 3, 14), DocDates.first("14-03-2026"));
        assertEquals(LocalDate.of(2026, 3, 14), DocDates.first("14.03.2026"));
        assertEquals(LocalDate.of(2026, 3, 14), DocDates.first("14/03/26"));
        assertEquals(LocalDate.of(2026, 3, 14), DocDates.first("14-Mar-2026"));
        assertEquals(LocalDate.of(2026, 3, 14), DocDates.first("14 March 2026"));
        assertEquals(LocalDate.of(2026, 3, 14), DocDates.first("March 14, 2026"));
        assertEquals(LocalDate.of(2026, 3, 14), DocDates.first("2026-03-14"));
        assertEquals(LocalDate.of(2026, 3, 14), DocDates.first("03/14/2026")); // only month-first makes sense
        assertEquals(LocalDate.of(1990, 8, 15), DocDates.first("DOB 15/08/90"));
    }

    @Test
    public void ocrNoiseInDates() {
        assertEquals(LocalDate.of(2026, 3, 14), DocDates.first("I4/O3/2O26"));
        assertEquals(LocalDate.of(2031, 6, 13), DocDates.first("Valid till: l3-O6-2O31"));
        assertEquals(LocalDate.of(2025, 11, 20), DocDates.first("2O-Nov-2O25"));
        assertEquals(LocalDate.of(2026, 3, 14), DocDates.first("14 / 03 / 2026"));
    }

    @Test
    public void notDates() {
        assertNull(DocDates.first("Policy 3001/123456789/00/000"));
        assertNull(DocDates.first("32/13/2026"));
        assertNull(DocDates.first("Total 12,345.00"));
        assertNull(DocDates.first(""));
    }

    @Test
    public void afterLabel() {
        Pattern label = Pattern.compile("(?i)date of expiry");
        assertEquals(LocalDate.of(2029, 6, 4), DocDates.after("Date of Issue 05/06/2019\nDate of Expiry\n04/06/2029", label, 40));
        assertNull(DocDates.after("Date of Expiry: unknown", label, 40));
    }

    @Test
    public void latest() {
        assertEquals(LocalDate.of(2031, 6, 13), DocDates.latest("12/01/2011 13-06-2031 13-06-2026"));
    }

    @Test
    public void spokenDates() {
        assertEquals(LocalDate.of(2027, 3, 14), DocDates.spoken("on 14th of march 2027", TODAY));
        assertEquals(LocalDate.of(2027, 3, 14), DocDates.spoken("march 14th 2027", TODAY));
        assertEquals(LocalDate.of(2026, 12, 1), DocDates.spoken("december 1st", TODAY));
        assertEquals(LocalDate.of(2027, 2, 2), DocDates.spoken("2nd february", TODAY));    // next one
        assertEquals(LocalDate.of(2026, 11, 10), DocDates.spoken("10 november", TODAY));   // today counts
        assertNull(DocDates.spoken("next year sometime", TODAY));
    }
}
