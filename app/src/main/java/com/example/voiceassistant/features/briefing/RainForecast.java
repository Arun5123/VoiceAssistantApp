package com.example.voiceassistant.features.briefing;

import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pure logic for the morning rain alert: Open-Meteo hourly parsing, the decision and the message. */
public final class RainForecast {
    public static final int THRESHOLD = 60;
    public static final int ALERT_HOUR = 7;

    private static final Pattern TIMES = Pattern.compile("\"time\"\\s*:\\s*\\[([^\\]]*)\\]");
    private static final Pattern PROBS = Pattern.compile("\"precipitation_probability\"\\s*:\\s*\\[([^\\]]*)\\]");
    private static final Pattern HOUR = Pattern.compile("T(\\d{2}):");

    /** Hour-of-day and probability of one forecast hour. */
    public static final class Hour {
        public final int hour;
        public final int probability;

        Hour(int hour, int probability) {
            this.hour = hour;
            this.probability = probability;
        }
    }

    private RainForecast() {}

    /**
     * Parses {"hourly":{"time":["2026-10-30T00:00",...],"precipitation_probability":[2,5,null,...]}}.
     * Hand-rolled because org.json is only a stub in unit tests; nulls count as 0.
     */
    public static List<Hour> parseHourly(String json) {
        List<Hour> out = new ArrayList<>();
        if (json == null) return out;
        Matcher t = TIMES.matcher(json);
        Matcher p = PROBS.matcher(json);
        if (!t.find() || !p.find()) return out;
        String[] times = t.group(1).split(",");
        String[] probs = p.group(1).split(",");
        for (int i = 0; i < Math.min(times.length, probs.length); i++) {
            Matcher h = HOUR.matcher(times[i]);
            if (!h.find()) continue;
            int prob;
            try {
                prob = (int) Math.round(Double.parseDouble(probs[i].trim()));
            } catch (NumberFormatException e) {
                prob = 0;
            }
            out.add(new Hour(Integer.parseInt(h.group(1)), prob));
        }
        return out;
    }

    /** First hour from fromHour (inclusive) until 22:00 with a chance >= threshold, or -1. */
    public static int firstRainyHour(List<Hour> hours, int fromHour, int threshold) {
        for (Hour h : hours) {
            if (h.hour >= fromHour && h.hour <= 22 && h.probability >= threshold) return h.hour;
        }
        return -1;
    }

    /** "Rain is likely around 4 PM today. Take an umbrella." */
    public static String message(int hour, boolean tamil) {
        if (tamil) {
            return "இன்று " + BriefingText.clock(hour, 0, true) + " அளவில் மழை பெய்ய வாய்ப்பு உள்ளது. குடை எடுத்துச் செல்லுங்கள்.";
        }
        return "Rain is likely around " + BriefingText.clock(hour, 0, false) + " today. Take an umbrella.";
    }

    /** Next ALERT_HOUR:00 strictly after now, in now's zone. */
    public static long nextTrigger(ZonedDateTime now) {
        ZonedDateTime at = now.withHour(ALERT_HOUR).withMinute(0).withSecond(0).withNano(0);
        if (!at.isAfter(now)) at = at.plusDays(1);
        return at.toInstant().toEpochMilli();
    }
}
