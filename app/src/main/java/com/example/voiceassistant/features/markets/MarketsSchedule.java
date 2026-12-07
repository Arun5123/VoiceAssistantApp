package com.example.voiceassistant.features.markets;

import com.example.voiceassistant.features.trader.NseCalendar;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * When the markets feature wakes the phone (pure Java, everything in epoch millis).
 * <ul>
 *   <li>India: one intraday scan at 12:30 and one scan after the close at 15:50, trading days only (the NSE calendar).</li>
 *   <li>US: one intraday scan at 12:30 and one after the close at 16:20, New York time, Monday to Friday.</li>
 *   <li>Rates (currencies, gold, silver): every 30 minutes from 9:00 to 23:30 India time, Monday to Friday.</li>
 * </ul>
 * A scan that was missed is still run up to {@link #GRACE_MS} late; each slot runs at most once.
 */
public final class MarketsSchedule {
    private MarketsSchedule() {}

    public static final ZoneId NEW_YORK = ZoneId.of("America/New_York");
    public static final long GRACE_MS = 3L * 3_600_000L, RATES_EVERY_MS = 30L * 60_000L;
    static final LocalTime IN_INTRADAY = LocalTime.of(12, 30), IN_CLOSE = LocalTime.of(15, 50);
    static final LocalTime US_INTRADAY = LocalTime.of(12, 30), US_CLOSE = LocalTime.of(16, 20);
    static final LocalTime RATES_FROM = LocalTime.of(9, 0), RATES_TO = LocalTime.of(23, 30);

    public enum Task { INDIA_INTRADAY, INDIA_CLOSE, US_INTRADAY, US_CLOSE, RATES }

    /** The moment of a scan slot on a given day of its market, or -1 when that day has none. */
    static long slot(Task t, LocalDate day, NseCalendar cal) {
        switch (t) {
            case INDIA_INTRADAY:
                return cal.isTradingDay(day) ? day.atTime(IN_INTRADAY).atZone(NseCalendar.IST).toInstant().toEpochMilli() : -1;
            case INDIA_CLOSE:
                return cal.isTradingDay(day) ? day.atTime(IN_CLOSE).atZone(NseCalendar.IST).toInstant().toEpochMilli() : -1;
            case US_INTRADAY:
                return weekday(day) ? day.atTime(US_INTRADAY).atZone(NEW_YORK).toInstant().toEpochMilli() : -1;
            case US_CLOSE:
                return weekday(day) ? day.atTime(US_CLOSE).atZone(NEW_YORK).toInstant().toEpochMilli() : -1;
            default:
                return -1;
        }
    }

    private static boolean weekday(LocalDate d) {
        return d.getDayOfWeek() != DayOfWeek.SATURDAY && d.getDayOfWeek() != DayOfWeek.SUNDAY;
    }

    private static ZoneId zoneOf(Task t) {
        return t == Task.US_INTRADAY || t == Task.US_CLOSE ? NEW_YORK : NseCalendar.IST;
    }

    /** True when {@code nowMs} lies in the rates window (weekday, 9:00 to 23:30 India time). */
    public static boolean ratesWindow(long nowMs) {
        LocalDateTime t = LocalDateTime.ofInstant(Instant.ofEpochMilli(nowMs), NseCalendar.IST);
        return weekday(t.toLocalDate()) && !t.toLocalTime().isBefore(RATES_FROM) && !t.toLocalTime().isAfter(RATES_TO);
    }

    /**
     * The tasks to run now. {@code lastRun}: when each task last ran (missing = never). A scan is due when a slot of its market
     * has passed in the last {@link #GRACE_MS} and the task has not run since that slot.
     */
    public static List<Task> due(long nowMs, NseCalendar cal, Map<Task, Long> lastRun) {
        List<Task> out = new ArrayList<>();
        for (Task t : new Task[]{Task.INDIA_INTRADAY, Task.INDIA_CLOSE, Task.US_INTRADAY, Task.US_CLOSE}) {
            ZonedDateTime local = Instant.ofEpochMilli(nowMs).atZone(zoneOf(t));
            for (int back = 0; back <= 1; back++) {
                long s = slot(t, local.toLocalDate().minusDays(back), cal);
                long last = lastRun.containsKey(t) ? lastRun.get(t) : 0;
                if (s > 0 && nowMs >= s && nowMs - s <= GRACE_MS && last < s) {
                    out.add(t);
                    break;
                }
            }
        }
        long lastRates = lastRun.containsKey(Task.RATES) ? lastRun.get(Task.RATES) : 0;
        if (ratesWindow(nowMs) && nowMs - lastRates >= RATES_EVERY_MS - 2 * 60_000L) out.add(Task.RATES);
        return out;
    }

    /** The next moment to wake, strictly after {@code nowMs}. Never null: there is always a next weekday. */
    public static long next(long nowMs, NseCalendar cal) {
        long best = Long.MAX_VALUE;
        for (Task t : new Task[]{Task.INDIA_INTRADAY, Task.INDIA_CLOSE, Task.US_INTRADAY, Task.US_CLOSE}) {
            LocalDate day = Instant.ofEpochMilli(nowMs).atZone(zoneOf(t)).toLocalDate().minusDays(1);
            for (int i = 0; i < 12; i++, day = day.plusDays(1)) {
                long s = slot(t, day, cal);
                if (s > nowMs) {
                    best = Math.min(best, s);
                    break;
                }
            }
        }
        best = Math.min(best, nextRates(nowMs));
        return best;
    }

    static long nextRates(long nowMs) {
        long halfHour = RATES_EVERY_MS;
        long candidate = (nowMs / halfHour + 1) * halfHour;
        for (int i = 0; i < 400; i++, candidate += halfHour) {
            if (ratesWindow(candidate)) return candidate;
        }
        return candidate;
    }

    /** Which task a market's scan is: kind "close" or "intraday". */
    public static Task scanTask(String market, String kind) {
        boolean us = "US".equals(market);
        boolean close = "close".equals(kind);
        return us ? (close ? Task.US_CLOSE : Task.US_INTRADAY) : (close ? Task.INDIA_CLOSE : Task.INDIA_INTRADAY);
    }

    /** How far through its session a market is at {@code nowMs}, 0.25 to 1 (the share of the day's volume that should have traded). */
    public static double sessionFraction(String market, long nowMs) {
        boolean us = "US".equals(market);
        ZonedDateTime t = Instant.ofEpochMilli(nowMs).atZone(us ? NEW_YORK : NseCalendar.IST);
        LocalTime open = us ? LocalTime.of(9, 30) : NseCalendar.OPEN, close = us ? LocalTime.of(16, 0) : NseCalendar.CLOSE;
        long total = java.time.Duration.between(open, close).toMinutes();
        long gone = java.time.Duration.between(open, t.toLocalTime()).toMinutes();
        if (gone >= total || gone < 0) return 1.0;
        return Math.max(0.25, (double) gone / total);
    }

    public static EnumMap<Task, Long> noRuns() {
        return new EnumMap<>(Task.class);
    }
}
