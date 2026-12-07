package com.example.voiceassistant.features.missed;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns a due date as written in a bill SMS ("15-11-2026", "15/11/26", "15 Nov", "15-Nov-2026",
 * "Nov 15, 2026") into a date. Indian order: day first. A date without a year is the one nearest
 * after the message arrived.
 */
final class DueDates {
    private DueDates() {}

    private static final Pattern NUMERIC = Pattern.compile("^(\\d{1,2})[-/. ](\\d{1,2})(?:[-/. ](\\d{2,4}))?$");
    private static final Pattern DAY_MONTH = Pattern.compile("^(\\d{1,2})(?:st|nd|rd|th)?[-/. ]+([a-z]{3,9})\\.?(?:[-/., ]+(\\d{2,4}))?$");
    private static final Pattern MONTH_DAY = Pattern.compile("^([a-z]{3,9})\\.?[ -]+(\\d{1,2})(?:st|nd|rd|th)?(?:,?\\s+(\\d{4}))?$");
    private static final String[] MONTHS = {"jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec"};

    /** The date, or null when it can't be read. {@code received} is the day the SMS arrived. */
    static LocalDate parse(String written, LocalDate received) {
        if (written == null || received == null) return null;
        String s = written.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        try {
            Matcher m = NUMERIC.matcher(s);
            if (m.matches()) return date(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), m.group(3), received);
            m = DAY_MONTH.matcher(s);
            if (m.matches()) {
                int month = month(m.group(2));
                return month == 0 ? null : date(Integer.parseInt(m.group(1)), month, m.group(3), received);
            }
            m = MONTH_DAY.matcher(s);
            if (m.matches()) {
                int month = month(m.group(1));
                return month == 0 ? null : date(Integer.parseInt(m.group(2)), month, m.group(3), received);
            }
        } catch (DateTimeException | NumberFormatException e) {
            return null; // "31-02" and the like
        }
        return null;
    }

    private static LocalDate date(int day, int month, String year, LocalDate received) {
        if (year != null) {
            int y = Integer.parseInt(year);
            if (year.length() == 2) y += 2000;
            else if (year.length() != 4) return null;
            return LocalDate.of(y, month, day);
        }
        LocalDate d = LocalDate.of(received.getYear(), month, day);
        // "due 05 Jan" sent on 20 Dec is next January; a date a little in the past stays (an overdue bill).
        if (d.isBefore(received.minusDays(60))) d = d.plusYears(1);
        return d;
    }

    private static int month(String word) {
        if (word.length() < 3) return 0;
        String w = word.substring(0, 3);
        for (int i = 0; i < MONTHS.length; i++) if (MONTHS[i].equals(w)) return i + 1;
        return 0;
    }
}
