package com.example.voiceassistant;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Debug builds only. Turns the text of "set test time" into a moment in the real future (the fake clock only
 * accepts the future, see JarvisClock). Forms: "2026-11-16T09:20", "2026-11-16 09:20", "monday 09:20", "mon 9:20",
 * "tomorrow 15:35", "today 15:35", "+90m", "+2h", "+1d". A weekday name means the next such day (today if the time
 * is still ahead). Pure Java: no Android classes, so the JVM tests can use it.
 */
public final class TestTimeParser {
    private TestTimeParser() {}

    private static final Pattern RELATIVE = Pattern.compile("^\\+(\\d{1,4})\\s*([mhd])$");
    private static final Pattern CLOCK = Pattern.compile("(\\d{1,2})[:.](\\d{2})\\s*(am|pm)?");
    private static final Pattern ISO = Pattern.compile("^(\\d{4}-\\d{2}-\\d{2})[t ](\\d{1,2}:\\d{2})$");

    /** Epoch millis, or -1 when the text is not understood or lies in the past. */
    public static long parse(String spec, long realNowMillis, ZoneId zone) {
        if (spec == null) return -1;
        String s = spec.trim().toLowerCase(Locale.ROOT);
        LocalDateTime now = LocalDateTime.ofInstant(Instant.ofEpochMilli(realNowMillis), zone);
        LocalDateTime at = null;
        Matcher r = RELATIVE.matcher(s);
        Matcher iso = ISO.matcher(s);
        try {
            if (r.matches()) {
                long n = Long.parseLong(r.group(1));
                at = now.plusMinutes("m".equals(r.group(2)) ? n : "h".equals(r.group(2)) ? n * 60 : n * 1440);
            } else if (iso.matches()) {
                at = LocalDate.parse(iso.group(1)).atTime(clock(iso.group(2)));
            } else {
                Matcher c = CLOCK.matcher(s);
                if (!c.find()) return -1;
                LocalTime time = clock(c.group(0));
                String day = s.substring(0, c.start()).trim();
                LocalDate date;
                if (day.isEmpty() || day.equals("today")) {
                    date = now.toLocalDate();
                } else if (day.equals("tomorrow")) {
                    date = now.toLocalDate().plusDays(1);
                } else {
                    DayOfWeek w = weekday(day);
                    if (w == null) return -1;
                    date = now.toLocalDate();
                    while (date.getDayOfWeek() != w || date.atTime(time).isBefore(now)) date = date.plusDays(1);
                }
                at = date.atTime(time);
            }
        } catch (RuntimeException e) {
            return -1;
        }
        long ms = at.atZone(zone).toInstant().toEpochMilli();
        return ms < realNowMillis ? -1 : ms;
    }

    private static LocalTime clock(String text) {
        Matcher m = CLOCK.matcher(text.trim());
        if (!m.find()) throw new IllegalArgumentException(text);
        int h = Integer.parseInt(m.group(1)), min = Integer.parseInt(m.group(2));
        String ap = m.group(3);
        if ("pm".equals(ap) && h < 12) h += 12;
        if ("am".equals(ap) && h == 12) h = 0;
        return LocalTime.of(h, min);
    }

    private static DayOfWeek weekday(String word) {
        if (word.length() < 3) return null;
        for (DayOfWeek d : DayOfWeek.values()) {
            String full = d.name().toLowerCase(Locale.ROOT);
            if (full.startsWith(word) || word.startsWith(full.substring(0, 3)) && full.startsWith(word.substring(0, Math.min(word.length(), full.length())))) return d;
        }
        return null;
    }
}
