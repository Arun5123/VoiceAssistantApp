package com.example.voiceassistant.features.tamil;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Builds the spoken replies (English or Tamil) for the Tamil-culture features. Pure Java. */
public final class TamilText {
    private TamilText() {}

    private static final String[] DAYS_TA = {"திங்கள்", "செவ்வாய்", "புதன்", "வியாழன்", "வெள்ளி", "சனி", "ஞாயிறு"};
    private static final String[] MONTHS_TA = {"ஜனவரி", "பிப்ரவரி", "மார்ச்", "ஏப்ரல்", "மே", "ஜூன்", "ஜூலை",
            "ஆகஸ்ட்", "செப்டம்பர்", "அக்டோபர்", "நவம்பர்", "டிசம்பர்"};

    /** "6:02 AM" or, in Tamil, "காலை 6:02". */
    public static String time(long millis, ZoneId zone, boolean tamil) {
        ZonedDateTime z = Instant.ofEpochMilli(millis).atZone(zone);
        // Round to the nearest minute so 10:35:40 reads 10:36, like printed almanacs.
        if (z.getSecond() >= 30) z = z.plusMinutes(1);
        int h = z.getHour(), m = z.getMinute();
        int h12 = h % 12 == 0 ? 12 : h % 12;
        String hm = h12 + ":" + (m < 10 ? "0" : "") + m;
        if (!tamil) return hm + (h < 12 ? " AM" : " PM");
        String part = h < 4 ? "இரவு" : h < 12 ? "காலை" : h < 15 ? "மதியம்" : h < 19 ? "மாலை" : "இரவு";
        return part + " " + hm;
    }

    public static String range(long start, long end, ZoneId zone, boolean tamil) {
        return tamil ? time(start, zone, true) + " முதல் " + time(end, zone, true) + " வரை"
                : time(start, zone, false) + " to " + time(end, zone, false);
    }

