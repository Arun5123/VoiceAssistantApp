package com.example.voiceassistant.features.money;

import java.util.Calendar;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A time window named in a money query ("today", "this week", "last month", "in October"). Pure Java. */
public final class Period {
    public enum Kind { TODAY, YESTERDAY, THIS_WEEK, LAST_WEEK, LAST_DAYS, THIS_MONTH, LAST_MONTH, MONTH, THIS_YEAR, LAST_YEAR, ALL }

    public final Kind kind;
    /** Days for LAST_DAYS, month 0-11 for MONTH. */
    public final int n;

    public Period(Kind kind, int n) {
        this.kind = kind;
        this.n = n;
    }

    public static Period of(Kind kind) {
        return new Period(kind, 0);
    }

    private static final String[] MONTHS = {"january", "february", "march", "april", "may", "june", "july",
            "august", "september", "october", "november", "december"};
    private static final String[] MONTHS_TA = {"ஜனவரி", "பிப்ரவரி", "மார்ச்", "ஏப்ரல்", "மே", "ஜூன்", "ஜூலை",
            "ஆகஸ்ட்", "செப்டம்பர்", "அக்டோபர்", "நவம்பர்", "டிசம்பர்"};

    private static final Pattern LAST_N_DAYS = Pattern.compile("\\b(?:last|past|previous) (\\d+|two|three|four|five|six|seven|ten|fifteen|thirty) days\\b");
    private static final Pattern MONTH_NAME = Pattern.compile(
            "\\b(?:in|for|during|of|month of)? ?(january|february|march|april|june|july|august|september|october|november|december|may)\\b");

    /** The period named in the text, or null when none is. */
    public static Period find(String text) {
        if (text == null) return null;
        String t = text.toLowerCase(java.util.Locale.ROOT);
        if (t.contains("day before yesterday")) return new Period(Kind.LAST_DAYS, -2);
        if (t.matches(".*\\b(today|today's|todays|so far today)\\b.*") || t.contains("இன்று") || t.contains("இன்னைக்கு")) return of(Kind.TODAY);
        if (t.matches(".*\\byesterday('s)?\\b.*") || t.contains("நேற்று")) return of(Kind.YESTERDAY);
        Matcher d = LAST_N_DAYS.matcher(t);
        if (d.find()) {
            double days = MoneyParser.parseNumber(d.group(1));
            if (!Double.isNaN(days) && days >= 1) return new Period(Kind.LAST_DAYS, (int) days);
        }
        if (t.matches(".*\\b(this week|this week's|current week|so far this week)\\b.*") || t.contains("இந்த வாரம்")) return of(Kind.THIS_WEEK);
        if (t.matches(".*\\b(past week|past seven days)\\b.*")) return new Period(Kind.LAST_DAYS, 7);
        if (t.matches(".*\\b(last week|previous week|last week's)\\b.*") || t.contains("கடந்த வாரம்") || t.contains("போன வாரம்")) return of(Kind.LAST_WEEK);
        if (t.matches(".*\\b(last month|previous month|last month's)\\b.*") || t.contains("கடந்த மாதம்") || t.contains("போன மாதம்")) return of(Kind.LAST_MONTH);
        if (t.matches(".*\\b(this month|this month's|current month|so far this month|monthly)\\b.*") || t.contains("இந்த மாதம்")) return of(Kind.THIS_MONTH);
        if (t.matches(".*\\b(last year|previous year)\\b.*")) return of(Kind.LAST_YEAR);
        if (t.matches(".*\\b(this year|current year|so far this year)\\b.*")) return of(Kind.THIS_YEAR);
        Matcher m = MONTH_NAME.matcher(t);
        while (m.find()) {
            // "may" is only a month after a preposition ("in may"), not "may I".
            if (m.group(1).equals("may") && !m.group().startsWith("in") && !m.group().startsWith("for")
                    && !m.group().startsWith("during") && !m.group().startsWith("of")) continue;
            for (int i = 0; i < MONTHS.length; i++) {
                if (MONTHS[i].equals(m.group(1))) return new Period(Kind.MONTH, i);
            }
        }
        if (t.matches(".*\\b(so far|till now|until now|till date|all time|ever|overall|in total|altogether)\\b.*")) return of(Kind.ALL);
        return null;
    }

    /** Removes the period words so the rest of the query can be read ("on food this month" -> "on food"). */
    public static String strip(String text) {
        return text.replaceAll("\\b(so far |till now|until now|till date|all time|ever|overall|in total|altogether)\\b", " ")
                .replaceAll("\\b(day before yesterday|today's|todays|today|yesterday's|yesterday)\\b", " ")
                .replaceAll("\\b(?:in |during |for )?(?:the )?(?:last|past|previous) \\S+ days\\b", " ")
                .replaceAll("\\b(?:in |during |for )?(?:this|last|previous|past|current) (?:week|month|year)(?:'s)?\\b", " ")
                .replaceAll("\\b(?:in |during |for |of |month of )(january|february|march|april|may|june|july|august|september|october|november|december)\\b", " ")
                .replaceAll("\\b(january|february|march|april|june|july|august|september|october|november|december)\\b", " ")
                .replaceAll("\\bmonthly\\b", " ")
                .replaceAll("\\s+", " ").trim();
    }

