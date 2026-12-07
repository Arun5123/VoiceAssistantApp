package com.example.voiceassistant.features.friend;

import java.util.ArrayList;
import java.util.List;

/**
 * The rate limit on everything Jarvis starts by itself: at most two a day, never two within three
 * hours, and each kind has its own rest period. History is a list of "kind@millis". Pure.
 */
final class Budget {
    private Budget() {}

    enum Kind {
        /** "How did your interview go?" */ FOLLOW_UP(20),
        /** "Good luck today", birthday, salary day */ OCCASION(20),
        /** "It's past midnight" */ LATE_NIGHT(60),
        /** "You've been at it for three hours" */ STRETCH(20);

        final int restHours;

        Kind(int restHours) {
            this.restHours = restHours;
        }
    }

    static final int PER_DAY = 2;
    static final long GAP_MS = 3L * 3_600_000L;
    private static final long DAY_MS = 24L * 3_600_000L;

    static boolean allowed(List<String> history, Kind kind, long now) {
        int last24 = 0;
        for (String h : history) {
            int at = h.indexOf('@');
            if (at < 0) continue;
            long t;
            try {
                t = Long.parseLong(h.substring(at + 1));
            } catch (NumberFormatException e) {
                continue;
            }
            long age = Math.max(0, now - t); // a clock that went back counts as "just now"
            if (age < DAY_MS) last24++;
            if (age < GAP_MS) return false;
            if (h.substring(0, at).equals(kind.name()) && age < kind.restHours * 3_600_000L) return false;
        }
        return last24 < PER_DAY;
    }

    /** The history with this one added and everything older than a week dropped. */
    static List<String> record(List<String> history, Kind kind, long now) {
        List<String> out = new ArrayList<>();
        for (String h : history) {
            int at = h.indexOf('@');
            try {
                if (at > 0 && now - Long.parseLong(h.substring(at + 1)) < 7 * DAY_MS) out.add(h);
            } catch (NumberFormatException ignored) {
                // dropped
            }
        }
        out.add(kind.name() + "@" + now);
        return out;
    }
}
