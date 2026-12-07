package com.example.voiceassistant.features.comms;

import java.util.Calendar;
import java.util.TimeZone;

/** Spoken times, days and durations in English and Tamil ("3:15 PM yesterday", "நேற்று மாலை 6:30"). */
final class TimeWords {
    private TimeWords() {}

    private static final String[] DAYS_EN = {"Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"};
    private static final String[] DAYS_TA = {"ஞாயிற்றுக்கிழமை", "திங்கட்கிழமை", "செவ்வாய்க்கிழமை", "புதன்கிழமை",
            "வியாழக்கிழமை", "வெள்ளிக்கிழமை", "சனிக்கிழமை"};
    private static final String[] MONTHS_EN = {"January", "February", "March", "April", "May", "June", "July",
            "August", "September", "October", "November", "December"};

    /** "3:15 PM", "9 AM" / "மதியம் 3:15", "காலை 9 மணி". */
    static String clock(int hour, int minute, boolean tamil) {
        int h12 = hour % 12 == 0 ? 12 : hour % 12;
        String hm = minute == 0 ? String.valueOf(h12) : h12 + ":" + (minute < 10 ? "0" : "") + minute;
        if (!tamil) return hm + (hour < 12 ? " AM" : " PM");
        String period;
        if (hour >= 5 && hour < 12) period = "காலை";
        else if (hour >= 12 && hour < 16) period = "மதியம்";
        else if (hour >= 16 && hour < 19) period = "மாலை";
        else if (hour >= 19) period = "இரவு";
        else period = "அதிகாலை";
        return period + " " + hm + (minute == 0 ? " மணி" : "");
    }

    static String clock(long millis, TimeZone tz, boolean tamil) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(millis);
        return clock(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), tamil);
    }

    /** Whole days between the calendar dates of {@code then} and {@code now} (0 = same day). */
    static int daysAgo(long then, long now, TimeZone tz) {
        return (int) ((startOfDay(now, tz) - startOfDay(then, tz) + 3_600_000L) / 86_400_000L);
    }

    static long startOfDay(long millis, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(millis);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    /** "today at 3:15 PM", "yesterday at 9 AM", "on Monday at 6 PM", "on 12 October at 8 AM". */
    static String when(long then, long now, TimeZone tz, boolean tamil) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(then);
        String clock = clock(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), tamil);
        int days = daysAgo(then, now, tz);
        int dow = c.get(Calendar.DAY_OF_WEEK) - 1;
        if (tamil) {
            String day;
            if (days == 0) day = "இன்று";
            else if (days == 1) day = "நேற்று";
            else if (days < 7) day = DAYS_TA[dow];
            else day = c.get(Calendar.DAY_OF_MONTH) + "/" + (c.get(Calendar.MONTH) + 1);
            return day + " " + clock;
        }
        String day;
        if (days == 0) day = "today";
        else if (days == 1) day = "yesterday";
        else if (days < 7) day = "on " + DAYS_EN[dow];
        else day = "on " + c.get(Calendar.DAY_OF_MONTH) + " " + MONTHS_EN[c.get(Calendar.MONTH)];
        return day + " at " + clock;
    }

    /** "4 minutes", "45 seconds", "1 hour 5 minutes". */
    static String duration(long seconds, boolean tamil) {
        if (seconds < 60) return seconds + (tamil ? " வினாடி" : seconds == 1 ? " second" : " seconds");
        long minutes = (seconds + 30) / 60;
        long h = minutes / 60, m = minutes % 60;
        StringBuilder sb = new StringBuilder();
        if (h > 0) sb.append(h).append(tamil ? " மணி நேரம்" : h == 1 ? " hour" : " hours");
        if (m > 0) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(m).append(tamil ? " நிமிடம்" : m == 1 ? " minute" : " minutes");
        }
        return sb.toString();
    }

    /** "twice", "3 times" / "2 முறை". */
    static String times(int n, boolean tamil) {
        if (tamil) return n + " முறை";
        if (n == 1) return "once";
        if (n == 2) return "twice";
        return n + " times";
    }

    /** "A", "A and B", "A, B and C". */
    static String join(java.util.List<String> parts, boolean tamil) {
        if (parts.isEmpty()) return "";
        if (parts.size() == 1) return parts.get(0);
        String last = parts.get(parts.size() - 1);
        String head = String.join(", ", parts.subList(0, parts.size() - 1));
        return head + (tamil ? " மற்றும் " : " and ") + last;
    }
}
