package com.example.voiceassistant.features.billdue;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.time.LocalDate;

/** The due date formats billers use, read as dates (day-month order, nearest year). */
public class DueDatesTest {
    private static final LocalDate SENT = LocalDate.of(2026, 10, 31);

    private static LocalDate d(int y, int m, int day) {
        return LocalDate.of(y, m, day);
    }

    @Test
    public void readsWrittenFormats() {
        assertEquals(d(2026, 11, 5), DueDates.parse("05-Nov-2026", SENT));
        assertEquals(d(2026, 11, 5), DueDates.parse("05/11/26", SENT));
        assertEquals(d(2026, 11, 5), DueDates.parse("05/11/2026", SENT));
        assertEquals(d(2026, 11, 5), DueDates.parse("05-11-2026", SENT));
        assertEquals(d(2026, 11, 5), DueDates.parse("05.11.2026", SENT));
        assertEquals(d(2026, 11, 5), DueDates.parse("2026-11-05", SENT));
        assertEquals(d(2026, 11, 12), DueDates.parse("12 Nov", SENT));
        assertEquals(d(2026, 11, 12), DueDates.parse("Nov 12", SENT));
        assertEquals(d(2026, 11, 12), DueDates.parse("Nov 12, 2026", SENT));
        assertEquals(d(2026, 11, 12), DueDates.parse("November 12th 2026", SENT));
        assertEquals(d(2026, 11, 5), DueDates.parse("5th November, 2026", SENT));
        assertEquals(d(2026, 11, 5), DueDates.parse("5 nov 26", SENT));
        assertEquals(d(2026, 9, 3), DueDates.parse("03-Sept-2026", SENT));
        assertEquals(d(2026, 11, 5), DueDates.parse("05/11", SENT));
        assertEquals(d(2026, 11, 1), DueDates.parse("tomorrow", SENT));
        assertEquals(SENT, DueDates.parse("today", SENT));
    }

    @Test
    public void monthDayOrderWhenTheDayIsOverTwelve() {
        assertEquals(d(2026, 11, 25), DueDates.parse("11/25/2026", SENT));
    }

    @Test
    public void missingYearIsTheNearestOne() {
        LocalDate lateDec = LocalDate.of(2026, 12, 28);
        assertEquals(d(2027, 1, 5), DueDates.parse("5 Jan", lateDec));
        LocalDate earlyJan = LocalDate.of(2027, 1, 2);
        assertEquals(d(2026, 12, 28), DueDates.parse("28 Dec", earlyJan));
    }

    @Test
    public void rejectsNonDates() {
        assertNull(DueDates.parse("", SENT));
        assertNull(DueDates.parse(null, SENT));
        assertNull(DueDates.parse("31-Nov-2026", SENT));
        assertNull(DueDates.parse("13/13/2026", SENT));
        assertNull(DueDates.parse("10 days", SENT));
        assertNull(DueDates.parse("the 12", SENT));
        assertNull(DueDates.parse("1.10", SENT)); // an amount, not 1 October
    }

    @Test
    public void findsTheDueDateInAMessage() {
        assertEquals(d(2026, 11, 5), DueDates.find(
                "Bill dated 20-Oct-2026 for Rs 1,240.00. Due date: 05/11/2026. Pay at tnebnet.org", SENT));
        assertEquals(d(2026, 11, 12), DueDates.find("Total due Rs 500 by 12/11. Ignore if paid.", SENT));
        assertEquals(d(2026, 11, 12), DueDates.find("Last date for payment is 12th Nov.", SENT));
        assertEquals(d(2026, 11, 1), DueDates.find("Your Airtel bill of Rs 499 is due tomorrow.", SENT));
        assertEquals(SENT, DueDates.find("Your gas bill is due today.", SENT));
        assertEquals(d(2026, 11, 7), DueDates.find("Amount Rs.1,240.50, pay on or before Nov 7", SENT));
        assertNull(DueDates.find("Your bill of Rs 1.10 is due. Call 1800-123-456.", SENT));
    }

    @Test
    public void ignoresTimesAndPhoneNumbers() {
        assertEquals(d(2026, 11, 12), DueDates.find("Due 12 Nov 10:30 AM", SENT));
        assertNull(DueDates.find("Call 1800-425-1912 for help", SENT));
    }
}
