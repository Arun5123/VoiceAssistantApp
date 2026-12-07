package com.example.voiceassistant.features.billdue;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns the due dates billers write into a {@link LocalDate}: "05-Nov-2026", "05/11/26", "12 Nov",
 * "Nov 12", "5th November, 2026", "2026-11-05", "05.11.2026", and "due today / tomorrow". Numeric dates
 * are Indian day-month order. A missing year is the one closest to the day the SMS arrived. Pure Java.
 */
public final class DueDates {
    private DueDates() {}

    private static final String MONTH = "(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?"
            + "|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\\b";

    /** Every date shape we read; group numbers are used in {@link #toDate}. */
    private static final Pattern DATE = Pattern.compile("(?<![\\d,.])(?:"
            // 1-3: 2026-11-05
            + "(20\\d{2})[-/.](\\d{1,2})[-/.](\\d{1,2})(?!\\d)"
            // 4-7: 05/11/26, 05-11-2026, 05/11 (the same separator both times)
            + "|(\\d{1,2})([-/])(\\d{1,2})(?:\\5(20\\d{2}|\\d{2}))?(?![\\d:/-])"
            // 8-10: 05.11.2026 (dots only with a year: "1.10" is more likely an amount)
            + "|(\\d{1,2})\\.(\\d{1,2})\\.(20\\d{2}|\\d{2})(?!\\d)"
            // 11-13: 05-Nov-2026, 5th November, 12 Nov
            + "|(\\d{1,2})(?:st|nd|rd|th)?\\s*[-/. ]?\\s*(?:of\\s+)?" + MONTH + "\\.?(?:[-/., ]+(20\\d{2}|\\d{2})(?![\\d:]))?"
            // 14-16: Nov 12, November 12th 2026
            + "|\\b" + MONTH + "\\.?[-/. ]*(\\d{1,2})(?:st|nd|rd|th)?(?![\\d:])(?:,?\\s*(20\\d{2})(?!\\d))?"
            + ")", Pattern.CASE_INSENSITIVE);

    /** Where the due date usually follows. */
    private static final Pattern DUE_WORD = Pattern.compile(
            "(?i)\\b(due(?: date)?(?: is)?(?: on| by)?|pay(?:able)? (?:by|before|on or before)"
                    + "|last date(?: (?:for|of) payment)?(?: is)?|on or before|before|by)\\b");
    private static final Pattern DUE_TODAY = Pattern.compile("(?i)\\bdue (?:date (?:is )?)?today\\b");
    private static final Pattern DUE_TOMORROW = Pattern.compile("(?i)\\bdue (?:date (?:is )?)?tomorrow\\b");
    /** "Rs 25 may apply": an amount, not 25 May. */
    private static final Pattern MONEY_BEFORE = Pattern.compile("(?i)(?:\\brs|\\binr|₹)\\.?\\s*$");
    /** A written year further than this from the SMS is a misread ("5 Nov 10 AM" is not 2010). */
    private static final int MAX_YEAR_GAP_DAYS = 400;

    /**
     * The date in {@code text} (as SmsParser.Bill.dueDate gives it), or null. {@code sent} is the
     * day the message arrived, used to choose the year when it isn't written.
     */
    public static LocalDate parse(String text, LocalDate sent) {
        if (text == null || text.trim().isEmpty()) return null;
        String t = text.trim();
        if (t.equalsIgnoreCase("today")) return sent;
        if (t.equalsIgnoreCase("tomorrow")) return sent.plusDays(1);
        Matcher m = DATE.matcher(t);
        while (m.find()) {
            LocalDate d = afterMoney(t, m.start()) ? null : toDate(m, sent);
            if (d != null) return d;
        }
        return null;
    }

