package com.example.voiceassistant.features.timetools;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds a clock time such as "9 pm", "9:30 p.m.", "21:15", "noon" or "7 in the morning" in a command. */
public final class ClockText {
    private ClockText() {}

    /** A clock time found in text; start/end are its character span. */
    public static final class Found {
        public final int hour;
        public final int minute;
        public final int start;
        public final int end;

        Found(int hour, int minute, int start, int end) {
            this.hour = hour;
            this.minute = minute;
            this.start = start;
            this.end = end;
        }
    }

    private static final Pattern CLOCK = Pattern.compile(
            "\\b(\\d{1,2})(?:[:.](\\d{2}))?(?:\\s*(a\\.?\\s?m\\b\\.?|p\\.?\\s?m\\b\\.?|o'clock\\b))?"
                    + "(\\s+(?:in the morning|in the afternoon|in the evening|at night|tonight|morning|evening|night))?");
    private static final Pattern NAMED = Pattern.compile("\\b(noon|midday|midnight)\\b");

    public static Found find(String text) {
        if (text == null) return null;
        Matcher n = NAMED.matcher(text);
        if (n.find()) {
            int h = n.group(1).equals("midnight") ? 0 : 12;
            return new Found(h, 0, n.start(), n.end());
        }
        Matcher m = CLOCK.matcher(text);
        while (m.find()) {
            String minutes = m.group(2);
            String suffix = m.group(3);
            String part = m.group(4);
            // A bare number ("5 days", "2027") is not a clock time.
            if (minutes == null && suffix == null && part == null) continue;
            int h = Integer.parseInt(m.group(1));
            int min = minutes == null ? 0 : Integer.parseInt(minutes);
            if (h > 23 || min > 59) continue;
            String s = suffix == null ? "" : suffix.replaceAll("[.\\s]", "");
            String p = part == null ? "" : part.trim();
            boolean pm = s.equals("pm") || p.contains("afternoon") || p.contains("evening") || p.contains("night");
            boolean am = s.equals("am") || p.contains("morning");
            if (h <= 12) {
                if (pm && h < 12) h += 12;
                if (am && h == 12) h = 0;
                // "at night" with 12 means midnight, but "12 at night" is rare; keep noon semantics only for pm.
            }
            return new Found(h, min, m.start(), m.end());
        }
        return null;
    }
}
