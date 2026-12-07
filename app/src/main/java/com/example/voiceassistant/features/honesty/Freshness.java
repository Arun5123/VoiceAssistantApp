package com.example.voiceassistant.features.honesty;

import com.example.voiceassistant.features.trader.NseCalendar;
import com.example.voiceassistant.utils.JarvisClock;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * How old a price is and how to say so (batch 12, decision 15). Pure Java: every method takes the moments it needs, and the
 * "now" and the market hours come from {@link JarvisClock} and the NSE calendar, so a test can set a fake clock.
 */
public final class Freshness {
    private Freshness() {}

    /** In market hours a price older than this is delayed: it is not spoken and never sets an alert off. */
    public static final long STALE_MS = 30 * 60_000L;

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);
    private static final String[] DAYS_TA = {"திங்கள்", "செவ்வாய்", "புதன்", "வியாழன்", "வெள்ளி", "சனி", "ஞாயிறு"};

    private static volatile NseCalendar calendar;

    /** The calendar the market-hours check uses (the stored one when the trader code has read it); null goes back to the bundled one. */
    public static void useCalendar(NseCalendar c) {
        calendar = c;
    }

    private static NseCalendar cal() {
        NseCalendar c = calendar;
        if (c == null) {
            c = NseCalendar.bundled();
            calendar = c;
        }
        return c;
    }

    public static boolean marketOpen(long nowMs) {
        return cal().isOpen(LocalDateTime.ofInstant(Instant.ofEpochMilli(nowMs), NseCalendar.IST));
    }

    /** Whether the session is running on {@link JarvisClock} right now. */
    public static boolean marketOpenNow() {
        return marketOpen(JarvisClock.millis());
    }

    /** A price traded at {@code asOfMs} is too old to give while the market is open (asOfMs 0 = unknown time: not judged). */
    public static boolean stale(long asOfMs, long nowMs) {
        if (asOfMs <= 0) return false;
        return marketOpen(nowMs) && nowMs - asOfMs > STALE_MS;
    }

    /** "as of 11:42 am", "as of yesterday 3:30 pm", "as of Friday 3:30 pm", "as of 10 Nov 3:30 pm". */
    public static String asOf(long asOfMs, long nowMs, boolean ta) {
        if (asOfMs <= 0) return ta ? "நேரம் தெரியவில்லை" : "at an unknown time";
        LocalDateTime at = LocalDateTime.ofInstant(Instant.ofEpochMilli(asOfMs), NseCalendar.IST);
        LocalDate today = LocalDateTime.ofInstant(Instant.ofEpochMilli(nowMs), NseCalendar.IST).toLocalDate();
        long days = today.toEpochDay() - at.toLocalDate().toEpochDay();
        String time = at.format(TIME).toLowerCase(Locale.ENGLISH);
        if (ta) {
            String day = days <= 0 ? "இன்று " : days == 1 ? "நேற்று " : days < 7 ? DAYS_TA[at.getDayOfWeek().getValue() - 1] + " " : at.format(DATE) + " ";
            return day + time + " நிலவரப்படி";
        }
        String day = days <= 0 ? "" : days == 1 ? "yesterday " : days < 7 ? at.format(DAY) + " " : at.format(DATE) + " ";
        return "as of " + day + time;
    }

    /** "as of 11:42 am, from Yahoo". */
    public static String asOfFrom(long asOfMs, long nowMs, String source, boolean ta) {
        String when = asOf(asOfMs, nowMs, ta);
        return ta ? when + " (" + source + ")" : when + ", from " + source;
    }

    /** What is said instead of a price that is too old in market hours. */
    public static String delayed(boolean ta) {
        return ta ? "சந்தை நேரத்தில் விலை தகவல் தாமதமாக இருக்கிறது. உங்கள் ப்ரோக்கர் ஆப்பைப் பாருங்கள்."
                : "The price data is delayed right now, so I won't quote it. Please check your broker app.";
    }

    /** The age of data in a few words for the health check ("12 minutes", "3 hours", "2 days"). */
    public static String age(long ms, boolean ta) {
        long min = Math.max(0, ms / 60_000L);
        if (min < 1) return ta ? "ஒரு நிமிடத்துக்குள்" : "under a minute";
        if (min < 90) return ta ? min + " நிமிடம்" : min + (min == 1 ? " minute" : " minutes");
        long h = min / 60;
        if (h < 48) return ta ? h + " மணி நேரம்" : h + " hours";
        long d = h / 24;
        return ta ? d + " நாள்" : d + " days";
    }

    static ZoneId zone() {
        return NseCalendar.IST;
    }
}
