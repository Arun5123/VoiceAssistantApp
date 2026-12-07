package com.example.voiceassistant.features.friend;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The day in "tomorrow", "on Friday", "next week", "in 3 days", "on the 15th". Pure. */
final class When {
    private When() {}

    private static final Pattern DAY_AFTER = Pattern.compile("\\bday after tomorrow\\b");
    private static final Pattern TOMORROW = Pattern.compile("\\b(?:tomorrow|tmrw|tommorow|tomorow)\\b");
    private static final Pattern TODAY = Pattern.compile("\\b(?:today|tonight|this (?:morning|afternoon|evening)|right now|later today)\\b");
    private static final Pattern YESTERDAY = Pattern.compile("\\byesterday\\b|\\blast night\\b");
    private static final Pattern WEEKDAY = Pattern.compile("\\b(?:(next|this|coming|on|from|by) )?(monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\b");
    private static final Pattern WEEKEND = Pattern.compile("\\b(?:this|coming|on the|over the) weekend\\b");
    private static final Pattern NEXT_WEEK = Pattern.compile("\\bnext week\\b");
    private static final Pattern NEXT_MONTH = Pattern.compile("\\bnext month\\b");
    private static final Pattern IN_N = Pattern.compile("\\bin (\\d{1,2}|a|an|one|two|three|four|five|six|seven|ten) (day|days|week|weeks)\\b");
    private static final Pattern DAY_OF_MONTH = Pattern.compile("\\b(?:on|from|by) (?:the )?(\\d{1,2})(?:st|nd|rd|th)\\b");

    /** The date the text points at, or null when it names none. "Yesterday" gives yesterday. */
    static LocalDate parse(String text, LocalDate today) {
        if (text == null) return null;
        String t = text.toLowerCase(Locale.ROOT);
        if (DAY_AFTER.matcher(t).find()) return today.plusDays(2);
        if (TOMORROW.matcher(t).find()) return today.plusDays(1);
        if (YESTERDAY.matcher(t).find()) return today.minusDays(1);
        if (TODAY.matcher(t).find()) return today;
        Matcher m = IN_N.matcher(t);
        if (m.find()) {
            int n = number(m.group(1));
            return today.plusDays(m.group(2).startsWith("week") ? 7L * n : n);
        }
        m = WEEKDAY.matcher(t);
        if (m.find()) {
            DayOfWeek d = DayOfWeek.valueOf(m.group(2).toUpperCase(Locale.ROOT));
            int ahead = (d.getValue() - today.getDayOfWeek().getValue() + 7) % 7;
            if (ahead == 0) ahead = 7;
            return today.plusDays(ahead);
        }
        if (WEEKEND.matcher(t).find()) {
            int ahead = (DayOfWeek.SATURDAY.getValue() - today.getDayOfWeek().getValue() + 7) % 7;
            return today.plusDays(ahead);
        }
        if (NEXT_WEEK.matcher(t).find()) return today.plusDays(8 - today.getDayOfWeek().getValue());
        if (NEXT_MONTH.matcher(t).find()) return today.plusMonths(1).withDayOfMonth(1);
        m = DAY_OF_MONTH.matcher(t);
        if (m.find()) {
            int d = Integer.parseInt(m.group(1));
            if (d >= 1 && d <= 31) {
                LocalDate c = today.withDayOfMonth(Math.min(d, today.lengthOfMonth()));
                if (!c.isAfter(today)) {
                    LocalDate nm = today.plusMonths(1);
                    c = nm.withDayOfMonth(Math.min(d, nm.lengthOfMonth()));
                }
                return c;
            }
        }
        return null;
    }

    /** "tomorrow", "today", "on Friday", "on 15 Nov" relative to today, for a spoken line. */
    static String say(LocalDate date, LocalDate today, boolean tamil) {
        long d = java.time.temporal.ChronoUnit.DAYS.between(today, date);
        if (d == 0) return tamil ? "இன்று" : "today";
        if (d == 1) return tamil ? "நாளை" : "tomorrow";
        if (d == -1) return tamil ? "நேற்று" : "yesterday";
        if (d > 1 && d < 7) return tamil ? dayTa(date.getDayOfWeek()) : "on " + cap(date.getDayOfWeek().name().toLowerCase(Locale.ROOT));
        return tamil ? date.getDayOfMonth() + " " + monthTa(date.getMonthValue()) : "on " + date.getDayOfMonth() + " " + cap(date.getMonth().name().toLowerCase(Locale.ROOT));
    }

    private static String cap(String s) {
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static String dayTa(DayOfWeek d) {
        String[] n = {"திங்கள்", "செவ்வாய்", "புதன்", "வியாழன்", "வெள்ளி", "சனி", "ஞாயிறு"};
        return n[d.getValue() - 1] + " அன்று";
    }

    private static String monthTa(int m) {
        String[] n = {"ஜனவரி", "பிப்ரவரி", "மார்ச்", "ஏப்ரல்", "மே", "ஜூன்", "ஜூலை", "ஆகஸ்ட்", "செப்டம்பர்", "அக்டோபர்", "நவம்பர்", "டிசம்பர்"};
        return n[m - 1];
    }

    private static int number(String w) {
        switch (w) {
            case "a": case "an": case "one": return 1;
            case "two": return 2;
            case "three": return 3;
            case "four": return 4;
            case "five": return 5;
            case "six": return 6;
            case "seven": return 7;
            case "ten": return 10;
            default: return Integer.parseInt(w);
        }
    }
}
