package com.example.voiceassistant.features.tamil;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;

public class PanchangTest {
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private static void near(String expected, long actual) {
        LocalTime e = LocalTime.parse(expected);
        LocalTime a = Instant.ofEpochMilli(actual).atZone(IST).toLocalTime();
        double diff = Math.abs(a.toSecondOfDay() - e.toSecondOfDay()) / 60.0;
        assertEquals("expected " + expected + " got " + a, 0, diff, 2.0);
    }

    @Test
    public void weekdayTablesMatchFixedCharts() {
        // With a 6 AM - 6 PM day each part is 90 minutes; Sunday Rahu 4:30-6 PM, Monday 7:30-9 AM ...
        String[] rahu = {"07:30", "15:00", "12:00", "13:30", "10:30", "09:00", "16:30"};
        String[] yama = {"10:30", "09:00", "07:30", "06:00", "15:00", "13:30", "12:00"};
        String[] kuli = {"13:30", "12:00", "10:30", "09:00", "07:30", "06:00", "15:00"};
        LocalDate monday = LocalDate.of(2026, 11, 2);
        for (int i = 0; i < 7; i++) {
            LocalDate d = monday.plusDays(i);
            long rise = d.atTime(6, 0).atZone(IST).toInstant().toEpochMilli();
            long set = d.atTime(18, 0).atZone(IST).toInstant().toEpochMilli();
            near(rahu[i], Panchang.window(Panchang.Kind.RAHU, d.getDayOfWeek(), rise, set).start);
            near(yama[i], Panchang.window(Panchang.Kind.YAMA, d.getDayOfWeek(), rise, set).start);
            near(kuli[i], Panchang.window(Panchang.Kind.KULIGAI, d.getDayOfWeek(), rise, set).start);
        }
    }

    // Published Bengaluru timings for Friday 30 Oct 2026: Rahu 10:36-12:03, Yama 2:59-4:26, Gulika 7:40-9:08.
    @Test
    public void bengaluruFriday() {
        LocalDate d = LocalDate.of(2026, 10, 30);
        SolarCalc.SunTimes s = SolarCalc.sunTimes(d, 12.9716, 77.5946);
        Panchang.Window r = Panchang.window(Panchang.Kind.RAHU, DayOfWeek.FRIDAY, s.sunrise, s.sunset);
        Panchang.Window y = Panchang.window(Panchang.Kind.YAMA, DayOfWeek.FRIDAY, s.sunrise, s.sunset);
        Panchang.Window g = Panchang.window(Panchang.Kind.KULIGAI, DayOfWeek.FRIDAY, s.sunrise, s.sunset);
        near("10:36", r.start);
        near("12:03", r.end);
        near("14:59", y.start);
        near("16:26", y.end);
        near("07:40", g.start);
        near("09:08", g.end);
    }

    @Test
    public void abhijitAroundNoonAndNotOnWednesday() {
        LocalDate d = LocalDate.of(2026, 11, 5); // Thursday
        long rise = d.atTime(6, 0).atZone(IST).toInstant().toEpochMilli();
        long set = d.atTime(18, 0).atZone(IST).toInstant().toEpochMilli();
        Panchang.Window a = Panchang.window(Panchang.Kind.ABHIJIT, DayOfWeek.THURSDAY, rise, set);
        near("11:36", a.start);
        near("12:24", a.end);
        assertTrue(a.contains(d.atTime(12, 0).atZone(IST).toInstant().toEpochMilli()));
        assertNull(Panchang.window(Panchang.Kind.ABHIJIT, DayOfWeek.WEDNESDAY, rise, set));
    }
}
