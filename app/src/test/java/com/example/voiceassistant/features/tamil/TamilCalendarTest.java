package com.example.voiceassistant.features.tamil;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.time.LocalDate;

public class TamilCalendarTest {
    private static TamilCalendar.TamilDate chennai(int y, int m, int d) {
        return TamilCalendar.of(LocalDate.of(y, m, d),
                day -> SolarCalc.sunTimes(day, 13.0827, 80.2707).sunset);
    }

    private static void check(int y, int m, int d, int month, int day) {
        TamilCalendar.TamilDate t = chennai(y, m, d);
        assertEquals(y + "-" + m + "-" + d + " month", month, t.month);
        assertEquals(y + "-" + m + "-" + d + " day", day, t.day);
    }

    // Tamil dates printed on official Tamil Nadu Government Orders and holiday lists.
    @Test
    public void karthigai7On22Nov2024() {
        check(2024, 11, 22, 7, 7);
        assertEquals("குரோதி", chennai(2024, 11, 22).yearTamil());
        assertEquals(2055, chennai(2024, 11, 22).thiruvalluvarYear);
    }

    @Test
    public void aippasi25On11Nov2025() {
        check(2025, 11, 11, 6, 25);
        assertEquals("விசுவாவசு", chennai(2025, 11, 11).yearTamil());
        assertEquals(2056, chennai(2025, 11, 11).thiruvalluvarYear);
    }

    @Test
    public void thai1IsPongal2026() {
        check(2026, 1, 15, 9, 1);
        check(2026, 1, 14, 8, 30);
    }

    @Test
    public void chithirai1IsTamilNewYear2026() {
        check(2026, 4, 14, 0, 1);
        assertEquals("பராபவ", chennai(2026, 4, 14).yearTamil());
        assertEquals("Visuvavasu", chennai(2026, 4, 13).yearEnglish());
    }

    @Test
    public void purattasi19On6Oct2026() {
        check(2026, 10, 6, 5, 19);
        assertEquals("பராபவ", chennai(2026, 10, 6).yearTamil());
        assertEquals(2057, chennai(2026, 10, 6).thiruvalluvarYear);
    }

    @Test
    public void januaryMargazhiBelongsToPreviousYears() {
        TamilCalendar.TamilDate t = chennai(2026, 1, 5);
        assertEquals(8, t.month);
        assertEquals("Visuvavasu", t.yearEnglish());
        assertEquals(2056, t.thiruvalluvarYear);
        assertEquals(2057, chennai(2026, 1, 20).thiruvalluvarYear);
    }

    // Not used for calibration: Pongal and Tamil New Year in other years' official holiday lists
    // (14 Jan 2025, 15 Jan 2027 in G.O. 613/2026; Tamil New Year 14 Apr 2025 and 14 Apr 2027).
    @Test
    public void otherOfficialMonthStarts() {
        check(2025, 1, 14, 9, 1);
        check(2027, 1, 15, 9, 1);
        check(2025, 4, 14, 0, 1);
        check(2027, 4, 14, 0, 1);
        check(2027, 4, 13, 11, 30);
    }

    @Test
    public void midMonthIsNotApproximate() {
        assertEquals(false, chennai(2026, 10, 30).approximate);
        assertEquals(6, chennai(2026, 10, 30).month); // Aippasi
        assertEquals(13, chennai(2026, 10, 30).day);
    }

    @Test
    public void ayanamsaIsAbout24Degrees() {
        long t = LocalDate.of(2026, 1, 1).toEpochDay() * 86_400_000L;
        assertEquals(24.2, TamilCalendar.lahiri(t), 0.05);
    }
}
