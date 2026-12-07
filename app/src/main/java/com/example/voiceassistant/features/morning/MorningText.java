package com.example.voiceassistant.features.morning;

import com.example.voiceassistant.utils.TextMatcher;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;
import java.util.regex.Pattern;

/**
 * The talking morning's words and rules, with no Android in them: when it may start, what a
 * "did you sleep well?" answer means, and "Here's your day: at 10 AM, Team standup...".
 */
final class MorningText {
    private MorningText() {}

    /** First unlock between 5 and 11 AM starts the check-in. */
    static final int UNLOCK_FROM = 5;
    static final int UNLOCK_UNTIL = 11;
    /** "good morning" is a morning greeting until noon (from 4 AM for early risers). */
    static final int MORNING_FROM = 4;
    static final int MORNING_UNTIL = 12;
    /** Events read out by name; the rest are counted. */
    static final int MAX_EVENTS = 5;

    enum Sleep { WELL, OKAY, BADLY }

    private static final long DAY_MS = 24L * 60 * 60 * 1000;

    /** A calendar entry for today (title, start and end millis, all-day). */
    static final class Event {
        final String title;
        final long start;
        final long end;
        final boolean allDay;

        /** An event without a known end: a one-day all-day event, or a timed one. */
        Event(String title, long start, boolean allDay) {
            this(title, start, allDay ? start + DAY_MS : start, allDay);
        }

        Event(String title, long start, long end, boolean allDay) {
            this.title = title == null ? "" : title.trim();
            this.start = start;
            this.end = Math.max(end, start);
            this.allDay = allDay;
        }
    }

    static boolean inUnlockWindow(int hour) {
        return hour >= UNLOCK_FROM && hour < UNLOCK_UNTIL;
    }

    static boolean isMorning(int hour) {
        return hour >= MORNING_FROM && hour < MORNING_UNTIL;
    }

    /** "2026-304": the same day key the greeting uses, so both agree on what "today" is. */
    static String dayKey(Calendar now) {
        return now.get(Calendar.YEAR) + "-" + now.get(Calendar.DAY_OF_YEAR);
    }

    // ------------------------------------------------------------------ sleep answers

    /** Good nights that contain a "bad" word: "no complaints", "not bad at all". */
    private static final Pattern GREAT = TextMatcher.keywords("no complaints", "no problem", "no problems", "no issues",
            "never better", "couldn't be better", "couldnt be better", "could not be better", "not bad at all",
            "never slept better", "best sleep");
    private static final Pattern OKAY = TextMatcher.keywords("not bad", "not too bad", "not so bad", "not that bad", "so so", "so-so", "okay okay",
            "average", "alright", "all right", "ok", "okay", "kind of", "sort of", "somewhat", "could be better", "manageable",
            "பரவாயில்லை", "சுமார்");
    private static final Pattern BADLY = TextMatcher.keywords("not well", "not good", "not great", "not really", "not much",
            "not at all", "not so well", "didn't sleep", "didnt sleep", "did not sleep", "couldn't sleep", "couldnt sleep",
            "could not sleep", "can't sleep", "no sleep", "barely", "hardly", "badly", "bad", "poorly", "terrible", "horrible",
            "awful", "worst", "insomnia", "restless", "tired", "sleepy", "exhausted", "kept waking", "woke up a lot", "woke up many times",
            "woke up several times", "woke up twice", "woke up in the night", "woke up at night", "keep waking", "slept only", "late night",
            "slept late", "only slept", "few hours", "nightmare", "headache", "mosquito", "no", "nope", "nah",
            "தூக்கம் வரல", "தூக்கம் இல்லை", "தூங்கல", "தூங்கவில்லை", "சரியா தூங்கல", "இல்லை", "இல்ல");
    private static final Pattern WELL = TextMatcher.keywords("yes", "yeah", "yep", "yup", "well", "good", "great", "fine",
            "nice", "nicely", "deeply", "soundly", "peacefully", "amazing", "excellent", "wonderful", "fantastic", "perfect",
            "like a baby", "like a log", "fresh", "refreshed", "rested", "slept", "of course", "definitely", "sure",
            "நன்றாக", "நல்லா", "நல்ல தூக்கம்", "ஆம்", "ஆமா", "சூப்பர்");

    /**
     * How the user slept, or null when the reply isn't an answer ("call Ravi"), so it can run as a
     * command. Mixed answers lean to the worse one: "slept but woke up a lot" is a bad night.
     */
    static Sleep sleep(String reply) {
        if (reply == null || reply.trim().isEmpty()) return null;
        if (TextMatcher.contains(reply, GREAT)) return Sleep.WELL;
        if (TextMatcher.contains(reply, OKAY)) return Sleep.OKAY;
        if (TextMatcher.contains(reply, BADLY)) return Sleep.BADLY;
        if (TextMatcher.contains(reply, WELL)) return Sleep.WELL;
        return null;
    }

