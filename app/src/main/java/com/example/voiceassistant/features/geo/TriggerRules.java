package com.example.voiceassistant.features.geo;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * When a place alert counts, and what "Done, or remind me again?" answers mean. Pure Java.
 */
final class TriggerRules {
    private TriggerRules() {}

    /**
     * Android reports "entering" soon after registering when the phone is already inside: not an
     * arrival. Used only when the position at registration was unknown; the first fix after a
     * reboot or in Doze can take a few minutes.
     */
    static final long SETTLE_MS = 5 * 60_000;
    /** A last-known fix older than this says nothing about where the phone is now. */
    static final long FIX_MAX_AGE_MS = 10 * 60_000;
    /** GPS jitter at the edge of the circle can enter/exit repeatedly; one reminder per quarter hour at most. */
    static final long COOLDOWN_MS = 15 * 60_000;
    static final int MAX_SNOOZE_MINUTES = 12 * 60;

    /** The reminders for {@code placeKey} that this enter/exit event should bring up (position before it unknown). */
    static List<PlaceReminder> due(List<PlaceReminder> all, String placeKey, boolean entering, long now, long registeredAt) {
        return due(all, placeKey, entering, now, registeredAt, null);
    }

    /**
     * @param wasInside where the phone was before this event: TRUE inside, FALSE outside, null
     *                  unknown. An "enter" while already inside (the report Android sends right
     *                  after registering) is not an arrival.
     */
    static List<PlaceReminder> due(List<PlaceReminder> all, String placeKey, boolean entering, long now, long registeredAt,
                                   Boolean wasInside) {
        List<PlaceReminder> out = new ArrayList<>();
        if (entering && Boolean.TRUE.equals(wasInside)) return out;
        if (entering && wasInside == null && registeredAt > 0 && now - registeredAt < SETTLE_MS) return out;
        for (PlaceReminder r : all) {
            if (!r.placeKey.equals(placeKey) || r.arrive != entering) continue;
            if (r.lastFired > 0 && now - r.lastFired < COOLDOWN_MS) continue;
            out.add(r);
        }
        return out;
    }

    /**
     * Whether a fix ({@code lat}, {@code lon}, accuracy, age) puts the phone inside the circle:
     * TRUE / FALSE when clear, null when the fix is old or too close to the edge to tell.
     */
    static Boolean insideAt(double lat, double lon, float accuracy, long ageMs, double placeLat, double placeLon, float radius) {
        if (ageMs < 0 || ageMs > FIX_MAX_AGE_MS || Double.isNaN(lat) || Double.isNaN(placeLat)) return null;
        double d = distanceMetres(lat, lon, placeLat, placeLon);
        if (d + accuracy <= radius) return Boolean.TRUE;
        if (d - accuracy > radius) return Boolean.FALSE;
        return null;
    }

    /** Great-circle distance in metres. */
    static double distanceMetres(double lat1, double lon1, double lat2, double lon2) {
        double r = 6_371_000;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * r * Math.asin(Math.min(1, Math.sqrt(a)));
    }

    /**
     * The snoozed reminders that come up together with {@code id} (snoozed in one go, so due
     * within a couple of minutes of each other); empty when {@code id} was already delivered.
     */
    static List<String> snoozeGroup(Map<String, Long> snoozes, String id) {
        List<String> out = new ArrayList<>();
        Long at = snoozes.get(id);
        if (at == null) return out;
        out.add(id);
        for (Map.Entry<String, Long> e : snoozes.entrySet()) {
            if (!e.getKey().equals(id) && Math.abs(e.getValue() - at) <= 2 * 60_000L) out.add(e.getKey());
        }
        return out;
    }

    // ------------------------------------------------------------------ answers

    enum Answer { DONE, AGAIN, SNOOZE, UNKNOWN }

    static final class Reply {
        final Answer answer;
        final int minutes;

