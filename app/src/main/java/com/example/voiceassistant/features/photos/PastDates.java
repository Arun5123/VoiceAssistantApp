package com.example.voiceassistant.features.photos;

import java.util.Calendar;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dates looking back, for photos: "yesterday", "last Sunday", "on 18 October", "last week",
 * "this month", "this day last year", "a year ago today", "3 years ago". Returns {from, to} in millis
 * (to is exclusive), or null when no date was said. Also used by the diary ("what did I write last Sunday").
 */
public final class PastDates {
    private PastDates() {}

    private static final String[] WEEKDAYS = {"sunday", "monday", "tuesday", "wednesday", "thursday", "friday", "saturday"};
    private static final String[] MONTHS = {"jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec"};
    private static final Pattern DAY_MONTH = Pattern.compile(
            "\\b(\\d{1,2})(?:st|nd|rd|th)?\\s+(?:of\\s+)?(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\\b");
    private static final Pattern MONTH_DAY = Pattern.compile(
            "\\b(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\\s+(\\d{1,2})(?:st|nd|rd|th)?\\b");
    private static final Pattern MONTH_ONLY = Pattern.compile(
            "\\b(?:in\\s+)(january|february|march|april|may|june|july|august|september|october|november|december)\\b");

    /** "this day last year", "a year ago today", "on this day 2 years ago", "five years ago". */
    private static final Pattern YEARS_AGO = Pattern.compile(
            "\\b(a|an|one|two|three|four|five|six|seven|eight|nine|ten|\\d{1,2}) years? ago\\b"
                    + "|\\b(?:this day|today|this date) last year\\b|\\blast year (?:on )?(?:this day|today|this date)\\b");
    private static final String[] NUMBERS = {"zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten"};

    /** Years back in "2 years ago" / "this day last year" (1), or 0 when not said. */
    public static int yearsAgo(String text) {
        Matcher m = YEARS_AGO.matcher(text.toLowerCase(Locale.ROOT));
        if (!m.find()) return 0;
        String n = m.group(1);
        if (n == null || n.equals("a") || n.equals("an")) return 1;
        if (Character.isDigit(n.charAt(0))) return Integer.parseInt(n);
        return index(NUMBERS, n);
    }

    public static long[] range(String text, long now) {
        String t = text.toLowerCase(Locale.ROOT);
        Calendar day = Calendar.getInstance();
        day.setTimeInMillis(now);
        day.set(Calendar.HOUR_OF_DAY, 0);
        day.set(Calendar.MINUTE, 0);
        day.set(Calendar.SECOND, 0);
        day.set(Calendar.MILLISECOND, 0);
        int years = yearsAgo(t);
        if (years > 0) {
            Calendar then = (Calendar) day.clone();
            then.add(Calendar.YEAR, -years); // 29 February falls back to the 28th
            // "this day last year" is that day; a plain "2 years ago" is the week around it.
            return t.matches(".*\\b(?:today|this day|this date|last year)\\b.*") ? days(then, 0, 1) : days(then, -3, 7);
        }
        if (t.matches(".*\\btoday\\b.*")) return days(day, 0, 1);
        if (t.matches(".*\\byesterday\\b.*")) return days(day, -1, 1);
        if (t.matches(".*\\b(last|past) week\\b.*")) return days(day, -6, 7);
        if (t.matches(".*\\bthis week\\b.*")) {
            int back = day.get(Calendar.DAY_OF_WEEK) - Calendar.MONDAY;
            return days(day, -((back + 7) % 7), ((back + 7) % 7) + 1);
        }
        if (t.matches(".*\\bthis month\\b.*")) return days(day, 1 - day.get(Calendar.DAY_OF_MONTH), day.get(Calendar.DAY_OF_MONTH));
        if (t.matches(".*\\blast month\\b.*")) {
            Calendar from = (Calendar) day.clone();
            from.set(Calendar.DAY_OF_MONTH, 1);
            from.add(Calendar.MONTH, -1);
            Calendar to = (Calendar) from.clone();
            to.add(Calendar.MONTH, 1);
            return new long[]{from.getTimeInMillis(), to.getTimeInMillis()};
        }
        Matcher m = DAY_MONTH.matcher(t);
        int d = -1, mon = -1;
        if (m.find()) {
            d = Integer.parseInt(m.group(1));
            mon = index(MONTHS, m.group(2));
        } else if ((m = MONTH_DAY.matcher(t)).find()) {
            mon = index(MONTHS, m.group(1));
            d = Integer.parseInt(m.group(2));
        }
        if (d > 0 && mon >= 0) {
            Calendar target = (Calendar) day.clone();
            target.set(Calendar.MONTH, mon);
            target.set(Calendar.DAY_OF_MONTH, Math.min(d, target.getActualMaximum(Calendar.DAY_OF_MONTH)));
            if (target.after(day)) target.add(Calendar.YEAR, -1); // a date still to come means last year's
            return days(target, 0, 1);
        }
        m = MONTH_ONLY.matcher(t);
        if (m.find()) {
            Calendar from = (Calendar) day.clone();
            from.set(Calendar.DAY_OF_MONTH, 1);
            from.set(Calendar.MONTH, index(MONTHS, m.group(1).substring(0, 3)));
            if (from.after(day)) from.add(Calendar.YEAR, -1);
            Calendar to = (Calendar) from.clone();
            to.add(Calendar.MONTH, 1);
            return new long[]{from.getTimeInMillis(), to.getTimeInMillis()};
        }
        for (int i = 0; i < 7; i++) {
            if (t.matches(".*\\b" + WEEKDAYS[i] + "\\b.*")) {
                int today = day.get(Calendar.DAY_OF_WEEK) - 1;
                int back = (today - i + 7) % 7;
                if (back == 0) back = 7; // "Sunday" said on a Sunday means last Sunday
                return days(day, -back, 1);
            }
        }
        return null;
    }

    private static long[] days(Calendar start, int offset, int count) {
        Calendar from = (Calendar) start.clone();
        from.add(Calendar.DAY_OF_MONTH, offset);
        Calendar to = (Calendar) from.clone();
        to.add(Calendar.DAY_OF_MONTH, count);
        return new long[]{from.getTimeInMillis(), to.getTimeInMillis()};
    }

    private static int index(String[] arr, String v) {
        for (int i = 0; i < arr.length; i++) if (arr[i].equals(v)) return i;
        return -1;
    }
}
