package com.example.voiceassistant.features.timetools;

import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds date mentions in an English command: "15 August 2027", "august 15", "25th of december",
 * "15/08/2027" (Indian day-first order), "today", "tomorrow", "next friday" and named occasions
 * ("christmas", "diwali 2027", "next year's pongal").
 */
public final class DateText {
    private DateText() {}

    public enum Kind { EXPLICIT, RELATIVE, OCCASION }

    public static final class Found {
        public final Kind kind;
        public final int start;
        public final int end;
        public final int month;
        public final int day;
        /** 0 when no year was said. */
        public final int year;
        /** For RELATIVE: the resolved date. */
        public final LocalDate relative;
        public final Occasions.Occasion occasion;
        /** True for "today" (the built-in date command answers "what day is today"). */
        public final boolean isToday;
        /** The words as said ("next friday"). */
        public String text = "";

        Found(Kind kind, int start, int end, int month, int day, int year, LocalDate relative,
              Occasions.Occasion occasion, boolean isToday) {
            this.kind = kind;
            this.start = start;
            this.end = end;
            this.month = month;
            this.day = day;
            this.year = year;
            this.relative = relative;
            this.occasion = occasion;
            this.isToday = isToday;
        }

        public boolean hasYear() {
            return year > 0 || kind == Kind.RELATIVE;
        }

        /** Label for speech: "25 December 2026", "Christmas", "today". */
        public String labelEn() {
            if (kind == Kind.OCCASION) return occasion.english + (year > 0 ? " " + year : "");
            if (kind == Kind.RELATIVE) return null;
            return day + " " + SpokenDates.MONTHS_EN[month - 1] + (year > 0 ? " " + year : "");
        }

        public String labelTa() {
            if (kind == Kind.OCCASION) return (year > 0 ? year + " " : "") + occasion.tamil;
            if (kind == Kind.RELATIVE) return null;
            return (year > 0 ? year + " " : "") + SpokenDates.MONTHS_TA[month - 1] + " " + day;
        }
    }

    private static final String MONTHS = "(january|february|march|april|may|june|july|august|september|october|"
            + "november|december|jan|feb|mar|apr|jun|jul|aug|sep|sept|oct|nov|dec)";
    private static final Pattern NUMERIC = Pattern.compile("\\b(\\d{1,2})[/.](\\d{1,2})[/.](\\d{4}|\\d{2})\\b");
    private static final Pattern DAY_MONTH = Pattern.compile(
            "\\b(\\d{1,2})(?:st|nd|rd|th)?(?: of)? " + MONTHS + "\\b(?:,? (?:in |of )?(\\d{4})\\b)?");
    private static final Pattern MONTH_DAY = Pattern.compile(
            "\\b" + MONTHS + " (?:the )?(\\d{1,2})(?:st|nd|rd|th)?\\b(?!:)(?:,? (?:in |of )?(\\d{4})\\b)?");
    private static final Pattern RELATIVE = Pattern.compile("\\b(day after tomorrow|day before yesterday|"
            + "today|tomorrow|yesterday|(?:next|this|coming|last) (?:monday|tuesday|wednesday|thursday|friday|"
            + "saturday|sunday))\\b");
    private static final Pattern YEAR_AFTER = Pattern.compile("^,? (?:in |of )?(\\d{4})\\b");
    private static final Pattern YEAR_BEFORE = Pattern.compile("\\b(\\d{4})(?:'s)? $");