    /** [from, to) in epoch millis. */
    public long[] range(long now, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(now);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        long startOfToday = c.getTimeInMillis();
        switch (kind) {
            case TODAY:
                return new long[]{startOfToday, Long.MAX_VALUE};
            case YESTERDAY:
                c.add(Calendar.DAY_OF_MONTH, -1);
                return new long[]{c.getTimeInMillis(), startOfToday};
            case LAST_DAYS:
                if (n < 0) { // the single day n days ago
                    c.add(Calendar.DAY_OF_MONTH, n);
                    long from = c.getTimeInMillis();
                    c.add(Calendar.DAY_OF_MONTH, 1);
                    return new long[]{from, c.getTimeInMillis()};
                }
                c.add(Calendar.DAY_OF_MONTH, -(n - 1));
                return new long[]{c.getTimeInMillis(), Long.MAX_VALUE};
            case THIS_WEEK:
            case LAST_WEEK: {
                // Weeks start on Monday.
                int back = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7;
                c.add(Calendar.DAY_OF_MONTH, -back);
                long monday = c.getTimeInMillis();
                if (kind == Kind.THIS_WEEK) return new long[]{monday, Long.MAX_VALUE};
                c.add(Calendar.DAY_OF_MONTH, -7);
                return new long[]{c.getTimeInMillis(), monday};
            }
            case THIS_MONTH:
                c.set(Calendar.DAY_OF_MONTH, 1);
                return new long[]{c.getTimeInMillis(), Long.MAX_VALUE};
            case LAST_MONTH: {
                c.set(Calendar.DAY_OF_MONTH, 1);
                long first = c.getTimeInMillis();
                c.add(Calendar.MONTH, -1);
                return new long[]{c.getTimeInMillis(), first};
            }
            case MONTH: {
                int current = c.get(Calendar.MONTH);
                c.set(Calendar.DAY_OF_MONTH, 1);
                c.set(Calendar.MONTH, n);
                // A month later than now means last year's ("in December" asked in March).
                if (n > current) c.add(Calendar.YEAR, -1);
                long from = c.getTimeInMillis();
                c.add(Calendar.MONTH, 1);
                return new long[]{from, c.getTimeInMillis()};
            }
            case THIS_YEAR:
                c.set(Calendar.DAY_OF_YEAR, 1);
                return new long[]{c.getTimeInMillis(), Long.MAX_VALUE};
            case LAST_YEAR: {
                c.set(Calendar.DAY_OF_YEAR, 1);
                long first = c.getTimeInMillis();
                c.add(Calendar.YEAR, -1);
                return new long[]{c.getTimeInMillis(), first};
            }
            default:
                return new long[]{0, Long.MAX_VALUE};
        }
    }

    /** Spoken name: "today", "this month", "in October". */
    public String label(boolean tamil) {
        switch (kind) {
            case TODAY: return tamil ? "இன்று" : "today";
            case YESTERDAY: return tamil ? "நேற்று" : "yesterday";
            case LAST_DAYS:
                if (n < 0) return tamil ? "நேற்று முன்தினம்" : "the day before yesterday";
                return tamil ? "கடந்த " + n + " நாட்களில்" : "in the last " + n + " days";
            case THIS_WEEK: return tamil ? "இந்த வாரம்" : "this week";
            case LAST_WEEK: return tamil ? "கடந்த வாரம்" : "last week";
            case THIS_MONTH: return tamil ? "இந்த மாதம்" : "this month";
            case LAST_MONTH: return tamil ? "கடந்த மாதம்" : "last month";
            case MONTH: return tamil ? MONTHS_TA[n] + " மாதத்தில்" : "in " + Character.toUpperCase(MONTHS[n].charAt(0)) + MONTHS[n].substring(1);
            case THIS_YEAR: return tamil ? "இந்த ஆண்டு" : "this year";
            case LAST_YEAR: return tamil ? "கடந்த ஆண்டு" : "last year";
            default: return tamil ? "இதுவரை" : "so far";
        }
    }

    /** When an entry happened, spoken: "today", "yesterday", "on 28 October". */
    public static String dayLabel(long at, long now, TimeZone tz, boolean tamil) {
        long[] today = of(Kind.TODAY).range(now, tz);
        long[] yesterday = of(Kind.YESTERDAY).range(now, tz);
        if (at >= today[0]) return tamil ? "இன்று" : "today";
        if (at >= yesterday[0]) return tamil ? "நேற்று" : "yesterday";
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(at);
        int m = c.get(Calendar.MONTH);
        int d = c.get(Calendar.DAY_OF_MONTH);
        return tamil ? MONTHS_TA[m] + " " + d : "on " + d + " " + Character.toUpperCase(MONTHS[m].charAt(0)) + MONTHS[m].substring(1);
    }

    /** "2026-10": the key for once-a-month budget warnings. */
    public static String monthKey(long now, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(now);
        return c.get(Calendar.YEAR) + "-" + (c.get(Calendar.MONTH) + 1);
    }
}
