package com.example.voiceassistant.features.delivery;

import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Days as yyyymmdd ints in the phone's time zone, and the expected delivery day a message promises. Pure: every
 * function takes the reference time and zone, so tests run on a fake clock. Relative promises ("in 25 mins", "by 20th Nov")
 * reuse {@code features.shop.Delivery.hours}; the rest is matched here.
 */
public final class DeliveryDates {
    private DeliveryDates() {}

    private static final String[] MONTHS = {"jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec"};
    private static final String[] WEEKDAYS = {"sun", "mon", "tue", "wed", "thu", "fri", "sat"};
    private static final long DAY_MS = 86_400_000L;

    /** A word that ties a date to the delivery ("by", "expected", "arriving"), checked just before the date. */
    private static final Pattern KEY = Pattern.compile("(?i)(?:expect\\w*|arriv\\w*|deliver\\w*|\\bby\\b|reach\\w*|scheduled|estimated|\\bdue\\b|\\bcome|coming|attempt\\w*|try again)");
    /** A date that is about something else: the order's own day, not the delivery day. */
    private static final Pattern NOT_KEY = Pattern.compile("(?i)(?:placed|ordered|order date|dispatched|shipped|booked|refund)");
    private static final int WINDOW = 18;

    private static final Pattern TODAY = Pattern.compile("(?i)\\b(?:today|tonight|this (?:morning|afternoon|evening))\\b");
    private static final Pattern TOMORROW = Pattern.compile("(?i)\\btomorrow\\b");
    private static final Pattern DAY_AFTER = Pattern.compile("(?i)\\bday after tomorrow\\b");
    private static final Pattern IN_MINS = Pattern.compile("(?i)\\bin (\\d{1,3}) ?(?:mins?|minutes?|hours?|hrs?)\\b");
    private static final Pattern IN_DAYS = Pattern.compile("(?i)\\bin (\\d{1,2}) days?\\b");
    private static final Pattern DMY = Pattern.compile("(\\d{1,2})[-/.](\\d{1,2})[-/.](\\d{4}|\\d{2})\\b");
    private static final Pattern D_MON = Pattern.compile("(?i)\\b(\\d{1,2})(?:st|nd|rd|th)?\\s+(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\\b(?:,?\\s+(\\d{4}))?");
    private static final Pattern MON_D = Pattern.compile("(?i)\\b(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\\s+(\\d{1,2})(?:st|nd|rd|th)?\\b(?:,?\\s+(\\d{4}))?");
    private static final Pattern WEEKDAY = Pattern.compile("(?i)\\b(sun|mon|tue|tues|wed|thu|thur|thurs|fri|sat)(?:day|sday|nesday|rsday|urday)?\\b");

