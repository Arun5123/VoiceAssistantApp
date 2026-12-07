package com.example.voiceassistant.features.shop;

import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Turns a delivery promise ("18 mins", "25-30 mins", "Tomorrow", "20th Nov", "by Tue 17 Nov") into hours from now. Pure Java. */
public final class Delivery {
    private Delivery() {}

    private static final String[] MONTHS = {"jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec"};
    private static final String[] DAYS = {"sun", "mon", "tue", "wed", "thu", "fri", "sat"};
    private static final Pattern RANGE = Pattern.compile("(\\d{1,3})\\s*-\\s*(\\d{1,3})\\s*(?:mins?|minutes?)");
    private static final Pattern MINS = Pattern.compile("(\\d{1,3})\\s*(?:mins?|minutes?)");
    private static final Pattern HOURS = Pattern.compile("(\\d{1,2})\\s*(?:hours?|hrs?)");
    private static final Pattern DATE = Pattern.compile("(\\d{1,2})(?:st|nd|rd|th)?\\s+(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*");
    private static final Pattern IN_DAYS = Pattern.compile("in (\\d{1,2}) days?");

    /** Hours until delivery, NaN when the text promises nothing readable. */
    public static double hours(String text, long now, TimeZone tz) {
        if (text == null || text.trim().isEmpty()) return Double.NaN;
        String s = text.toLowerCase(Locale.ROOT).trim();
        Matcher m = RANGE.matcher(s);
        if (m.find()) return (Integer.parseInt(m.group(1)) + Integer.parseInt(m.group(2))) / 2.0 / 60.0;
        m = MINS.matcher(s);
        if (m.find()) return Integer.parseInt(m.group(1)) / 60.0;
        m = HOURS.matcher(s);
        if (m.find()) return Integer.parseInt(m.group(1));
        if (s.contains("day after tomorrow")) return 48;
        if (s.contains("tomorrow")) return 24;
        if (s.contains("today") || s.contains("tonight")) return 6;
        m = IN_DAYS.matcher(s);
        if (m.find()) return Integer.parseInt(m.group(1)) * 24.0;
        m = DATE.matcher(s);
        if (m.find()) {
            int day = Integer.parseInt(m.group(1));
            int month = indexOf(MONTHS, m.group(2));
            Calendar today = Calendar.getInstance(tz);
            today.setTimeInMillis(now);
            Calendar target = Calendar.getInstance(tz);
            target.clear();
            target.set(today.get(Calendar.YEAR), month, day, 12, 0, 0);
            if (target.getTimeInMillis() < now - 12L * 3600_000L) target.add(Calendar.YEAR, 1);
            return Math.max(2, (target.getTimeInMillis() - now) / 3600_000.0);
        }
        for (int i = 0; i < DAYS.length; i++) {
            if (Pattern.compile("\\b" + DAYS[i] + "[a-z]*\\b").matcher(s).find()) {
                Calendar today = Calendar.getInstance(tz);
                today.setTimeInMillis(now);
                int diff = (i - (today.get(Calendar.DAY_OF_WEEK) - 1) + 7) % 7;
                if (diff == 0) diff = 7;
                return diff * 24.0;
            }
        }
        return Double.NaN;
    }

    private static int indexOf(String[] a, String s) {
        for (int i = 0; i < a.length; i++) if (a[i].equals(s)) return i;
        return 0;
    }

    /** Spoken form: "in 18 minutes", "tomorrow", "by 20th Nov". */
    public static String say(String promise, boolean tamil) {
        if (promise == null || promise.isEmpty()) return tamil ? "டெலிவரி நேரம் தெரியவில்லை" : "delivery time not shown";
        String p = promise.trim();
        String l = p.toLowerCase(Locale.ROOT);
        Matcher m = RANGE.matcher(l);
        if (m.find()) return tamil ? m.group(1) + " முதல் " + m.group(2) + " நிமிடத்தில்" : "in " + m.group(1) + " to " + m.group(2) + " minutes";
        m = MINS.matcher(l);
        if (m.find()) return tamil ? m.group(1) + " நிமிடத்தில்" : "in " + m.group(1) + " minutes";
        if (l.equals("tomorrow")) return tamil ? "நாளை" : "tomorrow";
        if (l.equals("today")) return tamil ? "இன்று" : "today";
        return tamil ? p + " அன்று" : "by " + p;
    }
}