    /** "today", "tomorrow", "yesterday", "the day after tomorrow" or "on Friday". */
    public static String dayLabel(int offset, LocalDate date, boolean tamil) {
        switch (offset) {
            case 0: return tamil ? "இன்று" : "today";
            case 1: return tamil ? "நாளை" : "tomorrow";
            case -1: return tamil ? "நேற்று" : "yesterday";
            case 2: return tamil ? "நாளை மறுநாள்" : "the day after tomorrow";
            default:
                return tamil ? DAYS_TA[date.getDayOfWeek().getValue() - 1] + "க்கிழமை"
                        : "on " + date.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.ENGLISH);
        }
    }

    public static String weekday(DayOfWeek d, boolean tamil) {
        return tamil ? DAYS_TA[d.getValue() - 1] + "க்கிழமை" : d.getDisplayName(TextStyle.FULL, Locale.ENGLISH);
    }

    public static String date(LocalDate d, boolean tamil) {
        return tamil ? MONTHS_TA[d.getMonthValue() - 1] + " " + d.getDayOfMonth()
                : d.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + d.getDayOfMonth();
    }

    public static String dateWithDay(LocalDate d, boolean tamil) {
        return tamil ? date(d, true) + ", " + weekday(d.getDayOfWeek(), true)
                : weekday(d.getDayOfWeek(), false) + ", " + date(d, false);
    }

    public static String periodName(Panchang.Kind k, boolean tamil) {
        switch (k) {
            case RAHU: return tamil ? "ராகு காலம்" : "Rahu kalam";
            case YAMA: return tamil ? "எமகண்டம்" : "Yamagandam";
            case KULIGAI: return tamil ? "குளிகை" : "Kuligai";
            default: return tamil ? "அபிஜித் முகூர்த்தம்" : "Abhijit muhurtham";
        }
    }

    /** " in Madurai" / " மதுரையில்" style suffix when the user named a place. */
    private static String where(String place, boolean tamil) {
        if (place == null || place.isEmpty()) return "";
        return tamil ? " (" + place + ")" : " in " + place;
    }

    /** "Today's Rahu kalam is from 10:36 AM to 12:03 PM." */
    public static String periodReply(Panchang.Window w, Panchang.Kind kind, int offset, LocalDate date, String place,
                                     ZoneId zone, boolean tamil) {
        String day = dayLabel(offset, date, tamil);
        if (w == null) {
            return tamil ? (offset >= 0 && offset <= 2 ? day + " " : "") + "புதன்கிழமை என்பதால் அபிஜித் முகூர்த்தம் கணக்கில் கொள்ளப்படுவதில்லை. "
                    + "ராகு காலம், எமகண்டம் இல்லாத நேரத்தைத் தேர்ந்தெடுங்கள்."
                    : "Abhijit muhurtham isn't observed on Wednesdays, so " + day
                    + " pick a time outside Rahu kalam and Yamagandam.";
        }
        if (tamil) {
            return day + where(place, true) + " " + periodName(kind, true) + " " + range(w.start, w.end, zone, true) + ".";
        }
        String lead = offset == 0 ? "Today's " + periodName(kind, false)
                : offset == 1 ? "Tomorrow's " + periodName(kind, false)
                : capitalize(day) + ", " + periodName(kind, false);
        return lead + where(place, false) + " is from " + range(w.start, w.end, zone, false) + ".";
    }

    /** All three inauspicious periods in one sentence. */
    public static String allBadReply(Panchang.Window rahu, Panchang.Window yama, Panchang.Window kuligai, int offset,
                                     LocalDate date, String place, ZoneId zone, boolean tamil) {
        String day = dayLabel(offset, date, tamil);
        if (tamil) {
            return day + where(place, true) + " ராகு காலம் " + range(rahu.start, rahu.end, zone, true)
                    + ", எமகண்டம் " + range(yama.start, yama.end, zone, true)
                    + ", குளிகை " + range(kuligai.start, kuligai.end, zone, true) + ".";
        }
        return capitalize(day) + where(place, false) + ", Rahu kalam is " + range(rahu.start, rahu.end, zone, false)
                + ", Yamagandam is " + range(yama.start, yama.end, zone, false)
                + ", and Kuligai is " + range(kuligai.start, kuligai.end, zone, false) + ".";
    }

    /**
     * Answer to "is it Rahu kalam now". {@code tomorrowWindow} is used once today's daytime is over.
     */
    public static String nowReply(Panchang.Kind kind, Panchang.Window today, Panchang.Window tomorrow, long now,
                                  ZoneId zone, boolean tamil) {
        String name = periodName(kind, tamil);
        if (today != null && today.contains(now)) {
            long mins = Math.max(1, Math.round((today.end - now) / 60_000.0));
            return tamil ? "ஆம், இப்போது " + name + " நடக்கிறது. " + time(today.end, zone, true)
                    + " வரை, இன்னும் " + mins + " நிமிடங்கள்."
                    : "Yes, it's " + name + " right now, until " + time(today.end, zone, false)
                    + ". That's " + mins + " more minute" + (mins == 1 ? "" : "s") + ".";
        }
        if (today != null && now < today.start) {
            long mins = Math.round((today.start - now) / 60_000.0);
            String in = durationText(mins, tamil);
            return tamil ? "இல்லை. இன்றைய " + name + " " + range(today.start, today.end, zone, true)
                    + ", இன்னும் " + in + " கழித்துத் தொடங்கும்."
                    : "No. Today's " + name + " is from " + range(today.start, today.end, zone, false)
                    + ", starting in " + in + ".";
        }
        if (tomorrow == null) {
            return tamil ? "இல்லை, இப்போது " + name + " இல்லை." : "No, it isn't " + name + " now.";
        }
        return tamil ? "இல்லை, இன்றைய " + name + " முடிந்துவிட்டது. நாளை " + range(tomorrow.start, tomorrow.end, zone, true) + "."
                : "No, today's " + name + " is over. Tomorrow it's from " + range(tomorrow.start, tomorrow.end, zone, false) + ".";
    }

    /** Whether now is a good time: inside Abhijit, or outside all three bad periods. */
    public static String goodTimeNowReply(List<Panchang.Window> bad, Panchang.Window abhijit, long now, long sunset,
                                          ZoneId zone, boolean tamil) {
        for (Panchang.Window w : bad) {
            if (w.contains(now)) {
                return tamil ? "இப்போது " + periodName(w.kind, true) + ", " + time(w.end, zone, true)
                        + " வரை. அதன் பிறகு தொடங்குவது நல்லது."
                        : "It's " + periodName(w.kind, false) + " right now, until " + time(w.end, zone, false)
                        + ". Better to start after that.";
            }
        }
        if (abhijit != null && abhijit.contains(now)) {
            return tamil ? "ஆம், இப்போது அபிஜித் முகூர்த்தம், " + time(abhijit.end, zone, true) + " வரை. நல்ல நேரம்!"
                    : "Yes, it's Abhijit muhurtham now, until " + time(abhijit.end, zone, false) + ". A good time!";
        }
        if (now > sunset) {
            return tamil ? "பகல் நேரம் முடிந்துவிட்டது; ராகு காலம், எமகண்டம் எதுவும் இப்போது இல்லை."
                    : "The daytime periods are over; there's no Rahu kalam or Yamagandam now.";
        }
        return tamil ? "ஆம், இப்போது ராகு காலமோ எமகண்டமோ குளிகையோ இல்லை."
                : "Yes, it isn't Rahu kalam, Yamagandam or Kuligai right now.";
    }

    static String durationText(long mins, boolean tamil) {
        if (mins < 60) return tamil ? mins + " நிமிடம்" : mins + " minute" + (mins == 1 ? "" : "s");
        long h = mins / 60, m = mins % 60;
        if (tamil) return h + " மணி" + (m > 0 ? " " + m + " நிமிடம்" : "");
        return h + " hour" + (h == 1 ? "" : "s") + (m > 0 ? " " + m + " minute" + (m == 1 ? "" : "s") : "");
    }

    public static String sunReply(TamilCommands.Sun which, SolarCalc.SunTimes s, int offset, LocalDate date,
                                  String place, ZoneId zone, boolean tamil) {
        String day = dayLabel(offset, date, tamil);
        if (s.sunrise == null || s.sunset == null) {
            return tamil ? "அந்த இடத்தில் " + day + " சூரியன் உதிக்கவோ மறையவோ இல்லை."
                    : "The sun doesn't rise or set there " + day + ".";
        }
        String rise = time(s.sunrise, zone, tamil), set = time(s.sunset, zone, tamil);
        if (tamil) {
            String w = day + where(place, true);
            switch (which) {
                case SUNRISE: return w + " சூரிய உதயம் " + rise + ".";
                case SUNSET: return w + " சூரிய அஸ்தமனம் " + set + ".";
                default: return w + " சூரிய உதயம் " + rise + ", அஸ்தமனம் " + set + ".";
            }
        }
        String w = where(place, false);
        String when = offset == 0 ? "today" : day;
        switch (which) {
            case SUNRISE: return "Sunrise" + w + " is at " + rise + " " + when + ".";
            case SUNSET: return "Sunset" + w + " is at " + set + " " + when + ".";
            default: return capitalize(when) + w + ", sunrise is at " + rise + " and sunset at " + set + ".";
        }
    }

    public static String tamilDateReply(TamilCalendar.TamilDate d, int offset, LocalDate date, boolean monthOnly,
                                        boolean tamil) {
        String day = dayLabel(offset, date, tamil);
        String approx = d.approximate ? (tamil ? " (தோராயமாக; மாதப் பிறப்பு அருகில் இருப்பதால் ஒரு நாள் மாறலாம்)"
                : " That's approximate, because the month changes around now; check the almanac.") : "";
        if (monthOnly) {
            return tamil ? "இது " + d.monthTamil() + " மாதம், இன்று " + d.monthTamil() + " " + d.day + "." + approx
                    : "It's the Tamil month of " + d.monthEnglish() + ". Today is " + d.monthEnglish() + " " + d.day
                    + "." + (approx.isEmpty() ? "" : " " + approx.trim());
        }
        if (tamil) {
            return day + " " + d.yearTamil() + " ஆண்டு, " + d.monthTamil() + " " + d.day + ". திருவள்ளுவர் ஆண்டு "
                    + d.thiruvalluvarYear + "." + approx;
        }
        String lead = offset == 0 ? "Today is" : offset == 1 ? "Tomorrow is" : offset == -1 ? "Yesterday was"
                : capitalize(day) + " is";
        return lead + " " + d.monthEnglish() + " " + d.day + " in the Tamil calendar, in the year "
                + d.yearEnglish() + ", Thiruvalluvar year " + d.thiruvalluvarYear + "." + (approx.isEmpty() ? "" : approx);
    }

    // ------------------------------------------------------------------ holidays

    public static String holidayOnDayReply(LocalDate date, int offset, boolean tamil) {
        String day = dayLabel(offset, date, tamil);
        if (!TamilHolidays.covers(date.getYear())) return notCovered(tamil);
        List<TamilHolidays.Holiday> list = TamilHolidays.on(date);
        TamilHolidays.Holiday pub = null, bank = null;
        for (TamilHolidays.Holiday h : list) {
            if (h.banksOnly) bank = h;
            else pub = h;
        }
        if (pub != null) {
            return tamil ? "ஆம், " + day + " " + pub.tamil + ", தமிழ்நாடு அரசு பொது விடுமுறை."
                    : "Yes, " + day + " is " + pub.english + ", a Tamil Nadu public holiday.";
        }
        if (bank != null) {
            return tamil ? day + " வங்கிகளுக்கு மட்டும் விடுமுறை (ஆண்டுக் கணக்கு முடிப்பு). அரசு அலுவலகங்கள் இயங்கும்."
                    : capitalize(day) + " is a holiday for banks only, for the annual closing of accounts. Government offices are open.";
        }
        TamilHolidays.Holiday next = TamilHolidays.next(date);
        String nextText = next == null ? "" : tamil
                ? " அடுத்த விடுமுறை " + next.tamil + ", " + dateWithDay(next.date, true) + "."
                : " The next public holiday is " + next.english + " on " + dateWithDay(next.date, false) + ".";
        if (TamilHolidays.weekendClosure(date)) {
            return tamil ? day + " " + weekday(date.getDayOfWeek(), true) + "; தமிழ்நாடு அரசு அலுவலகங்களுக்கு "
                    + "சனி, ஞாயிறு விடுமுறை, ஆனால் இது அறிவிக்கப்பட்ட பொது விடுமுறை அல்ல." + nextText
                    : capitalize(day) + " is a " + weekday(date.getDayOfWeek(), false) + ", so Tamil Nadu government "
                    + "offices are closed, but it isn't a declared public holiday." + nextText;
        }
        return tamil ? "இல்லை, " + day + " பொது விடுமுறை இல்லை." + nextText
                : "No, " + day + " isn't a public holiday." + nextText;
    }

    public static String nextHolidayReply(LocalDate today, boolean tamil) {
        TamilHolidays.Holiday h = TamilHolidays.next(today);
        if (h == null) return notCovered(tamil);
        long days = h.date.toEpochDay() - today.toEpochDay();
        if (tamil) {
            return "அடுத்த பொது விடுமுறை " + h.tamil + ", " + dateWithDay(h.date, true) + ", இன்னும் " + days + " நாட்களில்.";
        }
        return "The next Tamil Nadu public holiday is " + h.english + " on " + dateWithDay(h.date, false)
                + ", " + (days == 1 ? "tomorrow." : "in " + days + " days.");
    }

    public static String namedHolidayReply(String text, LocalDate today, boolean tamil) {
        TamilHolidays.Holiday h = TamilHolidays.named(text, today);
        if (h == null) {
            return tamil ? "அந்த விடுமுறை தமிழ்நாடு அரசுப் பட்டியலில் இல்லை."
                    : "I don't see that one in the Tamil Nadu government holiday list.";
        }
        boolean past = h.date.isBefore(today);
        if (h.date.equals(today)) {
            return tamil ? "இன்றுதான் " + h.tamil + " விடுமுறை!" : "It's today! " + h.english + " is a public holiday today.";
        }
        if (tamil) {
            return h.tamil + " விடுமுறை " + h.date.getYear() + " " + dateWithDay(h.date, true) + (past ? " அன்று இருந்தது." : ".")
                    + (h.banksOnly ? " இது வங்கிகளுக்கு மட்டும்." : "");
        }
        return h.english + (past ? " was" : " is") + " a Tamil Nadu public holiday on " + dateWithDay(h.date, false)
                + " " + h.date.getYear() + "." + (h.banksOnly ? " That one is for banks only." : "");
    }

    public static String monthHolidaysReply(int year, int month, boolean tamil) {
        if (!TamilHolidays.covers(year)) return notCovered(tamil);
        List<TamilHolidays.Holiday> list = TamilHolidays.inMonth(year, month);
        String monthName = tamil ? MONTHS_TA[month - 1] : java.time.Month.of(month).getDisplayName(TextStyle.FULL, Locale.ENGLISH);
        if (list.isEmpty()) {
            return tamil ? year + " " + monthName + " மாதத்தில் பொது விடுமுறை இல்லை."
                    : "There are no Tamil Nadu public holidays in " + monthName + " " + year + ".";
        }
        List<String> parts = new ArrayList<>();
        for (TamilHolidays.Holiday h : list) {
            String name = h.name(tamil) + (h.banksOnly ? (tamil ? " (வங்கிகளுக்கு மட்டும்)" : " (banks only)") : "");
            parts.add(tamil ? date(h.date, true) + " " + name : name + " on " + dateWithDay(h.date, false));
        }
        return tamil ? year + " " + monthName + " மாத விடுமுறைகள்: " + String.join("; ", parts) + "."
                : "Tamil Nadu public holidays in " + monthName + " " + year + ": " + joinAnd(parts) + ".";
    }

    public static String countReply(int year, boolean tamil) {
        if (!TamilHolidays.covers(year)) return notCovered(tamil);
        int n = TamilHolidays.countInYear(year);
        return tamil ? year + "-இல் தமிழ்நாட்டில் " + n + " பொது விடுமுறைகள், அதோடு எல்லா சனி, ஞாயிறும் அரசு அலுவலகங்களுக்கு விடுமுறை."
                : "Tamil Nadu has " + n + " public holidays in " + year + ", and government offices are also closed on all Saturdays and Sundays.";
    }

    static String notCovered(boolean tamil) {
        return tamil ? "என்னிடம் 2026, 2027 ஆண்டுகளுக்கான அரசு விடுமுறைப் பட்டியல் மட்டுமே உள்ளது."
                : "I only have the official Tamil Nadu holiday lists for 2026 and 2027.";
    }

    static String joinAnd(List<String> parts) {
        if (parts.size() <= 1) return parts.isEmpty() ? "" : parts.get(0);
        return String.join(", ", parts.subList(0, parts.size() - 1)) + " and " + parts.get(parts.size() - 1);
    }

    static String capitalize(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
