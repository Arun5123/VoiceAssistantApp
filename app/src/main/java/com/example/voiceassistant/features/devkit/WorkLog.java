package com.example.voiceassistant.features.devkit;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The developer's work log: short entries with an optional duration, stand-up and weekly summaries. Pure Java. */
public final class WorkLog {
    private WorkLog() {}

    public static final class Entry {
        public final long id;
        public final long at;
        public final int minutes;
        public final String text;

        public Entry(long id, long at, int minutes, String text) {
            this.id = id;
            this.at = at;
            this.minutes = Math.max(0, minutes);
            this.text = clean(text);
        }

        public LocalDate day(ZoneId zone) {
            return Instant.ofEpochMilli(at).atZone(zone).toLocalDate();
        }
    }

    static String clean(String s) {
        return s == null ? "" : s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim();
    }

    public static String encode(List<Entry> entries) {
        StringBuilder sb = new StringBuilder();
        for (Entry e : entries) sb.append(e.id).append('\t').append(e.at).append('\t').append(e.minutes).append('\t').append(e.text).append('\n');
        return sb.toString();
    }

    public static List<Entry> decode(String text) {
        List<Entry> out = new ArrayList<>();
        if (text == null) return out;
        for (String line : text.split("\n")) {
            String[] p = line.split("\t", 4);
            if (p.length < 4 || p[3].trim().isEmpty()) continue;
            try {
                out.add(new Entry(Long.parseLong(p[0]), Long.parseLong(p[1]), Integer.parseInt(p[2]), p[3]));
            } catch (NumberFormatException ignored) {
                // skip a damaged line
            }
        }
        return out;
    }

