package com.example.voiceassistant.assist;

import java.util.Calendar;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Interprets the short date labels mail apps show in the inbox list. */
public final class EmailDates {
    private EmailDates() {}

    private static final Pattern TIME = Pattern.compile("^\\d{1,2}[:.]\\d{2}\\s*([ap]\\.?m\\.?)?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern MONTH_DAY = Pattern.compile(
            "^(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\\.?\\s+(\\d{1,2})(?:,?\\s+(\\d{4}))?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern DAY_MONTH = Pattern.compile(
            "^(\\d{1,2})\\s+(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\\.?(?:\\s+(\\d{4}))?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern NUMERIC = Pattern.compile("^(\\d{1,2})/(\\d{1,2})/(\\d{2,4})$");
    private static final String[] MONTHS = {"jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec"};
    private static final String[] WEEKDAYS = {"sun", "mon", "tue", "wed", "thu", "fri", "sat"};

    public static boolean looksLikeDate(String s) {
        return daysAgo(s, Calendar.getInstance()) >= 0;
    }

    /** How many days ago the label refers to (0 = today), or -1 when it isn't a date. */
    public static int daysAgo(String label, Calendar today) {
        if (label == null) return -1;
        String s = label.trim().toLowerCase(Locale.ROOT);
        if (s.isEmpty()) return -1;
        if (TIME.matcher(s).matches() || s.equals("now") || s.endsWith("min") || s.endsWith("mins")) return 0;
        if (s.equals("yesterday")) return 1;
        for (int i = 0; i < 7; i++) {
            if (s.equals(WEEKDAYS[i]) || s.startsWith(WEEKDAYS[i] + "day") || s.equals(WEEKDAYS[i] + ".")
                    || (s.length() > 3 && s.startsWith(WEEKDAYS[i]) && s.matches("[a-z]+day"))) {
                int todayIdx = today.get(Calendar.DAY_OF_WEEK) - 1;
                int delta = (todayIdx - i + 7) % 7;
                return delta == 0 ? 7 : delta;
            }
        }
        int day, month, year = today.get(Calendar.YEAR);
        Matcher m;
        if ((m = MONTH_DAY.matcher(s)).matches()) {
            month = monthIndex(m.group(1));
            day = Integer.parseInt(m.group(2));
            if (m.group(3) != null) year = Integer.parseInt(m.group(3));
        } else if ((m = DAY_MONTH.matcher(s)).matches()) {
            day = Integer.parseInt(m.group(1));
            month = monthIndex(m.group(2));
            if (m.group(3) != null) year = Integer.parseInt(m.group(3));
        } else if ((m = NUMERIC.matcher(s)).matches()) {
            // Indian/UK order: day/month/year.
            day = Integer.parseInt(m.group(1));
            month = Integer.parseInt(m.group(2)) - 1;
            year = Integer.parseInt(m.group(3));
            if (year < 100) year += 2000;
        } else {
            return -1;
        }
        if (month < 0 || month > 11 || day < 1 || day > 31) return -1;
        Calendar then = (Calendar) today.clone();
        then.set(year, month, day, 0, 0, 0);
        Calendar start = (Calendar) today.clone();
        start.set(Calendar.HOUR_OF_DAY, 0);
        start.set(Calendar.MINUTE, 0);
        start.set(Calendar.SECOND, 0);
        start.set(Calendar.MILLISECOND, 0);
        then.set(Calendar.MILLISECOND, 0);
        // "Dec 30" seen in January without a year means last year.
        if (then.after(start)) then.add(Calendar.YEAR, -1);
        return (int) Math.round((start.getTimeInMillis() - then.getTimeInMillis()) / 86_400_000.0);
    }

    private static int monthIndex(String name) {
        String m = name.substring(0, 3).toLowerCase(Locale.ROOT);
        for (int i = 0; i < 12; i++) if (MONTHS[i].equals(m)) return i;
        return -1;
    }
}
