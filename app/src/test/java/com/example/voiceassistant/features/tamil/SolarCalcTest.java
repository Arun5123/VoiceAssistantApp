package com.example.voiceassistant.features.tamil;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;

public class SolarCalcTest {
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final double CHENNAI_LAT = 13.0827, CHENNAI_LON = 80.2707;

    private static void near(String expected, long actual, double toleranceMinutes) {
        LocalTime e = LocalTime.parse(expected);
        LocalTime a = Instant.ofEpochMilli(actual).atZone(IST).toLocalTime();
        double diff = Math.abs(a.toSecondOfDay() - e.toSecondOfDay()) / 60.0;
        assertEquals("expected " + expected + " got " + a, 0, diff, toleranceMinutes);
    }

    // Published Chennai times (sunrise-sunset.org, matching timeanddate's Chennai table).
    @Test
    public void chennaiNewYear() {
        SolarCalc.SunTimes s = SolarCalc.sunTimes(LocalDate.of(2026, 1, 1), CHENNAI_LAT, CHENNAI_LON);
        near("06:31:11", s.sunrise, 2);
        near("17:53:34", s.sunset, 2);
    }

    @Test
    public void chennaiSolstice() {
        SolarCalc.SunTimes s = SolarCalc.sunTimes(LocalDate.of(2026, 6, 21), CHENNAI_LAT, CHENNAI_LON);
        near("05:43:45", s.sunrise, 2);
        near("18:37:37", s.sunset, 2);
    }

    @Test
    public void chennaiTamilNewYear() {
        SolarCalc.SunTimes s = SolarCalc.sunTimes(LocalDate.of(2026, 4, 14), CHENNAI_LAT, CHENNAI_LON);
        near("05:56:51", s.sunrise, 2);
        near("18:21:38", s.sunset, 2);
    }

    // Open-Meteo daily sunrise/sunset for Chennai (whole minutes): 06:02 / 17:43.
    @Test
    public void chennaiOctober() {
        SolarCalc.SunTimes s = SolarCalc.sunTimes(LocalDate.of(2026, 10, 30), CHENNAI_LAT, CHENNAI_LON);
        near("06:02:30", s.sunrise, 2);
        near("17:43:30", s.sunset, 2);
    }

    @Test
    public void polarNightHasNoSunrise() {
        SolarCalc.SunTimes s = SolarCalc.sunTimes(LocalDate.of(2026, 12, 21), 78.2, 15.6);
        assertNull(s.sunrise);
        assertNull(s.sunset);
        assertNotNull(s.solarNoon);
    }

    @Test
    public void sunLongitudeNearEquinox() {
        // March equinox 2026: 20 March 14:46 UTC, apparent longitude 0.
        long t = Instant.parse("2026-03-20T14:46:00Z").toEpochMilli();
        double l = SolarCalc.sunLongitude(t);
        double d = Math.min(l, 360 - l);
        assertEquals(0, d, 0.02);
    }
}