    /** Entries of one day, oldest first. */
    public static List<Entry> forDay(List<Entry> all, LocalDate day, ZoneId zone) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : all) if (e.day(zone).equals(day)) out.add(e);
        return out;
    }

    public static List<Entry> between(List<Entry> all, LocalDate from, LocalDate to, ZoneId zone) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : all) {
            LocalDate d = e.day(zone);
            if (!d.isBefore(from) && !d.isAfter(to)) out.add(e);
        }
        return out;
    }

    /** The working day before {@code today}: Monday looks back to Friday, Sunday and Saturday to Friday too. */
    public static LocalDate previousWorkday(LocalDate today) {
        LocalDate d = today.minusDays(1);
        while (d.getDayOfWeek() == DayOfWeek.SATURDAY || d.getDayOfWeek() == DayOfWeek.SUNDAY) d = d.minusDays(1);
        return d;
    }

    public static LocalDate monday(LocalDate d) {
        return d.minusDays(d.getDayOfWeek().getValue() - 1L);
    }

    static int totalMinutes(List<Entry> es) {
        int t = 0;
        for (Entry e : es) t += e.minutes;
        return t;
    }

    public static Say duration(int minutes) {
        int h = minutes / 60;
        int m = minutes % 60;
        String en = (h > 0 ? h + (h == 1 ? " hour" : " hours") : "") + (h > 0 && m > 0 ? " " : "") + (m > 0 ? m + (m == 1 ? " minute" : " minutes") : "");
        String ta = (h > 0 ? h + " மணி நேரம்" : "") + (h > 0 && m > 0 ? " " : "") + (m > 0 ? m + " நிமிடம்" : "");
        return new Say(en, ta);
    }

    /** "a, b and c". */
    public static String join(List<String> items, boolean tamil) {
        if (items.isEmpty()) return "";
        if (items.size() == 1) return items.get(0);
        String and = tamil ? " மற்றும் " : " and ";
        return String.join(", ", items.subList(0, items.size() - 1)) + and + items.get(items.size() - 1);
    }

    private static List<String> texts(List<Entry> es) {
        List<String> out = new ArrayList<>();
        for (Entry e : es) out.add(e.text);
        return out;
    }

    private static String itemsTail(int shown, int total, boolean tamil) {
        return total > shown ? (tamil ? " மேலும் " + (total - shown) + "." : " and " + (total - shown) + " more.") : "";
    }

    public static Say logged(String text, int minutes) {
        Say d = minutes > 0 ? duration(minutes) : null;
        return new Say("Logged: " + text + (d == null ? "." : ", " + d.en + "."),
                "பதிவு செய்தேன்: " + text + (d == null ? "." : ", " + d.ta + "."));
    }

    /** What was logged on a day, spoken. {@code label} is "yesterday", "today", "Monday"... */
    public static Say dayReport(List<Entry> es, Say label) {
        if (es.isEmpty()) {
            return new Say("Your work log is empty for " + label.en + ". Say log work, then what you did, to add something.",
                    label.ta + " பணிப் பதிவில் எதுவும் இல்லை. சேர்க்க \"log work\" என்று சொல்லி என்ன செய்தீர்கள் என்று கூறுங்கள்.");
        }
        int shown = Math.min(es.size(), 6);
        List<String> t = texts(es.subList(0, shown));
        int mins = totalMinutes(es);
        Say d = duration(mins);
        String en = label.en.substring(0, 1).toUpperCase(Locale.ROOT) + label.en.substring(1) + " you logged " + es.size() + (es.size() == 1 ? " thing: " : " things: ")
                + join(t, false) + "." + itemsTail(shown, es.size(), false) + (mins > 0 ? " That is " + d.en + " in total." : "");
        String ta = label.ta + " " + es.size() + " பதிவுகள்: " + join(t, true) + "." + itemsTail(shown, es.size(), true) + (mins > 0 ? " மொத்தம் " + d.ta + "." : "");
        return new Say(en, ta);
    }

    /** Yesterday / today / blockers, in stand-up order. */
    public static Say standup(List<Entry> lastDay, Say lastLabel, List<String> todayTasks, int todayMore, List<String> blockers) {
        String en = "Stand-up. " + lastLabel.en.substring(0, 1).toUpperCase(Locale.ROOT) + lastLabel.en.substring(1) + ": "
                + (lastDay.isEmpty() ? "nothing logged" : join(texts(lastDay.subList(0, Math.min(5, lastDay.size()))), false)) + ". Today: "
                + (todayTasks.isEmpty() ? "no open tasks" : join(todayTasks, false) + (todayMore > 0 ? " and " + todayMore + " more" : "")) + ". Blockers: "
                + (blockers.isEmpty() ? "none" : join(blockers, false)) + ".";
        String ta = "Stand-up. " + lastLabel.ta + ": "
                + (lastDay.isEmpty() ? "எதுவும் பதிவாகவில்லை" : join(texts(lastDay.subList(0, Math.min(5, lastDay.size()))), true)) + ". இன்று: "
                + (todayTasks.isEmpty() ? "திறந்த வேலைகள் இல்லை" : join(todayTasks, true) + (todayMore > 0 ? " மேலும் " + todayMore : "")) + ". தடைகள்: "
                + (blockers.isEmpty() ? "இல்லை" : join(blockers, true)) + ".";
        return new Say(en, ta);
    }

    /** One line per logged day of the week, with hours when durations were logged. */
    public static Say week(List<Entry> es, LocalDate monday, LocalDate today, ZoneId zone, Say label) {
        if (es.isEmpty()) {
            return new Say("Nothing is logged for " + label.en + " yet.", label.ta + " இன்னும் எதுவும் பதிவாகவில்லை.");
        }
        StringBuilder en = new StringBuilder("Timesheet for " + label.en + ": " + es.size() + " entries");
        StringBuilder ta = new StringBuilder(label.ta + " நேரப்பதிவு: " + es.size() + " பதிவுகள்");
        int total = totalMinutes(es);
        if (total > 0) {
            en.append(", ").append(duration(total).en).append(" logged");
            ta.append(", ").append(duration(total).ta);
        }
        en.append(". ");
        ta.append(". ");
        for (int i = 0; i < 7; i++) {
            LocalDate d = monday.plusDays(i);
            if (d.isAfter(today)) break;
            List<Entry> day = forDay(es, d, zone);
            if (day.isEmpty()) continue;
            Say name = DevDates.say(d, today);
            String dn = name.en.substring(0, 1).toUpperCase(Locale.ROOT) + name.en.substring(1);
            int mins = totalMinutes(day);
            en.append(dn).append(": ").append(join(texts(day.subList(0, Math.min(3, day.size()))), false)).append(day.size() > 3 ? " and " + (day.size() - 3) + " more" : "")
                    .append(mins > 0 ? " (" + duration(mins).en + ")" : "").append(". ");
            ta.append(name.ta).append(": ").append(join(texts(day.subList(0, Math.min(3, day.size()))), true)).append(day.size() > 3 ? " மேலும் " + (day.size() - 3) : "")
                    .append(mins > 0 ? " (" + duration(mins).ta + ")" : "").append(". ");
        }
        return new Say(en.toString().trim(), ta.toString().trim());
    }
}
