package com.example.voiceassistant.features.focusfilter;

import java.util.List;

/**
 * Picks "since when" a catch-up covers: the start of the last focus, driving, meeting or Do Not
 * Disturb period, or the last time the screen was off for more than half an hour. A hint from the
 * question narrows it ("while I was driving" looks only at driving; "asleep" at the longest screen-off
 * or DND stretch). Pure, so it is unit-tested.
 */
public final class AwayWindow {
    private AwayWindow() {}

    public static final String FOCUS = "focus";
    public static final String DRIVING = "driving";
    public static final String MEETING = "meeting";
    public static final String DND = "dnd";
    public static final String SCREEN_OFF = "screen_off";

    /** Question hints. */
    public static final String HINT_ANY = "";
    public static final String HINT_DRIVING = "driving";
    public static final String HINT_MEETING = "meeting";
    public static final String HINT_SLEEP = "sleep";

    /** A screen-off stretch shorter than this isn't "away". */
    public static final long MIN_SCREEN_OFF_MS = 30 * 60_000L;
    /** Periods that ended longer ago than this are old news. */
    static final long RECENT_MS = 12 * 3_600_000L;
    /** "While I was asleep" looks this far back. */
    static final long SLEEP_LOOKBACK_MS = 18 * 3_600_000L;

    public static final class Period {
        public final String kind;
        public final long start;
        /** 0 while it's still going on. */
        public final long end;

        public Period(String kind, long start, long end) {
            this.kind = kind == null ? "" : kind;
            this.start = start;
            this.end = end;
        }

        long endOr(long now) {
            return end <= 0 ? now : end;
        }
    }

    /** The period to catch up on, or null (then the caller falls back to "today"). */
    public static Period pick(List<Period> periods, String hint, long now) {
        String h = hint == null ? HINT_ANY : hint;
        Period best = null;
        for (Period p : periods) {
            if (p.start <= 0 || p.start > now || !fits(p.kind, h)) continue;
            long end = p.endOr(now);
            if (end < p.start) continue;
            if (SCREEN_OFF.equals(p.kind) && end - p.start < MIN_SCREEN_OFF_MS) continue;
            if (HINT_SLEEP.equals(h)) {
                if (end < now - SLEEP_LOOKBACK_MS) continue;
                // Asleep: the longest stretch, the latest on a tie.
                if (best == null || end - p.start > best.endOr(now) - best.start
                        || end - p.start == best.endOr(now) - best.start && p.start > best.start) best = p;
                continue;
            }
            if (end < now - RECENT_MS && !HINT_DRIVING.equals(h) && !HINT_MEETING.equals(h)) continue;
            if (best == null || p.start > best.start) best = p;
        }
        return best;
    }

    private static boolean fits(String kind, String hint) {
        switch (hint) {
            case HINT_DRIVING:
                return DRIVING.equals(kind);
            case HINT_MEETING:
                return MEETING.equals(kind) || FOCUS.equals(kind) || DND.equals(kind);
            case HINT_SLEEP:
                return SCREEN_OFF.equals(kind) || DND.equals(kind);
            default:
                return true;
        }
    }

    /** The hint in a question: "while I was driving" -> driving, "in the meeting" -> meeting, "asleep" -> sleep. */
    public static String hintOf(String question) {
        if (question == null) return HINT_ANY;
        String q = question.toLowerCase(java.util.Locale.ROOT);
        if (q.matches(".*\\b(?:driving|drove|on the road|in the car)\\b.*")) return HINT_DRIVING;
        if (q.matches(".*\\b(?:asleep|sleeping|slept|napping|nap|sleep)\\b.*")) return HINT_SLEEP;
        if (q.matches(".*\\b(?:meeting|in class|on a call|on the call|busy|focusing|in focus mode|working)\\b.*")) return HINT_MEETING;
        return HINT_ANY;
    }
}
