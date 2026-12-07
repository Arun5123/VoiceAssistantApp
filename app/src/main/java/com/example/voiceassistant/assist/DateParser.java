package com.example.voiceassistant.assist;

import com.example.voiceassistant.utils.TimeParser;

import java.util.Calendar;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Spoken dates for calendar events: "today", "tomorrow", "day after tomorrow", "on Friday",
 * "on 5 November", "18th of December 2027", "December 18", "நாளை", "வெள்ளிக்கிழமை",
 * "டிசம்பர் 18", combined with a time ("at 3 pm").
 *
 * A date already past this year means next year ("5 January" said in November). A bare hour on a
 * named day is a daytime hour ("tomorrow at 3" is 3 PM), like reminders ({@link TimeParser#resolveOnDay}).
 */
public final class DateParser {
    private DateParser() {}

    private static final String[] WEEKDAYS_EN = {"sunday", "monday", "tuesday", "wednesday", "thursday", "friday", "saturday"};
    private static final String[] WEEKDAYS_TA = {"ஞாயிறு", "திங்கள்", "செவ்வாய்", "புதன்", "வியாழன்", "வெள்ளி", "சனி"};
    private static final String[] MONTHS = {"jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec"};
    private static final String[] MONTHS_TA = {"ஜனவரி", "பிப்ரவரி", "மார்ச்", "ஏப்ரல்", "மே", "ஜூன்", "ஜூலை", "ஆகஸ்ட்",
            "செப்டம்பர்", "அக்டோபர்", "நவம்பர்", "டிசம்பர்"};
    /** Whole month names only: "18 marriage" is not 18 March. Group 1's first three letters name the month. */
    private static final String MONTH_EN = "(january|february|march|april|may|june|july|august|september|sept|october"
            + "|november|december|jan|feb|mar|apr|jun|jul|aug|sep|oct|nov|dec)";
    private static final String MONTH_TA = "(" + String.join("|", MONTHS_TA) + ")";
    private static final String YEAR = "(?:,?\\s+(20\\d{2}))?";
    private static final Pattern DAY_MONTH = Pattern.compile(
            "\\b(\\d{1,2})(?:st|nd|rd|th)?\\s+(?:of\\s+)?" + MONTH_EN + "\\b" + YEAR, Pattern.CASE_INSENSITIVE);
    private static final Pattern MONTH_DAY = Pattern.compile(
            "\\b" + MONTH_EN + "\\s+(\\d{1,2})(?:st|nd|rd|th)?\\b" + YEAR, Pattern.CASE_INSENSITIVE);
    /** "டிசம்பர் 18", "18 டிசம்பர்" (the suffix glued on: "டிசம்பர் 18ஆம் தேதி"). */
    private static final Pattern MONTH_DAY_TA = Pattern.compile(MONTH_TA + "\\s*(\\d{1,2})(?!\\d)" + YEAR);
    private static final Pattern DAY_MONTH_TA = Pattern.compile("(?<!\\d)(\\d{1,2})\\s*(?:ஆம்\\s*(?:தேதி)?\\s*)?" + MONTH_TA + YEAR);
    private static final Pattern WEEKDAY = Pattern.compile(
            "(?i)\\b(?:sunday|monday|tuesday|wednesday|thursday|friday|saturday)\\b|ஞாயிறு|திங்கள்|செவ்வாய்|புதன்|வியாழன்|வெள்ளி|சனி");

    /** Midnight of the spoken day, or -1 when no day is mentioned. */
    public static long parseDay(String text, long nowMillis) {
        String t = text.toLowerCase(Locale.ROOT);
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(nowMillis);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);

        if (t.contains("day after tomorrow") || t.contains("நாளை மறுநாள்")) {
            c.add(Calendar.DAY_OF_MONTH, 2);
            return c.getTimeInMillis();
        }
        if (t.matches("(?s).*\\btomorrow\\b.*") || t.contains("நாளை")) {
            c.add(Calendar.DAY_OF_MONTH, 1);
            return c.getTimeInMillis();
        }
        if (t.matches("(?s).*\\b(today|tonight)\\b.*") || t.contains("இன்று") || t.contains("இன்னைக்கு")) {
            return c.getTimeInMillis();
        }
        long date = calendarDate(t, c);
        if (date != Long.MIN_VALUE) return date;
        for (int i = 0; i < 7; i++) {
            if (t.matches("(?s).*\\b" + WEEKDAYS_EN[i] + "\\b.*") || t.contains(WEEKDAYS_TA[i])) {
                int today = c.get(Calendar.DAY_OF_WEEK) - 1;
                int delta = (i - today + 7) % 7;
                if (delta == 0 && t.matches("(?s).*\\bnext\\b.*")) delta = 7;
                c.add(Calendar.DAY_OF_MONTH, delta);
                return c.getTimeInMillis();
            }
        }
        return -1;
    }

    /**
     * "18 December", "December 18th", "18 December 2027", "டிசம்பர் 18": its midnight, the next one
     * coming when no year is said. -1 for an impossible date ("31 February"); MIN_VALUE when none.
     */
    private static long calendarDate(String t, Calendar todayMidnight) {
        int day = -1, month = -1, year = -1;
        Matcher m;
        if ((m = DAY_MONTH.matcher(t)).find()) {
            day = Integer.parseInt(m.group(1));
            month = indexOf(MONTHS, m.group(2).substring(0, 3));
            year = m.group(3) != null ? Integer.parseInt(m.group(3)) : -1;
        } else if ((m = MONTH_DAY.matcher(t)).find()) {
            month = indexOf(MONTHS, m.group(1).substring(0, 3));
            day = Integer.parseInt(m.group(2));
            year = m.group(3) != null ? Integer.parseInt(m.group(3)) : -1;
        } else if ((m = MONTH_DAY_TA.matcher(t)).find()) {
            month = indexOf(MONTHS_TA, m.group(1));
            day = Integer.parseInt(m.group(2));
            year = m.group(3) != null ? Integer.parseInt(m.group(3)) : -1;
        } else if ((m = DAY_MONTH_TA.matcher(t)).find()) {
            day = Integer.parseInt(m.group(1));
            month = indexOf(MONTHS_TA, m.group(2));
            year = m.group(3) != null ? Integer.parseInt(m.group(3)) : -1;
        }
        if (month < 0 || day < 0) return Long.MIN_VALUE;
        Calendar target = (Calendar) todayMidnight.clone();
        if (year > 0) target.set(Calendar.YEAR, year);
        for (int attempt = 0; attempt < 5; attempt++) {
            // Day 1 first: on 31 October, setting November alone would roll over to 1 December.
            target.set(Calendar.DAY_OF_MONTH, 1);
            target.set(Calendar.MONTH, month);
            if (day >= 1 && day <= target.getActualMaximum(Calendar.DAY_OF_MONTH)) {
                target.set(Calendar.DAY_OF_MONTH, day);
                // Already past this year: the next one ("5 January" said in November). Today counts.
                if (year < 0 && target.before(todayMidnight)) {
                    target.add(Calendar.YEAR, 1);
                    continue; // re-check the day (29 February) in the new year
                }
                return target.getTimeInMillis();
            }
            // 29 February in a year without it: the next leap year, unless a year was said.
            if (year > 0 || day > 29 || month != Calendar.FEBRUARY) return -1;
            target.add(Calendar.YEAR, 1);
        }
        return -1;
    }

    /** Start time of an event: spoken day (default the next one coming) plus spoken clock time; -1 if no time. */
    public static long parseDateTime(String text, long nowMillis) {
        return atTimeOnDay(parseDay(text, nowMillis), text, WEEKDAY.matcher(text).find(), nowMillis);
    }

    /**
     * The time said in {@code timeText} on {@code dayMidnight} (-1 for "no day said": the next time
     * it comes). A bare hour is a daytime hour ("at 3" is 3 PM, "at 9" is 9 AM); today it is the
     * next one coming. A day the user named by date ("today", "18 December") stays that day even if
     * the time has passed; a weekday that is today moves on a week. -1 when there is no time.
     */
    public static long atTimeOnDay(long dayMidnight, String timeText, boolean weekdayNamed, long nowMillis) {
        if (timeText == null) return -1;
        // "10" alone answers "What time?": read it as "at 10".
        String spoken = timeText.trim().matches("\\d{1,2}(?:[:.]\\d{2})?") ? "at " + timeText.trim() : timeText;
        TimeParser.Clock clock = TimeParser.parseClock(spoken);
        if (clock == null) return -1;
        if (dayMidnight < 0) {
            return TimeParser.resolveOnDay(midnight(nowMillis), spoken, nowMillis);
        }
        // resolveOnDay moves a passed time a week on only when it sees a weekday.
        String forResolve = weekdayNamed ? spoken + " monday" : spoken.replaceAll(WEEKDAY.pattern(), " ");
        long at = TimeParser.resolveOnDay(dayMidnight, forResolve, nowMillis);
        if (at < 0) return -1;
        if (!weekdayNamed && midnight(at) != dayMidnight) {
            // Keep the day the user named; only the hour from the resolution.
            Calendar resolved = Calendar.getInstance();
            resolved.setTimeInMillis(at);
            Calendar onDay = Calendar.getInstance();
            onDay.setTimeInMillis(dayMidnight);
            onDay.set(Calendar.HOUR_OF_DAY, resolved.get(Calendar.HOUR_OF_DAY));
            onDay.set(Calendar.MINUTE, resolved.get(Calendar.MINUTE));
            onDay.set(Calendar.SECOND, 0);
            onDay.set(Calendar.MILLISECOND, 0);
            at = onDay.getTimeInMillis();
        }
        return at;
    }

    /** Whether the text names a weekday ("on Friday", "வெள்ளிக்கிழமை"). */
    public static boolean namesWeekday(String text) {
        return text != null && WEEKDAY.matcher(text).find();
    }

    static long midnight(long millis) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(millis);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    /** Removes date words so the remainder can be used as the event title. */
    public static String stripDateWords(String text) {
        String t = text.replaceAll("(?i)\\b(day after tomorrow|tomorrow|today|tonight|next|on|this)\\b", " ");
        t = DAY_MONTH.matcher(t.toLowerCase(Locale.ROOT)).replaceAll(" ");
        t = MONTH_DAY.matcher(t).replaceAll(" ");
        t = MONTH_DAY_TA.matcher(t).replaceAll(" ");
        t = DAY_MONTH_TA.matcher(t).replaceAll(" ");
        t = t.replaceAll("ஆம்\\s*தேதி", " ");
        for (String d : WEEKDAYS_EN) t = t.replaceAll("\\b" + d + "\\b", " ");
        for (String d : WEEKDAYS_TA) t = t.replace(d + "க்கிழமை", " ").replace(d, " ");
        t = t.replace("நாளை மறுநாள்", " ").replace("நாளை", " ").replace("இன்று", " ").replace("இன்னைக்கு", " ");
        return t.replaceAll("\\s+", " ").trim();
    }

    private static int indexOf(String[] arr, String value) {
        for (int i = 0; i < arr.length; i++) if (arr[i].equalsIgnoreCase(value)) return i;
        return -1;
    }
}