        Reply(Answer answer, int minutes) {
            this.answer = answer;
            this.minutes = minutes;
        }
    }

    private static final Pattern MINUTES = Pattern.compile("\\b(?:in|after|within)\\s+(?:an?\\s+|another\\s+)?(\\d+|[a-z]+(?:\\s+[a-z]+)?)?\\s*"
            + "(minutes?|mins?|hours?|hrs?)\\b");
    private static final Pattern HALF_HOUR = Pattern.compile("\\b(?:half an hour|half hour|30 minutes)\\b");
    /** Word edges that also work for Tamil (Java's \\b fails after a Tamil vowel sign such as "ு"). */
    private static final String B0 = "(?<![\\p{L}\\p{M}\\p{N}_])";
    private static final String B1 = "(?![\\p{L}\\p{M}\\p{N}_])";
    private static final Pattern NOT_DONE = Pattern.compile(B0 + "(?:not done|not yet|haven't|have not|didn't|did not|not finished|"
            + "not now|no time|forgot|இன்னும் இல்லை|இல்லை|இல்ல)" + B1);
    private static final Pattern DONE = Pattern.compile(B0 + "(?:done|did it|i did|finished|completed|complete|bought|got it|already|"
            + "taken care|ticked|over|mark it done|it's done|its done|yes|yeah|yep|ok|okay|cancel it|delete it|forget it|remove it|"
            + "முடிந்தது|முடிஞ்சது|முடிச்சேன்|ஆச்சு|ஆமா|ஆம்|சரி|செய்தேன்|வாங்கிட்டேன்)" + B1);
    private static final Pattern AGAIN = Pattern.compile(B0 + "(?:again|later|next time|remind me|keep it|tomorrow|no|nope|skip|"
            + "பிறகு|அப்புறம்|மறுபடி|மீண்டும்)" + B1);

    /** "done" → DONE, "remind me again" → AGAIN, "in 10 minutes" → SNOOZE(10). */
    static Reply parse(String reply) {
        String r = PlaceCommand.normalise(reply);
        int minutes = minutes(r);
        if (minutes > 0) return new Reply(Answer.SNOOZE, Math.min(minutes, MAX_SNOOZE_MINUTES));
        if (NOT_DONE.matcher(r).find()) return new Reply(Answer.AGAIN, 0);
        if (AGAIN.matcher(r).find()) return new Reply(Answer.AGAIN, 0);
        if (DONE.matcher(r).find()) return new Reply(Answer.DONE, 0);
        return new Reply(Answer.UNKNOWN, 0);
    }

    /** "in 10 minutes" → 10, "after an hour" → 60, "half an hour" → 30, else 0. */
    static int minutes(String r) {
        if (HALF_HOUR.matcher(r).find()) return 30;
        Matcher m = MINUTES.matcher(r);
        if (!m.find()) return 0;
        String n = m.group(1);
        int count = n == null ? 1 : number(n.trim());
        if (count <= 0) return 0;
        return m.group(2).startsWith("h") ? count * 60 : count;
    }

    private static final String[] WORDS = {"zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
            "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen", "twenty"};

    private static int number(String n) {
        if (n.matches("\\d+")) {
            try {
                return Integer.parseInt(n);
            } catch (NumberFormatException e) {
                return 0;
            }
        }
        String s = n.toLowerCase(Locale.ROOT);
        if (s.equals("few") || s.equals("a few") || s.equals("couple") || s.equals("a couple")) return s.contains("few") ? 5 : 2;
        int total = 0;
        for (String w : s.split("\\s+")) {
            if (w.equals("thirty")) total += 30;
            else if (w.equals("forty")) total += 40;
            else if (w.equals("fifty")) total += 50;
            else if (w.equals("sixty")) total += 60;
            else {
                int found = -1;
                for (int i = 0; i < WORDS.length; i++) if (WORDS[i].equals(w)) found = i;
                if (found < 0) return total;
                total += found;
            }
        }
        return total;
    }
}
