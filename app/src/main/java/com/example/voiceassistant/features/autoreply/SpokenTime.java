package com.example.voiceassistant.features.autoreply;

import java.util.Calendar;
import java.util.TimeZone;

/** Spoken times for things ahead: "4 PM", "today at 6 PM", "tomorrow at 9 AM", "on Friday at 10 AM" (and Tamil). */
public final class SpokenTime {
    private SpokenTime() {}

    private static final String[] DAYS_EN = {"Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"};
    private static final String[] DAYS_TA = {"ஞாயிற்றுக்கிழமை", "திங்கட்கிழமை", "செவ்வாய்க்கிழமை", "புதன்கிழமை",
            "வியாழக்கிழமை", "வெள்ளிக்கிழமை", "சனிக்கிழமை"};
    private static final String[] MONTHS_EN = {"January", "February", "March", "April", "May", "June", "July",
            "August", "September", "October", "November", "December"};

    /** "3:15 PM", "9 AM" / "மதியம் 3:15", "காலை 9 மணி". */
    public static String clock(int hour, int minute, boolean tamil) {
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

    public static String clock(long millis, TimeZone tz, boolean tamil) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(millis);
        return clock(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), tamil);
    }

    /** Whole calendar days from {@code now} to {@code then} (0 = same day). */
    static int daysAhead(long then, long now, TimeZone tz) {
        return (int) Math.floorDiv(startOfDay(then, tz) - startOfDay(now, tz) + 3_600_000L, 86_400_000L);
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

    /** "today at 6 PM", "tomorrow at 9 AM", "on Friday at 10 AM", "on 18 December at 9 AM". */
    public static String when(long then, long now, TimeZone tz, boolean tamil) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(then);
        String clock = clock(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), tamil);
        int days = daysAhead(then, now, tz);
        int dow = c.get(Calendar.DAY_OF_WEEK) - 1;
        if (tamil) {
            String day;
            if (days == 0) day = "இன்று";
            else if (days == 1) day = "நாளை";
            else if (days > 1 && days < 7) day = DAYS_TA[dow];
            else day = c.get(Calendar.DAY_OF_MONTH) + "/" + (c.get(Calendar.MONTH) + 1);
            return day + " " + clock;
        }
        String day;
        if (days == 0) day = "today";
        else if (days == 1) day = "tomorrow";
        else if (days > 1 && days < 7) day = "on " + DAYS_EN[dow];
        else day = "on " + c.get(Calendar.DAY_OF_MONTH) + " " + MONTHS_EN[c.get(Calendar.MONTH)];
        return day + " at " + clock;
    }
}
