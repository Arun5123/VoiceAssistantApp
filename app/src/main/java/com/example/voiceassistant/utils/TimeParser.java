package com.example.voiceassistant.utils;

import java.util.Calendar;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses spoken times and durations in English and Tamil, e.g. "6:30 pm", "at 7 a.m.",
 * "at 7 in the evening", "tonight at 9", "noon", "half past 7", "quarter to 8",
 * "காலை 6 மணிக்கு", "in 10 minutes", "in half an hour", "in two hours", "5 நிமிடம்",
 * "1 hour 30 minutes".
 *
 * A bare hour ("at 7") is ambiguous: for a reminder it means the next 7 o'clock coming
 * ({@link #resolveTriggerMillis}); on a named day it means a daytime hour ({@link #resolveOnDay}).
 */
public final class TimeParser {
    private TimeParser() {}

    /** A clock time; {@code ambiguous} when am/pm was left unsaid ("at 7", "7:30"). */
    public static final class Clock {
        public final int hour;
        public final int minute;
        public final boolean ambiguous;

        Clock(int hour, int minute, boolean ambiguous) {
            this.hour = hour;
            this.minute = minute;
            this.ambiguous = ambiguous;
        }
    }

    private static final Pattern HOURS = Pattern.compile(
            "(\\d+(?:\\.\\d+)?)\\s*(?:hours?|hrs?|மணி\\s*நேர)", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern MINUTES = Pattern.compile(
            "(\\d+)\\s*(?:minutes?|mins?|நிமிட)", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern SECONDS = Pattern.compile(
            "(\\d+)\\s*(?:seconds?|secs?|வினாடி|நொடி)", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    // 6:30 pm, 6.30 p.m., 6 pm, 0630
    private static final Pattern CLOCK_AMPM = Pattern.compile(
            "\\b(\\d{1,2})(?:[:.\\s](\\d{2}))?\\s*([ap])\\.?\\s?m\\b\\.?", Pattern.CASE_INSENSITIVE);
    // 18:30
    private static final Pattern CLOCK_24H = Pattern.compile("\\b(\\d{1,2})[:.](\\d{2})\\b");
    // "at 7"
    private static final Pattern CLOCK_AT = Pattern.compile("\\bat\\s+(\\d{1,2})\\b", Pattern.CASE_INSENSITIVE);
    // "7 o'clock" (Tanglish "7 mani" becomes this too)
    private static final Pattern OCLOCK = Pattern.compile("\\b(\\d{1,2})\\s*o\\s?'?\\s?clock\\b", Pattern.CASE_INSENSITIVE);
    // "half past 7", "quarter past 7"
    private static final Pattern PAST = Pattern.compile("\\b(half|quarter) past (\\d{1,2})\\b", Pattern.CASE_INSENSITIVE);
    // "quarter to 8"
    private static final Pattern QUARTER_TO = Pattern.compile("\\bquarter to (\\d{1,2})\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern NOON = Pattern.compile("\\b(?:12\\s+)?(?:noon|midday|mid day)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern MIDNIGHT = Pattern.compile("\\b(?:12\\s+)?midnight\\b", Pattern.CASE_INSENSITIVE);
    /**
     * Part of the day said with the time: "in the evening", "tonight", "at night", "morning 7",
     * "7 in the morning". A word in the task ("call the night shift") doesn't count.
     */
    private static final Pattern PERIOD = Pattern.compile(
            "\\b(?:in the|this|tomorrow|today|every|early|late)\\s+(morning|afternoon|evening|night)\\b"
                    + "|\\b(tonight)\\b|\\bat (night)\\b"
                    + "|\\b(morning|afternoon|evening|night)\\s+(?:at\\s+)?\\d"
                    + "|\\d(?:[:.]\\d{2})?\\s+(?:o\\s?'?\\s?clock\\s+)?(?:in the\\s+)?(morning|afternoon|evening|night)\\b",
            Pattern.CASE_INSENSITIVE);
    // காலை 6 மணிக்கு / மாலை 5:30 மணி / 6 மணிக்கு
    private static final Pattern CLOCK_TAMIL = Pattern.compile(
            "(காலை|விடியற்காலை|மதியம்|பிற்பகல்|மாலை|சாயங்காலம்|இரவு|ராத்திரி)?\\s*(\\d{1,2})(?:[:.](\\d{2}))?\\s*மணி(?!\\s*நேர)");
    private static final Pattern WEEKDAY = Pattern.compile(
            "\\b(?:monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\b|திங்கள்|செவ்வாய்|புதன்|வியாழன்|வெள்ளி|சனி|ஞாயிறு",
            Pattern.CASE_INSENSITIVE);

    // ------------------------------------------------------------------ durations

    private static final String[][] NUMBER_WORDS = {
            {"twenty five", "25"}, {"forty five", "45"}, {"one", "1"}, {"two", "2"}, {"three", "3"}, {"four", "4"},
            {"five", "5"}, {"six", "6"}, {"seven", "7"}, {"eight", "8"}, {"nine", "9"}, {"ten", "10"},
            {"eleven", "11"}, {"twelve", "12"}, {"fifteen", "15"}, {"twenty", "20"}, {"thirty", "30"},
            {"forty", "40"}, {"fifty", "50"}, {"sixty", "60"}, {"ninety", "90"}};
    private static final String UNIT_AHEAD = "(?=\\s+(?:hours?|hrs?|minutes?|mins?|seconds?|secs?)\\b)";

    /**
     * Spoken durations in digits: "half an hour" -> "30 minutes", "an hour and a half" -> "90 minutes",
     * "two hours" -> "2 hours", "a couple of minutes" -> "2 minutes".
     */
    static String durationDigits(String text) {
        String t = text;
        t = t.replaceAll("(?i)\\b(?:an?|one) (?:hour and a half|and a half hours?)\\b", "90 minutes");
        t = t.replaceAll("(?i)\\bhalf (?:an )?hour\\b", "30 minutes");
        t = t.replaceAll("(?i)\\ba couple of (hours?|minutes?)\\b", "2 $1");
        t = t.replaceAll("(?i)\\b(?:an?) (hour|minute)\\b", "1 $1");
        for (String[] w : NUMBER_WORDS) {
            t = t.replaceAll("(?i)\\b" + w[0] + UNIT_AHEAD, w[1]);
        }
        // "2 and a half hours"
        Matcher half = Pattern.compile("(?i)\\b(\\d+) and a half hours?\\b").matcher(t);
        StringBuffer sb = new StringBuffer();
        while (half.find()) half.appendReplacement(sb, (Integer.parseInt(half.group(1)) * 60 + 30) + " minutes");
        half.appendTail(sb);
        return sb.toString();
    }

    /** Total seconds in the spoken duration, or -1 when none is present. */
    public static long parseDurationSeconds(String text) {
        if (text == null) return -1;
        String t = durationDigits(text);
        long total = 0;
        boolean found = false;
        Matcher m = HOURS.matcher(t);
        if (m.find()) { total += Math.round(Double.parseDouble(m.group(1)) * 3600); found = true; }
        m = MINUTES.matcher(t);
        if (m.find()) { total += Long.parseLong(m.group(1)) * 60; found = true; }
        m = SECONDS.matcher(t);
        if (m.find()) { total += Long.parseLong(m.group(1)); found = true; }
        return found ? total : -1;
    }

    // ------------------------------------------------------------------ clock times

    /** {hour (0-23), minute} or null when the text contains no clock time. */
    public static int[] parseClockTime(String text) {
        Clock c = parseClock(text);
        return c == null ? null : new int[]{c.hour, c.minute};
    }

    /** The clock time in the text (with "in the evening"/"tonight" applied), or null. */
    public static Clock parseClock(String text) {
        if (text == null) return null;
        Matcher m = CLOCK_AMPM.matcher(text);
        if (m.find()) {
            int h = Integer.parseInt(m.group(1));
            int min = m.group(2) != null ? Integer.parseInt(m.group(2)) : 0;
            boolean pm = m.group(3).equalsIgnoreCase("p");
            if (h < 1 || h > 12 || min > 59) return null;
            if (pm && h != 12) h += 12;
            if (!pm && h == 12) h = 0;
            return new Clock(h, min, false);
        }
        m = CLOCK_TAMIL.matcher(text);
        if (m.find()) {
            int h = Integer.parseInt(m.group(2));
            int min = m.group(3) != null ? Integer.parseInt(m.group(3)) : 0;
            if (h > 23 || min > 59) return null;
            String period = m.group(1);
            if (period != null && h <= 12) {
                boolean afternoon = period.equals("மதியம்") || period.equals("பிற்பகல்")
                        || period.equals("மாலை") || period.equals("சாயங்காலம்");
                boolean night = period.equals("இரவு") || period.equals("ராத்திரி");
                if (afternoon && h < 12) h += 12;
                if (night && h >= 6 && h < 12) h += 12;
                if (night && h == 12) h = 0;
                if (!afternoon && !night && h == 12) h = 0;
            }
            return new Clock(h, min, period == null && h >= 1 && h <= 12);
        }
        if (NOON.matcher(text).find()) return new Clock(12, 0, false);
        if (MIDNIGHT.matcher(text).find()) return new Clock(0, 0, false);
        m = QUARTER_TO.matcher(text);
        if (m.find()) {
            int h = Integer.parseInt(m.group(1)) - 1;
            if (h < 0 || h > 22) return null;
            return withPeriod(text, h == 0 ? 12 : h, 45);
        }
        m = PAST.matcher(text);
        if (m.find()) {
            int h = Integer.parseInt(m.group(2));
            if (h > 23) return null;
            return withPeriod(text, h, m.group(1).equalsIgnoreCase("half") ? 30 : 15);
        }
        m = CLOCK_24H.matcher(text);
        if (m.find()) {
            int h = Integer.parseInt(m.group(1));
            int min = Integer.parseInt(m.group(2));
            if (h > 23 || min > 59) return null;
            return withPeriod(text, h, min);
        }
        m = OCLOCK.matcher(text);
        if (m.find()) {
            int h = Integer.parseInt(m.group(1));
            if (h > 23) return null;
            return withPeriod(text, h, 0);
        }
        m = CLOCK_AT.matcher(text);
        if (m.find()) {
            int h = Integer.parseInt(m.group(1));
            if (h > 23) return null;
            return withPeriod(text, h, 0);
        }
        return null;
    }

    /** An hour said without am/pm, made definite by "in the evening", "tonight", "morning", ... */
    private static Clock withPeriod(String text, int h, int min) {
        if (h < 1 || h > 12) return new Clock(h, min, false);
        Matcher p = PERIOD.matcher(text);
        if (!p.find()) return new Clock(h, min, true);
        String period = null;
        for (int g = 1; g <= p.groupCount() && period == null; g++) period = p.group(g);
        period = period == null ? "" : period.toLowerCase(Locale.ROOT);
        switch (period) {
            case "morning":
                if (h == 12) h = 0;
                break;
            case "afternoon":
            case "evening":
                if (h < 12) h += 12;
                break;
            default: // night, tonight: "10 at night" is 22:00, "2 at night" is 2 AM
                if (h >= 6 && h < 12) h += 12;
                else if (h == 12) h = 0;
                break;
        }
        return new Clock(h, min, false);
    }

    /**
     * Absolute trigger time for a reminder: a duration counts from now, a clock time is the next
     * occurrence of that time ("at 7" said at 2 PM is 7 PM today). Returns -1 when no time is spoken.
     */
    public static long resolveTriggerMillis(String text, long nowMillis) {
        Clock clock = parseClock(text);
        if (clock != null) return nextOccurrence(clock, nowMillis);
        long seconds = parseDurationSeconds(text);
        return seconds > 0 ? nowMillis + seconds * 1000 : -1;
    }

    /**
     * The next time the clock shows that time. A bare 1-5 ("at 2") said during the day is the
     * afternoon: "remind me at 2" at 2:30 PM is 2 PM tomorrow, not 2 AM. Late at night (10 PM to
     * 6 AM) it can be the early morning ("wake me at 5" at 11 PM).
     */
    private static long nextOccurrence(Clock clock, long now) {
        long best = nextAt(clock.hour, clock.minute, now);
        if (!clock.ambiguous) return best;
        long other = nextAt((clock.hour + 12) % 24, clock.minute, now);
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        int nowHour = c.get(Calendar.HOUR_OF_DAY);
        boolean daytime = nowHour >= 6 && nowHour < 22;
        if (daytime) {
            boolean bestNight = isSmallHours(best), otherNight = isSmallHours(other);
            if (bestNight != otherNight) return bestNight ? other : best;
        }
        return Math.min(best, other);
    }

    /** 1:00 to 5:59 in the morning: when people sleep, not when they want reminders. */
    private static boolean isSmallHours(long millis) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(millis);
        int h = c.get(Calendar.HOUR_OF_DAY);
        return h >= 1 && h <= 5;
    }

    private static long nextAt(int hour, int minute, long now) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        c.set(Calendar.HOUR_OF_DAY, hour);
        c.set(Calendar.MINUTE, minute);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        if (c.getTimeInMillis() <= now) c.add(Calendar.DAY_OF_MONTH, 1);
        return c.getTimeInMillis();
    }

    /**
     * The time on a named day ("tomorrow at 7", "on friday at 5"), or -1 when no time is spoken.
     * A bare hour on another day is a daytime hour: 7-11 and 12 as said, 1-6 in the afternoon.
     * Today it is the next one coming. A time already past moves to the next such day: tomorrow,
     * or next week when a weekday was named ("on friday at 9 am" said on Friday afternoon).
     *
     * @param dayMidnight midnight of the day, as from {@code DateParser.parseDay}
     */
    public static long resolveOnDay(long dayMidnight, String text, long nowMillis) {
        Clock clock = parseClock(text);
        if (clock == null) return -1;
        boolean today = midnight(nowMillis) == midnight(dayMidnight);
        int h = clock.hour;
        if (clock.ambiguous) {
            if (today) {
                long a = onDay(dayMidnight, clock.hour, clock.minute);
                long b = onDay(dayMidnight, (clock.hour + 12) % 24, clock.minute);
                long first = Math.min(a, b), second = Math.max(a, b);
                if (first > nowMillis) return first;
                if (second > nowMillis) return second;
            }
            if (h >= 1 && h <= 6) h += 12;
        }
        long at = onDay(dayMidnight, h, clock.minute);
        if (at <= nowMillis) {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(at);
            c.add(Calendar.DAY_OF_MONTH, WEEKDAY.matcher(text).find() ? 7 : 1);
            at = c.getTimeInMillis();
        }
        return at;
    }

    private static long onDay(long dayMillis, int hour, int minute) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(dayMillis);
        c.set(Calendar.HOUR_OF_DAY, hour);
        c.set(Calendar.MINUTE, minute);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    private static long midnight(long millis) {
        return onDay(millis, 0, 0);
    }

    // ------------------------------------------------------------------ reminder titles

    private static final String MARK = "\u0001";

    /**
     * Removes time/duration phrases so the remainder can be used as a reminder title. Only the
     * little words that belonged to the time go with it: "buy milk at the store at 5 pm" keeps
     * "at the store".
     */
    public static String stripTimePhrases(String text) {
        String t = durationDigits(text);
        Pattern[] phrases = {CLOCK_AMPM, PERIOD_PHRASE, NOON, MIDNIGHT, QUARTER_TO, PAST, OCLOCK, CLOCK_TAMIL,
                CLOCK_24H, HOURS, MINUTES, SECONDS};
        for (Pattern p : phrases) t = p.matcher(t).replaceAll(" " + MARK + " ");
        t = CLOCK_AT.matcher(t).replaceAll(" " + MARK + " ");
        // The rest of a Tamil word glued to the time ("6 மணிக்கு", "10 நிமிடத்தில்") and "பிறகு"/"கழித்து" after it.
        t = t.replaceAll(MARK + "\\s*[\\u0B80-\\u0BFF]*(?:\\s+(?:பிறகு|கழித்து))?", MARK);
        // "in 10 minutes", "at 5 pm", "after an hour", "for 2 hours": the word went with the time.
        t = t.replaceAll("(?i)\\b(?:at|in|after|for|by|around|about|within)\\s+(?=" + MARK + ")", " ");
        // "in 1 hour and 30 minutes": the "and" joins two parts of one duration; "10 minutes later".
        t = t.replaceAll(MARK + "\\s*(?:and\\s+)?" + MARK, MARK).replaceAll(MARK + "\\s*(?:and\\s+)?" + MARK, MARK);
        t = t.replaceAll("(?i)" + MARK + "\\s*(?:later|from now)\\b", MARK);
        t = t.replace(MARK, " ");
        t = t.replaceAll("(?i)\\b(?:tomorrow|today)\\b", " ");
        t = t.replaceAll("\\s+", " ").trim();
        // A preposition left dangling at the end ("call amma at").
        t = t.replaceAll("(?i)\\s+(?:at|in|after|for|by)$", "");
        return t.trim();
    }

    /** "in the evening", "tonight", "at night" (the time's own words, for titles). */
    private static final Pattern PERIOD_PHRASE = Pattern.compile(
            "\\b(?:in the|this)\\s+(?:morning|afternoon|evening|night)\\b|\\btonight\\b|\\bat night\\b",
            Pattern.CASE_INSENSITIVE);
}