    /** yyyymmdd of a moment in {@code tz}. */
    public static int ymd(long millis, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz, Locale.ENGLISH);
        c.setTimeInMillis(millis);
        return c.get(Calendar.YEAR) * 10000 + (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DAY_OF_MONTH);
    }

    /** The day {@code days} after {@code day} (negative goes back). */
    public static int addDays(int day, int days, TimeZone tz) {
        Calendar c = noon(day, tz);
        c.add(Calendar.DAY_OF_MONTH, days);
        return ymdOf(c);
    }

    /** Midnight-free noon of a yyyymmdd day, so DST never moves it to another day. */
    static Calendar noon(int day, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz, Locale.ENGLISH);
        c.clear();
        c.set(day / 10000, (day / 100 % 100) - 1, day % 100, 12, 0, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c;
    }

    private static int ymdOf(Calendar c) {
        return c.get(Calendar.YEAR) * 10000 + (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DAY_OF_MONTH);
    }

    /** Whole days from {@code from} to {@code to} (negative when {@code to} is earlier). */
    public static int daysBetween(int from, int to, TimeZone tz) {
        long a = noon(from, tz).getTimeInMillis();
        long b = noon(to, tz).getTimeInMillis();
        return (int) Math.round((b - a) / (double) DAY_MS);
    }

    /**
     * The expected delivery day the message promises, as yyyymmdd, or 0 when it promises none. {@code refMillis} is the
     * message's own time, so "tomorrow" means the day after the message, not after the moment this is read.
     */
    public static int expected(String body, long refMillis, TimeZone tz) {
        if (body == null || body.trim().isEmpty()) return 0;
        String s = body;
        int ref = ymd(refMillis, tz);
        int day;
        if ((day = firstKeyed(DAY_AFTER, s, ref, tz, 2)) > 0) return day;
        if ((day = firstKeyed(TOMORROW, s, ref, tz, 1)) > 0) return day;
        if ((day = firstKeyed(TODAY, s, ref, tz, 0)) > 0) return day;
        Matcher m = IN_MINS.matcher(s);
        if (m.find()) return ref; // "arriving in 25 mins" is today
        m = IN_DAYS.matcher(s);
        if (m.find()) return addDays(ref, Integer.parseInt(m.group(1)), tz);
        m = DMY.matcher(s);
        while (m.find()) {
            if (!keyBefore(s, m.start())) continue;
            int y = Integer.parseInt(m.group(3));
            int d = date(y < 100 ? 2000 + y : y, Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1)), tz);
            if (d > 0) return d;
        }
        m = D_MON.matcher(s);
        while (m.find()) {
            if (!keyBefore(s, m.start())) continue;
            int d = dateNear(m.group(3), monthOf(m.group(2)), Integer.parseInt(m.group(1)), refMillis, tz);
            if (d > 0) return d;
        }
        m = MON_D.matcher(s);
        while (m.find()) {
            if (!keyBefore(s, m.start())) continue;
            int d = dateNear(m.group(3), monthOf(m.group(1)), Integer.parseInt(m.group(2)), refMillis, tz);
            if (d > 0) return d;
        }
        m = WEEKDAY.matcher(s);
        while (m.find()) {
            if (!keyBefore(s, m.start())) continue;
            int target = indexOf(WEEKDAYS, m.group(1).toLowerCase(Locale.ROOT).substring(0, 3));
            int refDow = noon(ref, tz).get(Calendar.DAY_OF_WEEK) - 1;
            return addDays(ref, (target - refDow + 7) % 7, tz);
        }
        return 0;
    }

    /** The day {@code offset} days from the message's day, for the first match of {@code p} that has a key word before it. */
    private static int firstKeyed(Pattern p, String s, int ref, TimeZone tz, int offset) {
        Matcher m = p.matcher(s);
        while (m.find()) {
            if (keyBefore(s, m.start())) return addDays(ref, offset, tz);
        }
        return 0;
    }

    /** A date with the key word just before it and no "placed / shipped" word in the same stretch. */
    private static boolean keyBefore(String s, int at) {
        String before = s.substring(Math.max(0, at - WINDOW), at);
        return KEY.matcher(before).find() && !NOT_KEY.matcher(before).find();
    }

    private static int monthOf(String word) {
        return indexOf(MONTHS, word.toLowerCase(Locale.ROOT).substring(0, 3)) + 1;
    }

    private static int indexOf(String[] a, String s) {
        for (int i = 0; i < a.length; i++) if (a[i].equals(s)) return i;
        return 0;
    }

    /** A day/month with no year (or a given one). Without a year it is the nearest such day, not more than ~5 months back. */
    private static int dateNear(String yearText, int month, int day, long refMillis, TimeZone tz) {
        int refYear = ymd(refMillis, tz) / 10000;
        if (yearText != null) return date(Integer.parseInt(yearText), month, day, tz);
        int d = date(refYear, month, day, tz);
        if (d == 0) return 0;
        if (noon(d, tz).getTimeInMillis() < refMillis - 150L * DAY_MS) d = date(refYear + 1, month, day, tz);
        return d;
    }

    /** yyyymmdd for a real calendar day, 0 when the day doesn't exist. */
    static int date(int year, int month, int day, TimeZone tz) {
        if (month < 1 || month > 12 || day < 1 || day > 31) return 0;
        Calendar c = Calendar.getInstance(tz, Locale.ENGLISH);
        c.clear();
        c.setLenient(false);
        try {
            c.set(year, month - 1, day, 12, 0, 0);
            c.getTimeInMillis();
            return ymdOf(c);
        } catch (IllegalArgumentException e) {
            return 0;
        }
    }

    private static final String[] MONTHS_TA = {"ஜனவரி", "பிப்ரவரி", "மார்ச்", "ஏப்ரல்", "மே", "ஜூன்", "ஜூலை", "ஆகஸ்ட்",
            "செப்டம்பர்", "அக்டோபர்", "நவம்பர்", "டிசம்பர்"};

    /** Spoken day relative to today: "today", "tomorrow", "on 3 Dec" (with the year when it is another year). */
    public static String label(int day, int today, TimeZone tz, boolean tamil) {
        if (day <= 0) return "";
        if (day == today) return tamil ? "இன்று" : "today";
        if (day == addDays(today, 1, tz)) return tamil ? "நாளை" : "tomorrow";
        int month = Math.max(1, Math.min(12, day / 100 % 100));
        String text;
        if (tamil) {
            text = day % 100 + " " + MONTHS_TA[month - 1];
            if (day / 10000 != today / 10000) text += " " + day / 10000;
            return text;
        }
        String mon = MONTHS[month - 1];
        text = day % 100 + " " + Character.toUpperCase(mon.charAt(0)) + mon.substring(1);
        if (day / 10000 != today / 10000) text += " " + day / 10000;
        return "on " + text;
    }
}
