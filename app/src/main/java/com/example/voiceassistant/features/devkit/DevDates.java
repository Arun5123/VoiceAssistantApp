package com.example.voiceassistant.features.devkit;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Spoken dates for tasks and events ("by Friday", "tomorrow", "next week", "on the 20th", "in 3 days"). Pure Java. */
public final class DevDates {
    private DevDates() {}

    private static final String[] DAYS = {"monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday"};
    private static final String[] DAYS_SHORT = {"mon", "tue", "wed", "thu", "fri", "sat", "sun"};
    private static final String[] MONTHS = {"january", "february", "march", "april", "may", "june", "july", "august", "september", "october", "november", "december"};

    /** A date phrase and where it sits in the text. */
    public static final class Found {
        public final LocalDate date;
        public final int start;
        public final int end;

        Found(LocalDate date, int start, int end) {
            this.date = date;
            this.start = start;
            this.end = end;
        }
    }

    private static final Pattern IN_DAYS = Pattern.compile("\\bin (\\d{1,2}|a|one|two|three|four|five|six|seven) (day|days|week|weeks)\\b");
    private static final Pattern DAY_NAME = Pattern.compile("\\b(?:(next|this|coming|on|by|before|till|until) )?(" + String.join("|", DAYS) + "|" + String.join("|", DAYS_SHORT) + ")\\b");
    private static final Pattern MONTH_DAY = Pattern.compile("\\b(?:on |by |before )?(?:the )?(\\d{1,2})(?:st|nd|rd|th)? (?:of )?(" + String.join("|", MONTHS) + ")\\b");
    private static final Pattern MONTH_DAY2 = Pattern.compile("\\b(?:on |by |before )?(" + String.join("|", MONTHS) + ") (\\d{1,2})(?:st|nd|rd|th)?\\b");
    private static final Pattern DAY_OF_MONTH = Pattern.compile("\\b(?:on|by|before) the (\\d{1,2})(?:st|nd|rd|th)\\b|\\b(?:on|by|before) (\\d{1,2})(?:st|nd|rd|th)\\b");

    private static int number(String w) {
        switch (w) {
            case "a": case "one": return 1;
            case "two": return 2;
            case "three": return 3;
            case "four": return 4;
            case "five": return 5;
            case "six": return 6;
            case "seven": return 7;
            default: return Integer.parseInt(w);
        }
    }

    private static DayOfWeek dayOf(String w) {
        for (int i = 0; i < DAYS.length; i++) if (DAYS[i].equals(w) || DAYS_SHORT[i].equals(w)) return DayOfWeek.of(i + 1);
        return null;
    }

