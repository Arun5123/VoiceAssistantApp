package com.example.voiceassistant.features.briefing;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Birthdays and anniversaries saved in contacts: date parsing, next occurrence and spoken replies. */
public final class ContactDates {
    public static final int BIRTHDAY = 0;
    public static final int ANNIVERSARY = 1;

    /** "--05-14", "1990-05-14", "1990-05-14T00:00:00.000Z" (Google sync), "19900514". */
    private static final Pattern ISO = Pattern.compile("^(\\d{4}|-)-?(\\d{1,2})-(\\d{1,2})(?:[T ].*)?$");
    private static final Pattern COMPACT = Pattern.compile("^(\\d{4})(\\d{2})(\\d{2})$");
    /** "14/05/1990", "14.05.1990" (Indian day-first order unless that is impossible). */
    private static final Pattern SLASHED = Pattern.compile("^(\\d{1,2})[/.](\\d{1,2})(?:[/.](\\d{4}))?$");

    public static final class Entry {
        public final String contactId;
        public final String name;
        public final int kind;
        public final int month;
        public final int day;
        /** 0 when the year isn't saved. */
        public final int year;

        public Entry(String contactId, String name, int kind, int month, int day, int year) {
            this.contactId = contactId;
            this.name = name;
            this.kind = kind;
            this.month = month;
            this.day = day;
            this.year = year;
        }
    }

    /** An entry with its next date. */
    public static final class Upcoming {
        public final Entry entry;
        public final LocalDate date;
        public final int days;
        /** Age / years married on that date, or -1 when the year is unknown. */
        public final int years;

        Upcoming(Entry entry, LocalDate date, int days, int years) {
            this.entry = entry;
            this.date = date;
            this.days = days;
            this.years = years;
        }
    }

    private ContactDates() {}

    /** {year (0 = unknown), month, day}, or null when unreadable. */
    public static int[] parse(String raw) {
        if (raw == null) return null;
        String s = raw.trim();
        int year = 0, month, day;
        Matcher m;
        if ((m = ISO.matcher(s)).matches()) {
            year = m.group(1).equals("-") ? 0 : Integer.parseInt(m.group(1));
            month = Integer.parseInt(m.group(2));
            day = Integer.parseInt(m.group(3));
        } else if ((m = COMPACT.matcher(s)).matches()) {
            year = Integer.parseInt(m.group(1));
            month = Integer.parseInt(m.group(2));
            day = Integer.parseInt(m.group(3));
        } else if ((m = SLASHED.matcher(s)).matches()) {
            int a = Integer.parseInt(m.group(1));
            int b = Integer.parseInt(m.group(2));
            if (b > 12 && a <= 12) {
                month = a;
                day = b;
            } else {
                day = a;
                month = b;
            }
            if (m.group(3) != null) year = Integer.parseInt(m.group(3));
        } else {
            return null;
        }
        // Google Contacts stores "no year" as 1604; treat any implausible year as unknown.
        if (year < 1900) year = 0;
        if (month < 1 || month > 12 || day < 1 || day > 31) return null;
        if (day > LocalDate.of(2000, month, 1).lengthOfMonth()) return null; // 2000 is a leap year
        return new int[]{year, month, day};
    }

    /** Next date on or after today; 29 February falls on the 28th in other years. */
    public static LocalDate nextOccurrence(int month, int day, LocalDate today) {
        LocalDate d = onYear(today.getYear(), month, day);
        if (d.isBefore(today)) d = onYear(today.getYear() + 1, month, day);
        return d;
    }

    private static LocalDate onYear(int year, int month, int day) {
        try {
            return LocalDate.of(year, month, day);
        } catch (DateTimeException e) {
            return LocalDate.of(year, month, 28);
        }
    }

    public static Upcoming upcoming(Entry e, LocalDate today) {
        LocalDate next = nextOccurrence(e.month, e.day, today);
        int days = (int) ChronoUnit.DAYS.between(today, next);
        int years = e.year > 0 && next.getYear() > e.year ? next.getYear() - e.year : -1;
        return new Upcoming(e, next, days, years);
    }

    /** Entries of the kind (or -1 for both) whose next date is fromDay..toDay days away, soonest first. */
    public static List<Upcoming> within(List<Entry> entries, LocalDate today, int fromDay, int toDay, int kind) {
        List<Upcoming> out = new ArrayList<>();
        for (Entry e : entries) {
            if (kind >= 0 && e.kind != kind) continue;
            Upcoming u = upcoming(e, today);
            if (u.days >= fromDay && u.days <= toDay) out.add(u);
        }
        out.sort(Comparator.<Upcoming>comparingInt(u -> u.days).thenComparing(u -> u.entry.name.toLowerCase(Locale.ROOT)));
        return out;
    }

