package com.example.voiceassistant.features.widget;

import java.util.Calendar;
import java.util.TimeZone;

/** The widget's words in English and Tamil: "Saturday, 31 October", "Tomorrow 8 AM", "3 of 8 glasses". */
final class WidgetText {
    private static final String[] DAYS = {"Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"};
    private static final String[] DAYS_TA = {"ஞாயிறு", "திங்கள்", "செவ்வாய்", "புதன்", "வியாழன்", "வெள்ளி", "சனி"};
    private static final String[] MONTHS = {"January", "February", "March", "April", "May", "June", "July", "August",
            "September", "October", "November", "December"};
    private static final String[] MONTHS_TA = {"ஜனவரி", "பிப்ரவரி", "மார்ச்", "ஏப்ரல்", "மே", "ஜூன்", "ஜூலை", "ஆகஸ்ட்",
            "செப்டம்பர்", "அக்டோபர்", "நவம்பர்", "டிசம்பர்"};

    private WidgetText() {}

    /** "Saturday, 31 October" / "சனி, 31 அக்டோபர்". */
    static String date(long now, TimeZone tz, boolean tamil) {
        Calendar c = cal(now, tz);
        int dow = c.get(Calendar.DAY_OF_WEEK) - 1;
        int month = c.get(Calendar.MONTH);
        return (tamil ? DAYS_TA[dow] : DAYS[dow]) + ", " + c.get(Calendar.DAY_OF_MONTH) + " " + (tamil ? MONTHS_TA[month] : MONTHS[month]);
    }

    /** "Today 5:30 PM", "Tomorrow 8 AM", "Mon 9 AM" (this week), "5 Nov 9 AM"; Tamil: "இன்று மாலை 5:30". */
    static String when(long at, long now, TimeZone tz, boolean tamil) {
        long days = WidgetModel.epochDay(at, tz) - WidgetModel.epochDay(now, tz);
        Calendar c = cal(at, tz);
        String day;
        if (days <= 0) {
            day = tamil ? "இன்று" : "Today";
        } else if (days == 1) {
            day = tamil ? "நாளை" : "Tomorrow";
        } else if (days < 7) {
            int dow = c.get(Calendar.DAY_OF_WEEK) - 1;
            day = tamil ? DAYS_TA[dow] : DAYS[dow].substring(0, 3);
        } else {
            int month = c.get(Calendar.MONTH);
            day = c.get(Calendar.DAY_OF_MONTH) + " " + (tamil ? MONTHS_TA[month] : MONTHS[month].substring(0, 3));
        }
        return day + " " + time(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), tamil);
    }

    /** "5:30 PM", "8 AM"; Tamil puts the part of the day first: "மாலை 5:30", "காலை 8". */
    static String time(int hour, int minute, boolean tamil) {
        int h12 = hour % 12 == 0 ? 12 : hour % 12;
        String clock = minute == 0 ? String.valueOf(h12) : h12 + ":" + (minute < 10 ? "0" : "") + minute;
        if (!tamil) return clock + (hour < 12 ? " AM" : " PM");
        String part = hour < 4 ? "இரவு" : hour < 12 ? "காலை" : hour < 16 ? "மதியம்" : hour < 19 ? "மாலை" : "இரவு";
        return part + " " + clock;
    }

    /** " · 2 more" (others the same day; empty for none). */
    static String more(int others, boolean tamil) {
        if (others <= 0) return "";
        return tamil ? " · இன்னும் " + others : " · " + others + " more";
    }

    /** "💧 3 of 8 glasses", "💧 8 glasses · goal reached!". */
    static String water(int glasses, int goal, boolean tamil) {
        if (glasses >= goal) {
            return tamil ? "💧 " + glasses + " குவளை · இலக்கு எட்டியது!" : "💧 " + glasses + " glasses · goal reached!";
        }
        return tamil ? "💧 " + glasses + " / " + goal + " குவளை தண்ணீர்" : "💧 " + glasses + " of " + goal + " glasses";
    }

    static String talk(boolean tamil) {
        return tamil ? "பேசு" : "Talk";
    }

    static String capitalise(String s) {
        if (s == null || s.isEmpty()) return "";
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static Calendar cal(long millis, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(millis);
        return c;
    }
}
