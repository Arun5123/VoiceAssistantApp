package com.example.voiceassistant.features.sheets;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;

/** The period picker: this week, this month, last month, last week, all. Pure Java. */
public enum SheetPeriod {
    THIS_MONTH("This month"), LAST_MONTH("Last month"), ALL("All"), THIS_WEEK("This week"), LAST_WEEK("Last week"), LAST_7_DAYS("Past 7 days");

    public final String label;

    SheetPeriod(String label) {
        this.label = label;
    }

    /** The days covered: [from, to) as local dates. ALL runs from the year 2000 to tomorrow. */
    public LocalDate[] days(long now, ZoneId zone) {
        LocalDate today = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
        switch (this) {
            case THIS_MONTH:
                return new LocalDate[]{today.withDayOfMonth(1), today.plusDays(1)};
            case LAST_MONTH: {
                LocalDate first = today.withDayOfMonth(1).minusMonths(1);
                return new LocalDate[]{first, first.plusMonths(1)};
            }
            case THIS_WEEK: {
                LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                return new LocalDate[]{monday, today.plusDays(1)};
            }
            case LAST_WEEK: {
                LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(1);
                return new LocalDate[]{monday, monday.plusWeeks(1)};
            }
            case LAST_7_DAYS:
                return new LocalDate[]{today.minusDays(6), today.plusDays(1)};
            default:
                return new LocalDate[]{LocalDate.of(2000, 1, 1), today.plusDays(1)};
        }
    }

    /** [from, to) in epoch millis. */
    public long[] range(long now, ZoneId zone) {
        LocalDate[] d = days(now, zone);
        return new long[]{d[0].atStartOfDay(zone).toInstant().toEpochMilli(), d[1].atStartOfDay(zone).toInstant().toEpochMilli()};
    }

    /** Spoken name: "this week". */
    public String spoken() {
        return label.toLowerCase(java.util.Locale.ROOT);
    }
}
