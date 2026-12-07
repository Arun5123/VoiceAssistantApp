package com.example.voiceassistant.features.subscriptions;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Spoken dates for the money answers: "4 November" / "நவம்பர் 4", and "on Friday" when the day is
 * within the coming week. Pure Java; shared by subscriptions, split bills and bill checks.
 */
public final class Dates {
    private Dates() {}

    private static final String[] MONTHS = {"January", "February", "March", "April", "May", "June", "July",
            "August", "September", "October", "November", "December"};
    private static final String[] MONTHS_TA = {"ஜனவரி", "பிப்ரவரி", "மார்ச்", "ஏப்ரல்", "மே", "ஜூன்", "ஜூலை",
            "ஆகஸ்ட்", "செப்டம்பர்", "அக்டோபர்", "நவம்பர்", "டிசம்பர்"};
    private static final String[] DAYS = {"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"};
    private static final String[] DAYS_TA = {"திங்கள்", "செவ்வாய்", "புதன்", "வியாழன்", "வெள்ளி", "சனி", "ஞாயிறு"};

    /** "4 November" (or "4 November 2025" when not this year) / "நவம்பர் 4". */
    public static String day(LocalDate d, LocalDate today, boolean tamil) {
        int m = d.getMonthValue() - 1;
        String year = d.getYear() == today.getYear() ? "" : " " + d.getYear();
        return tamil ? MONTHS_TA[m] + " " + d.getDayOfMonth() + year : d.getDayOfMonth() + " " + MONTHS[m] + year;
    }

    /** A coming day: "today", "tomorrow", "on Friday" (within 6 days), else "on 14 November". */
    public static String when(LocalDate d, LocalDate today, boolean tamil) {
        long n = ChronoUnit.DAYS.between(today, d);
        if (n == 0) return tamil ? "இன்று" : "today";
        if (n == 1) return tamil ? "நாளை" : "tomorrow";
        int w = d.getDayOfWeek().getValue() - 1;
        if (n > 1 && n <= 6) return tamil ? DAYS_TA[w] + " அன்று" : "on " + DAYS[w];
        return tamil ? day(d, today, true) + " அன்று" : "on " + day(d, today, false);
    }

    /** Weekday name only. */
    public static String weekday(LocalDate d, boolean tamil) {
        int w = d.getDayOfWeek().getValue() - 1;
        return tamil ? DAYS_TA[w] : DAYS[w];
    }
}