    public static List<Found> findAll(String text, LocalDate today) {
        List<Found> out = new ArrayList<>();
        if (text == null) return out;
        String t = text.toLowerCase();

        Matcher m = NUMERIC.matcher(t);
        while (m.find()) {
            int d = Integer.parseInt(m.group(1)), mo = Integer.parseInt(m.group(2));
            int y = Integer.parseInt(m.group(3));
            if (y < 100) y += 2000;
            if (valid(y, mo, d)) addIfFree(out, new Found(Kind.EXPLICIT, m.start(), m.end(), mo, d, y, null, null, false));
        }
        m = DAY_MONTH.matcher(t);
        while (m.find()) {
            int d = Integer.parseInt(m.group(1)), mo = month(m.group(2));
            int y = m.group(3) == null ? 0 : Integer.parseInt(m.group(3));
            if (valid(y == 0 ? 2028 : y, mo, d)) {
                addIfFree(out, new Found(Kind.EXPLICIT, m.start(), m.end(), mo, d, y, null, null, false));
            }
        }
        m = MONTH_DAY.matcher(t);
        while (m.find()) {
            int mo = month(m.group(1)), d = Integer.parseInt(m.group(2));
            int y = m.group(3) == null ? 0 : Integer.parseInt(m.group(3));
            if (valid(y == 0 ? 2028 : y, mo, d)) {
                addIfFree(out, new Found(Kind.EXPLICIT, m.start(), m.end(), mo, d, y, null, null, false));
            }
        }
        m = RELATIVE.matcher(t);
        while (m.find()) {
            String w = m.group(1);
            LocalDate d = relative(w, today);
            addIfFree(out, new Found(Kind.RELATIVE, m.start(), m.end(), d.getMonthValue(), d.getDayOfMonth(),
                    d.getYear(), d, null, w.equals("today")));
        }
        // Occasions, possibly several ("between pongal and diwali").
        int from = 0;
        while (from < t.length()) {
            Occasions.Found o = Occasions.find(t.substring(from));
            if (o == null) break;
            int s = from + o.start, e = from + o.end;
            int year = 0;
            Matcher after = YEAR_AFTER.matcher(t.substring(e));
            Matcher before = YEAR_BEFORE.matcher(t.substring(0, s));
            if (after.find()) {
                year = Integer.parseInt(after.group(1));
                e += after.end();
            } else if (before.find()) {
                year = Integer.parseInt(before.group(1));
                s = before.start();
            } else if (t.substring(0, s).matches(".*\\bnext year'?s? $") || t.substring(e).startsWith(" next year")) {
                year = today.getYear() + 1;
            } else if (t.substring(0, s).matches(".*\\bthis year'?s? $") || t.substring(e).startsWith(" this year")) {
                year = today.getYear();
            } else if (t.substring(0, s).matches(".*\\blast year'?s? $") || t.substring(e).startsWith(" last year")) {
                year = today.getYear() - 1;
            }
            addIfFree(out, new Found(Kind.OCCASION, s, e, 0, 0, year, null, o.occasion, false));
            from = from + o.end;
        }
        out.sort((a, b) -> Integer.compare(a.start, b.start));
        for (Found f : out) f.text = t.substring(f.start, f.end);
        return out;
    }

    private static void addIfFree(List<Found> out, Found f) {
        for (Found o : out) if (f.start < o.end && o.start < f.end) return;
        out.add(f);
    }

    static boolean valid(int y, int m, int d) {
        if (m < 1 || m > 12 || d < 1) return false;
        try {
            LocalDate.of(y, m, d);
            return true;
        } catch (DateTimeException e) {
            return false;
        }
    }

    static int month(String name) {
        String[] keys = {"jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec"};
        String n = name.substring(0, 3);
        for (int i = 0; i < keys.length; i++) if (keys[i].equals(n)) return i + 1;
        return 0;
    }

    static LocalDate relative(String w, LocalDate today) {
        switch (w) {
            case "today": return today;
            case "tomorrow": return today.plusDays(1);
            case "yesterday": return today.minusDays(1);
            case "day after tomorrow": return today.plusDays(2);
            case "day before yesterday": return today.minusDays(2);
            default:
        }
        String[] p = w.split(" ");
        DayOfWeek dow = DayOfWeek.valueOf(p[1].toUpperCase());
        if (p[0].equals("last")) return today.with(TemporalAdjusters.previous(dow));
        // "this friday" / "coming friday" / "next friday": the next one after today.
        return today.with(TemporalAdjusters.next(dow));
    }

    /**
     * Resolves a mention to a concrete date. Without a year: {@code future} picks the next
     * occurrence on or after today, otherwise the most recent one on or before today.
     * Returns null for an occasion whose date for that year is unknown.
     */
    public static LocalDate resolve(Found f, LocalDate today, boolean future) {
        switch (f.kind) {
            case RELATIVE:
                return f.relative;
            case OCCASION:
                if (f.year > 0) return Occasions.dateIn(f.occasion, f.year);
                Occasions.When w = future ? Occasions.next(f.occasion, today) : Occasions.last(f.occasion, today);
                return w.date;
            case EXPLICIT:
            default:
                if (f.year > 0) return LocalDate.of(f.year, f.month, f.day);
                int y = today.getYear();
                LocalDate d = safe(y, f.month, f.day);
                if (future) {
                    while (d == null || d.isBefore(today)) d = safe(++y, f.month, f.day);
                } else {
                    while (d == null || d.isAfter(today)) d = safe(--y, f.month, f.day);
                }
                return d;
        }
    }

    /** The year an unresolvable occasion was looked up for (for "I don't know Diwali's date in 2032"). */
    public static int unresolvedYear(Found f, LocalDate today, boolean future) {
        if (f.year > 0) return f.year;
        if (f.kind != Kind.OCCASION) return today.getYear();
        return (future ? Occasions.next(f.occasion, today) : Occasions.last(f.occasion, today)).year;
    }

    private static LocalDate safe(int y, int m, int d) {
        return valid(y, m, d) ? LocalDate.of(y, m, d) : null;
    }
}
