package com.example.voiceassistant.features.timetools;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Dates, clock times and durations worded for text-to-speech, in English and Tamil. */
public final class SpokenDates {
    private SpokenDates() {}

    static final String[] MONTHS_EN = {"January", "February", "March", "April", "May", "June", "July",
            "August", "September", "October", "November", "December"};
    static final String[] MONTHS_TA = {"ஜனவரி", "பிப்ரவரி", "மார்ச்", "ஏப்ரல்", "மே", "ஜூன்", "ஜூலை",
            "ஆகஸ்ட்", "செப்டம்பர்", "அக்டோபர்", "நவம்பர்", "டிசம்பர்"};
    static final String[] DAYS_EN = {"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"};
    static final String[] DAYS_TA = {"திங்கட்கிழமை", "செவ்வாய்க்கிழமை", "புதன்கிழமை", "வியாழக்கிழமை",
            "வெள்ளிக்கிழமை", "சனிக்கிழமை", "ஞாயிற்றுக்கிழமை"};

    public static String dayEn(DayOfWeek d) {
        return DAYS_EN[d.getValue() - 1];
    }

    public static String dayTa(DayOfWeek d) {
        return DAYS_TA[d.getValue() - 1];
    }

    /** "Sunday, 15 August 2027". */
    public static String dateEn(LocalDate d) {
        return dayEn(d.getDayOfWeek()) + ", " + d.getDayOfMonth() + " " + MONTHS_EN[d.getMonthValue() - 1]
                + " " + d.getYear();
    }

    /** "2027 ஆகஸ்ட் 15, ஞாயிற்றுக்கிழமை". */
    public static String dateTa(LocalDate d) {
        return d.getYear() + " " + MONTHS_TA[d.getMonthValue() - 1] + " " + d.getDayOfMonth() + ", "
                + dayTa(d.getDayOfWeek());
    }

    /** "4:05 PM". */
    public static String clockEn(LocalTime t) {
        int h = t.getHour() % 12 == 0 ? 12 : t.getHour() % 12;
        return String.format(Locale.ROOT, "%d:%02d %s", h, t.getMinute(), t.getHour() < 12 ? "AM" : "PM");
    }

    /** "மாலை 4:05" - Tamil names the part of the day instead of AM/PM. */
    public static String clockTa(LocalTime t) {
        int hour = t.getHour();
        String part;
        if (hour < 4) part = "இரவு";
        else if (hour < 6) part = "அதிகாலை";
        else if (hour < 12) part = "காலை";
        else if (hour < 15) part = "மதியம்";
        else if (hour < 19) part = "மாலை";
        else part = "இரவு";
        int h = hour % 12 == 0 ? 12 : hour % 12;
        return String.format(Locale.ROOT, "%s %d:%02d", part, h, t.getMinute());
    }

    /** "1 hour, 5 minutes and 3 seconds"; zero parts are skipped. */
    public static String durationEn(long totalSeconds) {
        long s = Math.max(0, totalSeconds);
        long h = s / 3600, m = (s % 3600) / 60, sec = s % 60;
        List<String> parts = new ArrayList<>();
        if (h > 0) parts.add(plural(h, "hour"));
        if (m > 0) parts.add(plural(m, "minute"));
        if (sec > 0 || parts.isEmpty()) parts.add(plural(sec, "second"));
        return joinEn(parts);
    }

    public static String durationTa(long totalSeconds) {
        long s = Math.max(0, totalSeconds);
        long h = s / 3600, m = (s % 3600) / 60, sec = s % 60;
        List<String> parts = new ArrayList<>();
        if (h > 0) parts.add(h + " மணி நேரம்");
        if (m > 0) parts.add(m + " நிமிடம்");
        if (sec > 0 || parts.isEmpty()) parts.add(sec + " வினாடி");
        return String.join(" ", parts);
    }

    /** Hours and minutes only ("5 hours 30 minutes"), for time-zone differences. */
    public static String hoursMinutesEn(int totalMinutes) {
        int a = Math.abs(totalMinutes);
        List<String> parts = new ArrayList<>();
        if (a / 60 > 0) parts.add(plural(a / 60, "hour"));
        if (a % 60 > 0) parts.add(plural(a % 60, "minute"));
        return parts.isEmpty() ? "0 minutes" : String.join(" ", parts);
    }

    public static String hoursMinutesTa(int totalMinutes) {
        int a = Math.abs(totalMinutes);
        List<String> parts = new ArrayList<>();
        if (a / 60 > 0) parts.add(a / 60 + " மணி நேரம்");
        if (a % 60 > 0) parts.add(a % 60 + " நிமிடம்");
        return parts.isEmpty() ? "0 நிமிடம்" : String.join(" ", parts);
    }

    public static String plural(long n, String unit) {
        return n + " " + unit + (n == 1 ? "" : "s");
    }

    static String joinEn(List<String> parts) {
        if (parts.size() == 1) return parts.get(0);
        return String.join(", ", parts.subList(0, parts.size() - 1)) + " and " + parts.get(parts.size() - 1);
    }
}