    // ------------------------------------------------------------------ the day

    /**
     * Today's events from a calendar query for [now, end of today): drops all-day events of other
     * days (they are stored at UTC midnight, so yesterday's still overlaps the early morning in
     * India) but keeps a multi-day all-day event that covers today ("Trip to Ooty", 2-5 Nov), and
     * drops timed events that began before today (multi-day ones still running).
     */
    static List<Event> todays(List<Event> events, long now, TimeZone tz) {
        List<Event> out = new ArrayList<>();
        if (events == null) return out;
        Calendar local = Calendar.getInstance(tz);
        local.setTimeInMillis(now);
        Calendar utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        utc.clear();
        utc.set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH));
        long todayUtc = utc.getTimeInMillis(); // all-day events are stored from UTC midnight to UTC midnight
        local.set(Calendar.HOUR_OF_DAY, 0);
        local.set(Calendar.MINUTE, 0);
        local.set(Calendar.SECOND, 0);
        local.set(Calendar.MILLISECOND, 0);
        long midnight = local.getTimeInMillis();
        local.add(Calendar.DAY_OF_MONTH, 1);
        long tomorrow = local.getTimeInMillis();
        for (Event e : events) {
            if (e.title.isEmpty()) continue;
            if (e.allDay) {
                if (e.start <= todayUtc && e.end > todayUtc) out.add(e);
            } else if (e.start >= midnight && e.start < tomorrow) {
                out.add(e);
            }
        }
        return out;
    }

    /**
     * "Here's your day: at 10 AM, Team standup; and at 4:30 PM, Dentist. All day: Diwali." Null
     * events mean the calendar can't be read (no permission).
     */
    static String day(List<Event> events, TimeZone tz, boolean tamil) {
        if (events == null) {
            return tamil ? "உங்கள் காலெண்டரைப் பார்க்க அனுமதி இல்லை. ஜார்விஸ் Settings-ல் 'Allow feature permissions' அழுத்துங்கள்."
                    : "I can't see your calendar yet. Tap 'Allow feature permissions' in Jarvis Settings and I'll tell you your day.";
        }
        List<Event> timed = new ArrayList<>();
        List<Event> allDay = new ArrayList<>();
        for (Event e : events) (e.allDay ? allDay : timed).add(e);
        if (timed.isEmpty() && allDay.isEmpty()) {
            return tamil ? "இன்று உங்கள் காலெண்டரில் எதுவும் இல்லை, நாள் ஃப்ரீ!" : "Your calendar is free today, nothing planned.";
        }
        StringBuilder sb = new StringBuilder(tamil ? "இன்றைய நாள்: " : "Here's your day: ");
        int shown = Math.min(timed.size(), MAX_EVENTS);
        for (int i = 0; i < shown; i++) {
            Event e = timed.get(i);
            if (i > 0) sb.append(i == shown - 1 && timed.size() <= MAX_EVENTS ? (tamil ? "; பிறகு " : "; and ") : "; ");
            sb.append(tamil ? time(e.start, tz, true) + " " + e.title : "at " + time(e.start, tz, false) + ", " + e.title);
        }
        if (timed.size() > MAX_EVENTS) {
            int more = timed.size() - MAX_EVENTS;
            sb.append(tamil ? "; மேலும் " + more + " நிகழ்வுகள்" : "; and " + more + " more");
        }
        if (shown > 0) sb.append(". ");
        if (!allDay.isEmpty()) {
            List<String> names = new ArrayList<>();
            for (Event e : allDay) names.add(e.title);
            String joined = join(names, tamil ? " மற்றும் " : " and ");
            if (shown > 0) sb.append(tamil ? "இன்று முழுவதும்: " : "All day: ").append(joined).append(". ");
            else sb.append(tamil ? "இன்று " + joined + ". " : "Today is " + joined + ". ");
        }
        return sb.toString().trim();
    }

    /** "10 AM", "4:30 PM"; in Tamil "காலை 10 மணி", "மாலை 4:30 மணி". */
    static String time(long millis, TimeZone tz, boolean tamil) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(millis);
        int h24 = c.get(Calendar.HOUR_OF_DAY);
        int m = c.get(Calendar.MINUTE);
        int h12 = h24 % 12 == 0 ? 12 : h24 % 12;
        String hm = m == 0 ? String.valueOf(h12) : h12 + ":" + (m < 10 ? "0" : "") + m;
        if (!tamil) return hm + (h24 < 12 ? " AM" : " PM");
        String part = h24 < 12 ? "காலை" : h24 < 16 ? "மதியம்" : h24 < 19 ? "மாலை" : "இரவு";
        return part + " " + hm + " மணிக்கு";
    }

    private static String join(List<String> parts, String last) {
        if (parts.size() == 1) return parts.get(0);
        return String.join(", ", parts.subList(0, parts.size() - 1)) + last + parts.get(parts.size() - 1);
    }
}
