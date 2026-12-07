package com.example.voiceassistant.features.datareview;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** "last week", "yesterday", "the last 3 days" -> [from, to) epoch millis. Pure. */
public final class TimeRange {
    public final long from, to;
    /** The words as they can be said back ("last week"). */
    public final String said;

    private TimeRange(long from, long to, String said) {
        this.from = from;
        this.to = to;
        this.said = said;
    }

    private static final Pattern LAST_N = Pattern.compile("^(?:the )?(?:last|past) (\\d{1,2}|two|three|four|five|six|seven|ten) days$");

    private static long ms(LocalDate d, ZoneId z) {
        return d.atStartOfDay(z).toInstant().toEpochMilli();
    }

    /** The range, or null when the words are not a time span. */
    public static TimeRange parse(String words, LocalDate today, ZoneId zone) {
        if (words == null) return null;
        String w = words.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+", " ").replaceAll("^(?:from|of|during|in|for) ", "");
        LocalDate monday = today.with(DayOfWeek.MONDAY);
        switch (w) {
            case "today":
                return new TimeRange(ms(today, zone), ms(today.plusDays(1), zone), "today");
            case "yesterday":
                return new TimeRange(ms(today.minusDays(1), zone), ms(today, zone), "yesterday");
            case "this week":
                return new TimeRange(ms(monday, zone), ms(today.plusDays(1), zone), "this week");
            case "last week":
            case "the last week":
            case "the past week":
            case "past week":
                return new TimeRange(ms(monday.minusWeeks(1), zone), ms(monday, zone), "last week");
            case "this month":
                return new TimeRange(ms(today.withDayOfMonth(1), zone), ms(today.plusDays(1), zone), "this month");
            case "last month":
                return new TimeRange(ms(today.withDayOfMonth(1).minusMonths(1), zone), ms(today.withDayOfMonth(1), zone), "last month");
            default:
                break;
        }
        Matcher m = LAST_N.matcher(w);
        if (m.matches()) {
            int n = number(m.group(1));
            if (n < 1 || n > 90) return null;
            return new TimeRange(ms(today.minusDays(n - 1L), zone), ms(today.plusDays(1), zone), "the last " + n + " days");
        }
        return null;
    }

    private static int number(String s) {
        switch (s) {
            case "two": return 2;
            case "three": return 3;
            case "four": return 4;
            case "five": return 5;
            case "six": return 6;
            case "seven": return 7;
            case "ten": return 10;
            default:
                try {
                    return Integer.parseInt(s);
                } catch (NumberFormatException e) {
                    return -1;
                }
        }
    }
}
