package com.example.voiceassistant.features.markets;

import com.example.voiceassistant.features.trader.NseCalendar;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDateTime;

/** When a stored number is too old to be called current. Pure Java; weekends and Monday mornings get a longer allowance. */
public final class Staleness {
    private Staleness() {}

    static final long HOUR = 3_600_000L;
    /** Prices and rates: 6 hours on a working week, 72 hours over the weekend. */
    static final long RATES_WEEKDAY_MS = 6 * HOUR, RATES_WEEKEND_MS = 72 * HOUR;
    /** Breakout lists come once a day: 30 hours on a working week, 96 hours over a weekend or holiday. */
    static final long BREAKOUTS_WEEKDAY_MS = 30 * HOUR, BREAKOUTS_WEEKEND_MS = 96 * HOUR;

    public static boolean rates(long asOf, long nowMs) {
        return asOf <= 0 || nowMs - asOf > (weekendWindow(nowMs) ? RATES_WEEKEND_MS : RATES_WEEKDAY_MS);
    }

    public static boolean breakouts(long asOf, long nowMs) {
        return asOf <= 0 || nowMs - asOf > (weekendWindow(nowMs) ? BREAKOUTS_WEEKEND_MS : BREAKOUTS_WEEKDAY_MS);
    }

    /** Saturday, Sunday, or Monday before 9 am India time. */
    static boolean weekendWindow(long nowMs) {
        LocalDateTime t = LocalDateTime.ofInstant(Instant.ofEpochMilli(nowMs), NseCalendar.IST);
        DayOfWeek d = t.getDayOfWeek();
        return d == DayOfWeek.SATURDAY || d == DayOfWeek.SUNDAY || (d == DayOfWeek.MONDAY && t.getHour() < 9);
    }
}
