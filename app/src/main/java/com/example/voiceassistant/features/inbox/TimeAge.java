package com.example.voiceassistant.features.inbox;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * How long ago a list's time label was, in minutes ("10:45 am" today, "Yesterday", "Mon",
 * "31/10/2026", "Oct 31", "2h", "today at 9:02 PM"), so chats can be sorted newest first. -1 when
 * the label can't be read. Pure: "now" is passed in.
 */
final class TimeAge {
    private TimeAge() {}

    static final long UNKNOWN = -1;
    private static final Pattern CLOCK = Pattern.compile("(?i)(\\d{1,2})[:.](\\d{2})\\s*([ap])?\\.?\\s?(m)?\\.?");
    private static final Pattern RELATIVE = Pattern.compile(
            "(?i)^(\\d+)\\s*(s|sec|secs|m|min|mins|minutes?|h|hr|hrs|hours?|d|days?|w|wk|wks|weeks?|y)(?:\\s+ago)?$");
    private static final Pattern NUMERIC_DATE = Pattern.compile("^(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{2,4})$");
    private static final Pattern MONTH_DAY = Pattern.compile("(?i)^([a-z]{3,9})\\.?\\s+(\\d{1,2})(?:,?\\s+(\\d{4}))?$");
    private static final Pattern DAY_MONTH = Pattern.compile("(?i)^(\\d{1,2})\\s+([a-z]{3,9})\\.?(?:\\s+(\\d{4}))?$");
    private static final String[] MONTHS = {"jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec"};

    static long minutesAgo(String label, LocalDateTime now) {
        String s = ScreenWords.clean(label).toLowerCase(Locale.ROOT).replaceFirst("^[·•]\\s*", "").trim();
        if (s.isEmpty()) return UNKNOWN;
        if (s.equals("now") || s.equals("just now")) return 0;
        Matcher rel = RELATIVE.matcher(s);
        if (rel.matches()) {
            long n = Long.parseLong(rel.group(1));
            char unit = rel.group(2).charAt(0);
            String u = rel.group(2);
            if (unit == 's') return 0;
            if (unit == 'm' && !u.startsWith("mo")) return n;
            if (unit == 'h') return n * 60;
            if (unit == 'd') return n * 24 * 60;
            if (unit == 'w') return n * 7 * 24 * 60;
            if (unit == 'y') return n * 365 * 24 * 60;
        }
        // "today at 9:02 pm", "yesterday at 9:02 pm", "oct 31 at 9:02 pm" (Telegram)
        String day = s;
        LocalTime time = null;
        int at = s.indexOf(" at ");
        if (at > 0) {
            day = s.substring(0, at).trim();
            time = clock(s.substring(at + 4).trim());
        }
        LocalTime onlyClock = clock(s);
        if (onlyClock != null && at < 0) {
            long m = java.time.Duration.between(now.toLocalDate().atTime(onlyClock), now).toMinutes();
            return m >= 0 ? m : m + 24 * 60; // a time later than now is from yesterday
        }
        LocalDate date = date(day, now.toLocalDate());
        if (date == null) return UNKNOWN;
        LocalDateTime when = date.atTime(time != null ? time : LocalTime.NOON);
        if (time == null && date.equals(now.toLocalDate())) when = now;
        long m = java.time.Duration.between(when, now).toMinutes();
        return Math.max(m, 0);
    }

    private static LocalTime clock(String s) {
        Matcher m = CLOCK.matcher(s);
        if (!m.matches()) return null;
        int h = Integer.parseInt(m.group(1));
        int min = Integer.parseInt(m.group(2));
        if (m.group(3) != null) {
            boolean pm = m.group(3).equalsIgnoreCase("p");
            if (h == 12) h = 0;
            if (pm) h += 12;
        }
        if (h > 23 || min > 59) return null;
        return LocalTime.of(h, min);
    }

    private static LocalDate date(String s, LocalDate today) {
        if (s.equals("today")) return today;
        if (s.equals("yesterday")) return today.minusDays(1);
        DayOfWeek dow = weekday(s);
        if (dow != null) {
            LocalDate d = today.minusDays(1);
            for (int i = 0; i < 7 && d.getDayOfWeek() != dow; i++) d = d.minusDays(1);
            return d;
        }
        Matcher n = NUMERIC_DATE.matcher(s);
        if (n.matches()) {
            int a = Integer.parseInt(n.group(1));
            int b = Integer.parseInt(n.group(2));
            int y = Integer.parseInt(n.group(3));
            if (y < 100) y += 2000;
            // India writes day first; a first number over 12 can only be a day, a second over 12 only a day too.
            int day = a;
            int month = b;
            if (b > 12 && a <= 12) {
                day = b;
                month = a;
            }
            return safe(y, month, day);
        }
        Matcher md = MONTH_DAY.matcher(s);
        if (md.matches()) return withYear(month(md.group(1)), Integer.parseInt(md.group(2)), md.group(3), today);
        Matcher dm = DAY_MONTH.matcher(s);
        if (dm.matches()) return withYear(month(dm.group(2)), Integer.parseInt(dm.group(1)), dm.group(3), today);
        return null;
    }

    private static LocalDate withYear(int month, int day, String year, LocalDate today) {
        if (month < 1) return null;
        if (year != null) return safe(Integer.parseInt(year), month, day);
        LocalDate d = safe(today.getYear(), month, day);
        return d != null && d.isAfter(today) ? d.minusYears(1) : d;
    }

    private static LocalDate safe(int y, int m, int d) {
        try {
            return LocalDate.of(y, m, d);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static int month(String s) {
        String p = s.length() >= 3 ? s.substring(0, 3) : s;
        for (int i = 0; i < MONTHS.length; i++) if (MONTHS[i].equals(p)) return i + 1;
        return -1;
    }

    private static DayOfWeek weekday(String s) {
        String p = s.length() >= 3 ? s.substring(0, 3) : "";
        switch (p) {
            case "mon": return DayOfWeek.MONDAY;
            case "tue": return DayOfWeek.TUESDAY;
            case "wed": return DayOfWeek.WEDNESDAY;
            case "thu": return DayOfWeek.THURSDAY;
            case "fri": return DayOfWeek.FRIDAY;
            case "sat": return DayOfWeek.SATURDAY;
            case "sun": return DayOfWeek.SUNDAY;
            default: return null;
        }
    }
}