    /** "Ravi" from "Ravi Kumar"; skips initials ("S. Ravi" -> "Ravi"). */
    public static String firstName(String name) {
        if (name == null) return "";
        String[] parts = name.trim().split("\\s+");
        for (String p : parts) {
            String clean = p.replace(".", "");
            if (clean.length() > 2) return p;
        }
        return name.trim();
    }

    public static String wishText(String name, int kind) {
        String first = firstName(name);
        return kind == ANNIVERSARY
                ? "Happy anniversary " + first + "! Wishing you both many more happy years together."
                : "Happy birthday " + first + "! Wishing you a wonderful year ahead.";
    }

    /** "today", "tomorrow", "on Sunday, 1 November" (Tamil: "இன்று", "நாளை", "நவம்பர் 1, ஞாயிற்றுக்கிழமை"). */
    public static String when(Upcoming u, boolean tamil) {
        if (u.days == 0) return tamil ? "இன்று" : "today";
        if (u.days == 1) return tamil ? "நாளை" : "tomorrow";
        String date = BriefingText.dayMonth(u.date, tamil, u.days < 7);
        return tamil ? date : "on " + date;
    }

    private static String years(Upcoming u, boolean tamil) {
        if (u.years <= 0) return "";
        if (u.entry.kind == ANNIVERSARY) return tamil ? " (" + u.years + " ஆண்டுகள்)" : " (" + u.years + " years)";
        return tamil ? " (" + u.years + " வயது)" : ", turning " + u.years;
    }

    /** Reply for "birthdays this week" etc. rangeLabel: "today", "this week", ... (already in the reply language). */
    public static String listReply(List<Upcoming> list, int kind, String rangeLabel, boolean tamil, int max) {
        boolean anniv = kind == ANNIVERSARY;
        if (list.isEmpty()) {
            if (tamil) {
                return rangeLabel + " உங்கள் தொடர்புகளில் யாருக்கும் " + (anniv ? "திருமண நாள்" : "பிறந்தநாள்") + " இல்லை.";
            }
            return "No " + (anniv ? "anniversaries" : "birthdays") + " in your contacts " + rangeLabel + ".";
        }
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < Math.min(max, list.size()); i++) {
            Upcoming u = list.get(i);
            parts.add(tamil ? u.entry.name + " - " + when(u, true) + years(u, true)
                    : u.entry.name + " " + when(u, false) + years(u, false));
        }
        int more = list.size() - parts.size();
        if (tamil) {
            String head = rangeLabel + " " + (anniv ? "திருமண நாட்கள்: " : "பிறந்தநாட்கள்: ");
            return head + String.join("; ", parts) + "." + (more > 0 ? " மேலும் " + more + " பேர்." : "");
        }
        String head = (anniv ? "Anniversaries " : "Birthdays ") + rangeLabel + ": ";
        return head + String.join("; ", parts) + (more > 0 ? "; and " + more + " more" : "") + ".";
    }

    /** "Ravi Kumar's birthday is on Thursday, 14 May, in 196 days, turning 36." */
    public static String personReply(Upcoming u, boolean tamil) {
        boolean anniv = u.entry.kind == ANNIVERSARY;
        String name = u.entry.name;
        if (tamil) {
            String what = anniv ? "திருமண நாள்" : "பிறந்தநாள்";
            if (u.days == 0) return "இன்று தான் " + name + " அவர்களின் " + what + "!" + years(u, true);
            String in = u.days == 1 ? "" : ", இன்னும் " + u.days + " நாட்களில்";
            return name + " அவர்களின் " + what + " " + when(u, true) + in + "." + years(u, true);
        }
        String what = anniv ? "anniversary" : "birthday";
        if (u.days == 0) return "It's " + name + "'s " + what + " today!" + yearsSentence(u);
        String in = u.days == 1 ? "" : ", in " + u.days + " days";
        return name + "'s " + what + " is " + when(u, false) + in + "." + yearsSentence(u);
    }

    private static String yearsSentence(Upcoming u) {
        if (u.years <= 0) return "";
        return u.entry.kind == ANNIVERSARY ? " That's " + u.years + " years together." : " Turning " + u.years + ".";
    }
}