    /**
     * The due date anywhere in an SMS body: the first date after "due", "pay by", "last date"...,
     * else "due today/tomorrow", else the first date in the message. Null when there's none.
     */
    public static LocalDate find(String body, LocalDate sent) {
        if (body == null) return null;
        Matcher due = DUE_WORD.matcher(body);
        while (due.find()) {
            Matcher m = DATE.matcher(body);
            m.region(due.end(), body.length());
            // Only a date close to the keyword: "due Rs 500 by 12/11" still finds 12/11 through "by".
            if (m.find() && m.start() - due.end() <= 4 && !afterMoney(body, m.start())) {
                LocalDate d = toDate(m, sent);
                if (d != null) return d;
            }
        }
        if (DUE_TODAY.matcher(body).find()) return sent;
        if (DUE_TOMORROW.matcher(body).find()) return sent.plusDays(1);
        Matcher m = DATE.matcher(body);
        while (m.find()) {
            LocalDate d = afterMoney(body, m.start()) ? null : toDate(m, sent);
            if (d != null) return d;
        }
        return null;
    }

    /** The match at {@code start} follows "Rs" / "INR" / "₹", so its number is an amount. */
    private static boolean afterMoney(String text, int start) {
        return MONEY_BEFORE.matcher(text.substring(Math.max(0, start - 6), start)).find();
    }

    private static LocalDate toDate(Matcher m, LocalDate sent) {
        try {
            if (m.group(1) != null) {
                return LocalDate.of(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
            }
            if (m.group(4) != null) {
                int a = Integer.parseInt(m.group(4));
                int b = Integer.parseInt(m.group(6));
                // Day first in India; "11/25" can only be month/day.
                int day = a, month = b;
                if (b > 12 && a <= 12) {
                    day = b;
                    month = a;
                }
                return withYear(day, month, m.group(7), sent);
            }
            if (m.group(8) != null) {
                return withYear(Integer.parseInt(m.group(8)), Integer.parseInt(m.group(9)), m.group(10), sent);
            }
            if (m.group(11) != null) {
                return withYear(Integer.parseInt(m.group(11)), month(m.group(12)), m.group(13), sent);
            }
            if (m.group(14) != null) {
                return withYear(Integer.parseInt(m.group(15)), month(m.group(14)), m.group(16), sent);
            }
        } catch (DateTimeException | NumberFormatException e) {
            return null; // 31 Nov, 13/13...
        }
        return null;
    }

    private static LocalDate withYear(int day, int month, String year, LocalDate sent) {
        if (month < 1 || month > 12 || day < 1 || day > 31) return null;
        if (year != null) {
            int y = Integer.parseInt(year);
            try {
                LocalDate d = LocalDate.of(y < 100 ? 2000 + y : y, month, day);
                // "Pay by 5 Nov 10 AM": the 10 was an hour, so fall back to the nearest year.
                if (Math.abs(ChronoUnit.DAYS.between(sent, d)) <= MAX_YEAR_GAP_DAYS) return d;
            } catch (DateTimeException e) {
                return null; // 31 Nov 2026
            }
        }
        // The candidate nearest the day the message came: "5 Jan" sent on 28 Dec is next year.
        LocalDate best = null;
        long bestGap = Long.MAX_VALUE;
        for (int y = sent.getYear() - 1; y <= sent.getYear() + 1; y++) {
            LocalDate d;
            try {
                d = LocalDate.of(y, month, day);
            } catch (DateTimeException e) {
                continue; // 29 Feb in a non-leap year
            }
            long gap = Math.abs(ChronoUnit.DAYS.between(sent, d));
            if (gap < bestGap) {
                best = d;
                bestGap = gap;
            }
        }
        return best;
    }

    private static int month(String name) {
        switch (name.toLowerCase(Locale.ROOT).substring(0, 3)) {
            case "jan": return 1;
            case "feb": return 2;
            case "mar": return 3;
            case "apr": return 4;
            case "may": return 5;
            case "jun": return 6;
            case "jul": return 7;
            case "aug": return 8;
            case "sep": return 9;
            case "oct": return 10;
            case "nov": return 11;
            case "dec": return 12;
            default: return -1;
        }
    }
}