    /** The first date phrase in the text, or null. A weekday means the next such day, today excluded (unless "this" and it is today). */
    public static Found find(String text, LocalDate today) {
        String t = text.toLowerCase(Locale.ROOT);
        Found best = null;
        Matcher m;
        if ((m = Pattern.compile("\\bday after tomorrow\\b").matcher(t)).find()) best = pick(best, new Found(today.plusDays(2), m.start(), m.end()));
        if ((m = Pattern.compile("\\b(?:by |before |on )?(?:tomorrow)\\b").matcher(t)).find() && !t.substring(m.start(), m.end()).contains("after")) {
            if (best == null || m.start() < best.start) best = new Found(today.plusDays(1), m.start(), m.end());
        }
        if ((m = Pattern.compile("\\b(?:by |before |for |on )?(?:today|tonight|end of (?:the )?day|eod)\\b").matcher(t)).find()) best = pick(best, new Found(today, m.start(), m.end()));
        if ((m = Pattern.compile("\\b(?:by |before |on |for )?(?:end of (?:the )?week|eow|this week)\\b").matcher(t)).find()) {
            DayOfWeek dow = today.getDayOfWeek();
            LocalDate friday = dow.getValue() <= 5 ? today.with(TemporalAdjusters.nextOrSame(DayOfWeek.FRIDAY)) : today.with(TemporalAdjusters.next(DayOfWeek.FRIDAY));
            best = pick(best, new Found(friday, m.start(), m.end()));
        }
        if ((m = Pattern.compile("\\b(?:by |before |on |for )?next week\\b").matcher(t)).find()) best = pick(best, new Found(today.with(TemporalAdjusters.next(DayOfWeek.MONDAY)), m.start(), m.end()));
        if ((m = Pattern.compile("\\b(?:by |before |on |for )?end of (?:the )?month\\b").matcher(t)).find()) best = pick(best, new Found(today.with(TemporalAdjusters.lastDayOfMonth()), m.start(), m.end()));
        if ((m = IN_DAYS.matcher(t)).find()) {
            int n = number(m.group(1));
            best = pick(best, new Found(today.plusDays(m.group(2).startsWith("week") ? n * 7L : n), m.start(), m.end()));
        }
        if ((m = MONTH_DAY.matcher(t)).find()) {
            LocalDate d = monthDay(today, indexOf(m.group(2)) + 1, Integer.parseInt(m.group(1)));
            if (d != null) best = pick(best, new Found(d, m.start(), m.end()));
        }
        if ((m = MONTH_DAY2.matcher(t)).find()) {
            LocalDate d = monthDay(today, indexOf(m.group(1)) + 1, Integer.parseInt(m.group(2)));
            if (d != null) best = pick(best, new Found(d, m.start(), m.end()));
        }
        if ((m = DAY_OF_MONTH.matcher(t)).find()) {
            int day = Integer.parseInt(m.group(1) != null ? m.group(1) : m.group(2));
            LocalDate d = nextDayOfMonth(today, day);
            if (d != null) best = pick(best, new Found(d, m.start(), m.end()));
        }
        m = DAY_NAME.matcher(t);
        while (m.find()) {
            DayOfWeek dow = dayOf(m.group(2));
            if (dow == null) continue;
            // "mon" / "sat" / "sun" as ordinary words are not days unless a preposition leads
            if (m.group(2).length() == 3 && m.group(1) == null) continue;
            String lead = m.group(1);
            LocalDate d;
            if ("this".equals(lead) || "coming".equals(lead)) d = today.with(TemporalAdjusters.nextOrSame(dow));
            else if ("next".equals(lead)) d = today.with(TemporalAdjusters.next(dow)).plusDays(today.getDayOfWeek().getValue() < dow.getValue() ? 7 : 0);
            else d = today.with(TemporalAdjusters.next(dow));
            best = pick(best, new Found(d, m.start(), m.end()));
            break;
        }
        return best;
    }

    private static Found pick(Found a, Found b) {
        if (a == null) return b;
        return b.start < a.start ? b : a;
    }

    private static int indexOf(String month) {
        for (int i = 0; i < MONTHS.length; i++) if (MONTHS[i].equals(month)) return i;
        return 0;
    }

    private static LocalDate monthDay(LocalDate today, int month, int day) {
        try {
            LocalDate d = LocalDate.of(today.getYear(), month, day);
            return d.isBefore(today) ? d.plusYears(1) : d;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static LocalDate nextDayOfMonth(LocalDate today, int day) {
        if (day < 1 || day > 31) return null;
        for (int i = 0; i < 3; i++) {
            LocalDate first = today.withDayOfMonth(1).plusMonths(i);
            if (day <= first.lengthOfMonth()) {
                LocalDate d = first.withDayOfMonth(day);
                if (!d.isBefore(today)) return d;
            }
        }
        return null;
    }

    public static LocalDate parse(String text, LocalDate today) {
        Found f = find(text, today);
        return f == null ? null : f.date;
    }

    /** The text with the date phrase cut out. */
    public static String strip(String text, Found f) {
        if (f == null) return text;
        return (text.substring(0, f.start) + " " + text.substring(f.end)).replaceAll("\\s+", " ").trim();
    }

    /** "today", "tomorrow", "Friday", "Friday 20 November". */
    public static Say say(LocalDate d, LocalDate today) {
        long diff = d.toEpochDay() - today.toEpochDay();
        String[] en = {"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"};
        String[] ta = {"திங்கள்", "செவ்வாய்", "புதன்", "வியாழன்", "வெள்ளி", "சனி", "ஞாயிறு"};
        String[] mEn = {"January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"};
        String[] mTa = {"ஜனவரி", "பிப்ரவரி", "மார்ச்", "ஏப்ரல்", "மே", "ஜூன்", "ஜூலை", "ஆகஸ்ட்", "செப்டம்பர்", "அக்டோபர்", "நவம்பர்", "டிசம்பர்"};
        if (diff == 0) return new Say("today", "இன்று");
        if (diff == 1) return new Say("tomorrow", "நாளை");
        if (diff == -1) return new Say("yesterday", "நேற்று");
        int i = d.getDayOfWeek().getValue() - 1;
        if (diff > 1 && diff < 7) return new Say(en[i], ta[i]);
        return new Say(en[i] + " " + d.getDayOfMonth() + " " + mEn[d.getMonthValue() - 1], ta[i] + " " + d.getDayOfMonth() + " " + mTa[d.getMonthValue() - 1]);
    }
}
