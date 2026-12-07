package com.example.voiceassistant.features.wishes;

import com.example.voiceassistant.features.briefing.ContactDates;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Birthdays and anniversaries from two places (contact events and calendar events such as Google's
 * "Ravi Kumar's birthday"), merged without repeats, and the spoken lists. Pure Java.
 */
public final class Celebrations {
    private Celebrations() {}

    private static final Pattern[] BIRTHDAY_TITLES = {
            Pattern.compile("^(.+?)(?:'s|’s|s'|’)\\s+(?:birthday|bday|b'day)(?:\\s*[!🎂🎉]*)?$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("^(?:happy\\s+)?(?:birthday|bday)\\s*(?:[:\\-–—]|of|for)\\s*(.+?)$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("^happy\\s+birthday,?\\s+(.+?)[!.]*$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("^(.+?)\\s+(?:birthday|bday)$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("^(.+?)\\s*(?:அவர்களின்\\s+|வின்\\s+|ன்\\s+)?பிறந்த\\s?நாள்$")};
    private static final Pattern[] ANNIVERSARY_TITLES = {
            Pattern.compile("^(.+?)(?:'s|’s|s'|’)\\s+(?:wedding\\s+)?anniversary$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("^(?:happy\\s+)?(?:wedding\\s+)?anniversary\\s*(?:[:\\-–—]|of|for)\\s*(.+?)$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("^(.+?)\\s+(?:wedding\\s+)?anniversary$", Pattern.CASE_INSENSITIVE)};
    private static final Set<String> NOT_PEOPLE = new HashSet<>(java.util.Arrays.asList(
            "my", "your", "our", "the", "a", "happy", "company", "office", "work", "school", "college", "wedding", "work anniversary"));

    /** {name, "b" | "a"} for a calendar title that names someone's birthday/anniversary, else null. */
    public static String[] fromCalendarTitle(String title) {
        if (title == null) return null;
        String t = title.trim().replaceAll("[🎂🎉🎈🥳💐]", "").trim();
        for (Pattern p : BIRTHDAY_TITLES) {
            String name = person(p.matcher(t));
            if (name != null) return new String[]{name, "b"};
        }
        for (Pattern p : ANNIVERSARY_TITLES) {
            String name = person(p.matcher(t));
            if (name != null) return new String[]{name, "a"};
        }
        return null;
    }

    private static String person(Matcher m) {
        if (!m.matches()) return null;
        String name = m.group(1).trim().replaceAll("[!.:,]+$", "").trim();
        String lower = name.toLowerCase(Locale.ROOT);
        if (name.isEmpty() || NOT_PEOPLE.contains(lower) || lower.startsWith("my ") || name.split("\\s+").length > 4) return null;
        return name;
    }

    /** Contact entries first, then calendar entries for people not already there (same name and kind). */
    public static List<ContactDates.Entry> merge(List<ContactDates.Entry> contacts, List<ContactDates.Entry> calendar) {
        List<ContactDates.Entry> out = new ArrayList<>(contacts);
        Set<String> seen = new HashSet<>();
        for (ContactDates.Entry e : contacts) seen.add(key(e));
        for (ContactDates.Entry e : calendar) if (seen.add(key(e))) out.add(e);
        return out;
    }

    private static String key(ContactDates.Entry e) {
        return e.name.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ") + "|" + e.kind + "|" + e.month + "-" + e.day;
    }

    // ------------------------------------------------------------------ spoken lists

    /** "Birthdays this week: Ravi Kumar today, turning 30; Priya on Friday, 13 November." No "sir". */
    public static String listReply(List<ContactDates.Upcoming> list, int kind, String range, boolean tamil, int max) {
        boolean anniv = kind == ContactDates.ANNIVERSARY;
        String label = rangeLabel(range, tamil);
        if (list.isEmpty()) {
            return tamil ? label + " யாருக்கும் " + (anniv ? "திருமண நாள்" : "பிறந்தநாள்") + " இல்லை."
                    : "No " + (anniv ? "anniversaries" : "birthdays") + " " + label + ".";
        }
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < Math.min(max, list.size()); i++) {
            ContactDates.Upcoming u = list.get(i);
            String when = ContactDates.when(u, tamil);
            if (tamil) {
                parts.add(u.entry.name + " - " + when + (u.years > 0 ? " (" + u.years + (anniv ? " ஆண்டுகள்)" : " வயது)") : ""));
            } else {
                parts.add(u.entry.name + " " + when + (u.years > 0 ? (anniv ? ", " + u.years + " years" : ", turning " + u.years) : ""));
            }
        }
        int more = list.size() - parts.size();
        if (tamil) {
            return label + " " + (anniv ? "திருமண நாட்கள்: " : "பிறந்தநாட்கள்: ") + String.join("; ", parts) + "."
                    + (more > 0 ? " மேலும் " + more + " பேர்." : "");
        }
        return (anniv ? "Anniversaries " : "Birthdays ") + label + ": " + String.join("; ", parts)
                + (more > 0 ? "; and " + more + " more" : "") + ".";
    }

    /** The morning line: "It's Ravi's birthday today, and Priya and Karthik's anniversary." */
    public static String todayLine(List<ContactDates.Upcoming> today, boolean tamil) {
        List<String> b = new ArrayList<>();
        List<String> a = new ArrayList<>();
        for (ContactDates.Upcoming u : today) (u.entry.kind == ContactDates.ANNIVERSARY ? a : b).add(ContactDates.firstName(u.entry.name));
        if (b.isEmpty() && a.isEmpty()) return "";
        if (tamil) {
            List<String> s = new ArrayList<>();
            if (!b.isEmpty()) s.add("இன்று " + join(b, true) + " பிறந்தநாள்");
            if (!a.isEmpty()) s.add((b.isEmpty() ? "இன்று " : "") + join(a, true) + " திருமண நாள்");
            return String.join(", ", s) + ".";
        }
        StringBuilder sb = new StringBuilder();
        if (!b.isEmpty()) sb.append("It's ").append(possessive(join(b, false))).append(" birthday today");
        if (!a.isEmpty()) {
            sb.append(b.isEmpty() ? "It's " : ", and ").append(possessive(join(a, false))).append(" anniversary")
                    .append(b.isEmpty() ? " today" : "");
        }
        return sb.append(".").toString();
    }

    static String possessive(String names) {
        return names.endsWith("s") ? names + "'" : names + "'s";
    }

    static String join(List<String> names, boolean tamil) {
        if (names.size() == 1) return names.get(0);
        String and = tamil ? " மற்றும் " : " and ";
        return String.join(", ", names.subList(0, names.size() - 1)) + and + names.get(names.size() - 1);
    }

    public static String rangeLabel(String range, boolean tamil) {
        String r = range == null ? "coming up" : range;
        if (!tamil) return r;
        switch (r) {
            case "today": return "இன்று";
            case "tomorrow": return "நாளை";
            case "this week": return "இந்த வாரம்";
            case "next week": return "அடுத்த வாரம்";
            case "this month": return "இந்த மாதம்";
            case "next month": return "அடுத்த மாதம்";
            default: return "வரும் நாட்களில்";
        }
    }
}
