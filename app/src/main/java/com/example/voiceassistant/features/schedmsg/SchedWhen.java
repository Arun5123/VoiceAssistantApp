package com.example.voiceassistant.features.schedmsg;

import com.example.voiceassistant.assist.DateParser;
import com.example.voiceassistant.utils.TimeParser;

import java.util.Calendar;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * When a scheduled message goes out, from the spoken phrase: "in 3 days", "tomorrow at 9",
 * "on Friday", "tomorrow evening", "next week", "at 6 pm", "in 2 hours", "on 18 December".
 * A day without a clock time is a polite hour: 10 AM ("morning" 9, "afternoon" 2 PM, "evening" 6 PM,
 * "night"/"tonight" 8 PM). "In 3 days" keeps the current time of day when it is daytime.
 * Uses the phone's time zone (as DateParser/TimeParser do).
 */
final class SchedWhen {
    private SchedWhen() {}

    static final int DEFAULT_HOUR = 10;

    private static final String NUM = "(?:\\d+|an?|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|fifteen|twenty|thirty"
            + "|a couple of|couple of|a few|few)";
    private static final String MONTHS = "(?:january|february|march|april|may|june|july|august|september|october|november|december"
            + "|jan|feb|mar|apr|jun|jul|aug|sep|sept|oct|nov|dec)";
    private static final String WEEKDAYS = "(?:monday|tuesday|wednesday|thursday|friday|saturday|sunday)";
    private static final String CLOCK = "\\d{1,2}(?:[:.]\\d{2})?(?: ?[ap]\\.? ?m\\b\\.?)?(?: o'?clock)?";

    /** One piece of a time phrase. Pieces may follow each other ("tomorrow at 9 in the morning"). */
    static final String TOKEN = "(?:(?:in|after|within) " + NUM + " (?:minutes?|mins?|hours?|hrs?|days?|weeks?|months?)(?: from now| time| later)?"
            + "|day after tomorrow|tomorrow|today|tonight|this (?:morning|afternoon|evening)|next week|next month"
            + "|(?:on |this |next |coming |this coming )?" + WEEKDAYS
            + "|(?:in the |early |late )?(?:morning|afternoon|evening|night)"
            + "|(?:at|by|around|about) " + CLOCK
            + "|\\d{1,2}(?:[:.]\\d{2})? ?[ap]\\.? ?m\\b\\.?"
            + "|(?:on )?(?:the )?\\d{1,2}(?:st|nd|rd|th)?(?: of)? " + MONTHS
            + "|(?:on )?" + MONTHS + " \\d{1,2}(?:st|nd|rd|th)?"
            + "|(?:at )?noon|(?:at )?midnight)";
    /** A run of pieces, as a whole phrase. */
    static final Pattern PHRASE = Pattern.compile("\\b" + TOKEN + "(?:,? (?:and )?" + TOKEN + ")*\\b");

    private static final Pattern RELATIVE = Pattern.compile("\\b(?:in|after|within) (" + NUM + ") (minutes?|mins?|hours?|hrs?|days?|weeks?|months?)\\b");
    private static final Pattern PART = Pattern.compile("\\b(morning|afternoon|evening|night|tonight)\\b");

    /** The time to send, or -1 when the phrase holds no time (or only a time that has passed). */
    static long resolve(String phrase, long now) {
        if (phrase == null) return -1;
        String p = phrase.toLowerCase(Locale.ROOT).trim();
        if (p.isEmpty()) return -1;
        boolean hasClock = TimeParser.parseClock(p.replaceAll("(\\d) ?([ap])\\.? ?m\\b\\.?", "$1 $2m")) != null
                && p.matches(".*(?:\\d|noon|midnight).*");
        String clockText = p.replaceAll("(\\d) ?([ap])\\.? ?m\\b\\.?", "$1 $2m");

        Matcher rel = RELATIVE.matcher(p);
        if (rel.find()) {
            int n = number(rel.group(1));
            String unit = rel.group(2);
            if (unit.startsWith("min")) return now + n * 60_000L;
            if (unit.startsWith("h")) return now + n * 3_600_000L;
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(now);
            if (unit.startsWith("day")) c.add(Calendar.DAY_OF_MONTH, n);
            else if (unit.startsWith("week")) c.add(Calendar.DAY_OF_MONTH, 7 * n);
            else c.add(Calendar.MONTH, n);
            return onDay(midnight(c.getTimeInMillis()), p, clockText, hasClock, false, now, true, c.getTimeInMillis());
        }
        if (p.matches(".*\\bnext (?:week|month)\\b.*")) {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(now);
            if (p.contains("next week")) c.add(Calendar.DAY_OF_MONTH, 7);
            else c.add(Calendar.MONTH, 1);
            return onDay(midnight(c.getTimeInMillis()), p, clockText, hasClock, false, now, false, 0);
        }
        long day = DateParser.parseDay(p, now);
        if (day >= 0) return onDay(day, p, clockText, hasClock, DateParser.namesWeekday(p), now, false, 0);
        if (hasClock) return DateParser.atTimeOnDay(-1, clockText, false, now);
        Matcher part = PART.matcher(p);
        if (part.find()) {
            long at = at(midnight(now), partHour(part.group(1)), 0);
            return at > now ? at : -1;
        }
        return -1;
    }

    private static long onDay(long day, String p, String clockText, boolean hasClock, boolean weekday, long now,
                              boolean keepNowClock, long sameClock) {
        long at;
        if (hasClock) {
            at = DateParser.atTimeOnDay(day, clockText, weekday, now);
        } else {
            Matcher part = PART.matcher(p);
            if (part.find()) {
                at = at(day, partHour(part.group(1)), 0);
            } else if (keepNowClock) {
                Calendar c = Calendar.getInstance();
                c.setTimeInMillis(sameClock);
                int h = c.get(Calendar.HOUR_OF_DAY);
                int m = c.get(Calendar.MINUTE);
                m = ((m + 4) / 5) * 5; // a round-ish minute
                if (m == 60) {
                    m = 0;
                    h++;
                }
                at = h >= 8 && h < 21 ? at(day, h, m) : at(day, DEFAULT_HOUR, 0);
            } else {
                at = at(day, DEFAULT_HOUR, 0);
                if (at <= now && weekday) at = at(day + 7 * 86_400_000L + 3_600_000L, DEFAULT_HOUR, 0);
            }
        }
        return at > now ? at : -1;
    }

    static int partHour(String part) {
        switch (part) {
            case "morning": return 9;
            case "afternoon": return 14;
            case "evening": return 18;
            default: return 20;
        }
    }

    static int number(String w) {
        String s = w.trim();
        if (s.matches("\\d+")) return Integer.parseInt(s);
        switch (s) {
            case "a": case "an": case "one": return 1;
            case "two": case "a couple of": case "couple of": return 2;
            case "three": case "a few": case "few": return 3;
            case "four": return 4;
            case "five": return 5;
            case "six": return 6;
            case "seven": return 7;
            case "eight": return 8;
            case "nine": return 9;
            case "ten": return 10;
            case "eleven": return 11;
            case "twelve": return 12;
            case "fifteen": return 15;
            case "twenty": return 20;
            case "thirty": return 30;
            default: return 1;
        }
    }

    private static long at(long dayMillis, int hour, int minute) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(dayMillis);
        c.set(Calendar.HOUR_OF_DAY, hour);
        c.set(Calendar.MINUTE, minute);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    static long midnight(long millis) {
        return at(millis, 0, 0);
    }
}
