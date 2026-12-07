package com.example.voiceassistant.features.knowledge;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Picks and phrases "on this day" events. Pure Java. */
public final class HistoryEvents {
    public static final int PER_TURN = 3;

    private static final String[] MONTHS_EN = {"January", "February", "March", "April", "May", "June", "July",
            "August", "September", "October", "November", "December"};
    private static final String[] MONTHS_TA = {"ஜனவரி", "பிப்ரவரி", "மார்ச்", "ஏப்ரல்", "மே", "ஜூன்", "ஜூலை",
            "ஆகஸ்ட்", "செப்டம்பர்", "அக்டோபர்", "நவம்பர்", "டிசம்பர்"};

    public static final class Event {
        public final int year;
        public final String text;

        public Event(int year, String text) {
            this.year = year;
            this.text = text;
        }
    }

    private HistoryEvents() {}

    /**
     * Reading order: the first {@link #PER_TURN} events are spread across the feed (which runs newest
     * first) so one answer spans the centuries, oldest first; the rest follow in feed order.
     */
    public static List<Event> readingOrder(List<Event> feed) {
        List<Event> events = new ArrayList<>();
        for (Event e : feed) if (e != null && e.text != null && !e.text.trim().isEmpty()) events.add(e);
        int n = events.size();
        if (n <= PER_TURN) {
            events.sort(Comparator.comparingInt(e -> e.year));
            return events;
        }
        List<Event> first = new ArrayList<>();
        boolean[] used = new boolean[n];
        for (int i = 0; i < PER_TURN; i++) {
            int idx = (int) Math.round(i * (n - 1) / (double) (PER_TURN - 1));
            used[idx] = true;
            first.add(events.get(idx));
        }
        first.sort(Comparator.comparingInt(e -> e.year));
        List<Event> out = new ArrayList<>(first);
        for (int i = 0; i < n; i++) if (!used[i]) out.add(events.get(i));
        return out;
    }

    public static String dateName(int month, int day, boolean tamil) {
        return tamil ? MONTHS_TA[month - 1] + " " + day : MONTHS_EN[month - 1] + " " + day;
    }

    /** "In 1517, ..." / "1517 ஆம் ஆண்டு, ..." */
    public static String line(int year, String text, boolean tamil) {
        String t = text.trim();
        if (!t.endsWith(".") && !t.endsWith("!") && !t.endsWith("?")) t += ".";
        if (year <= 0) return t;
        return tamil ? year + " ஆம் ஆண்டு, " + t : "In " + year + ", " + t;
    }

    /** Opening words for the first batch or a continuation. */
    public static String intro(int month, int day, boolean today, boolean continuation, boolean tamil) {
        String date = dateName(month, day, tamil);
        if (continuation) return tamil ? "மேலும் " + date + " அன்று நடந்தவை:" : "More from " + date + " in history:";
        if (tamil) return (today ? "இன்று, " : "") + date + " அன்று வரலாற்றில்:";
        return (today ? "On this day, " : "On ") + date + (today ? ":" : " in history:");
    }
}
