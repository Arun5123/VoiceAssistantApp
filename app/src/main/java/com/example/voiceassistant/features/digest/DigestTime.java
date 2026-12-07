package com.example.voiceassistant.features.digest;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A clock time said in a command: "8 am", "8:30 pm", "8.30", "20:00", "7 in the morning",
 * "half past 7", "seven thirty pm", "at 8". A bare hour is read the way people mean it for a
 * daily routine: 7 to 11 is morning, 12 is noon, 1 to 6 is afternoon/evening. Pure Java; shared
 * with the learning mode.
 */
public final class DigestTime {
    private DigestTime() {}

    private static final String[] NUMBERS = {"zero", "one", "two", "three", "four", "five", "six", "seven", "eight",
            "nine", "ten", "eleven", "twelve"};
    private static final Pattern HALF_PAST = Pattern.compile("\\bhalf past (\\d{1,2})\\b");
    private static final Pattern QUARTER_PAST = Pattern.compile("\\bquarter past (\\d{1,2})\\b");
    private static final Pattern QUARTER_TO = Pattern.compile("\\bquarter to (\\d{1,2})\\b");
    private static final Pattern CLOCK = Pattern.compile(
            "(?<![\\d:.])(\\d{1,2})(?:[:.](\\d{2}))?\\s*(a\\.?m\\.?|p\\.?m\\.?|o'?clock|hours|hrs)?(?![\\d%])");
    private static final Pattern WORD_MINUTES = Pattern.compile("\\b(\\d{1,2}) (thirty|fifteen|forty 5|forty-5|forty|twenty)\\b");
    private static final Pattern MORNING = Pattern.compile("\\b(?:a\\.?m\\.?|morning|dawn)\\b");
    private static final Pattern EVENING = Pattern.compile("\\b(?:p\\.?m\\.?|evening|night|afternoon|tonight)\\b");
    private static final Pattern NOON = Pattern.compile("\\b(?:noon|midday)\\b");

    /** {hour 0-23, minute} or null when no time is said. */
    public static int[] parse(String text) {
        if (text == null) return null;
        String t = " " + words(text.toLowerCase(Locale.ROOT)) + " ";
        if (NOON.matcher(t).find() && !CLOCK.matcher(t).find()) return new int[]{12, 0};
        int hour;
        int minute = 0;
        String suffix = null;
        Matcher m;
        if ((m = HALF_PAST.matcher(t)).find()) {
            hour = Integer.parseInt(m.group(1));
            minute = 30;
        } else if ((m = QUARTER_PAST.matcher(t)).find()) {
            hour = Integer.parseInt(m.group(1));
            minute = 15;
        } else if ((m = QUARTER_TO.matcher(t)).find()) {
            hour = Integer.parseInt(m.group(1)) - 1;
            if (hour == 0) hour = 12;
            minute = 45;
        } else if ((m = WORD_MINUTES.matcher(t)).find()) {
            hour = Integer.parseInt(m.group(1));
            minute = minutesWord(m.group(2));
        } else {
            m = CLOCK.matcher(t);
            Integer h = null;
            while (m.find()) {
                // Prefer a number with a clock suffix or minutes; else the first plausible one.
                int candidate = Integer.parseInt(m.group(1));
                if (candidate > 23) continue;
                boolean strong = m.group(2) != null || m.group(3) != null;
                if (h == null || strong) {
                    h = candidate;
                    minute = m.group(2) != null ? Integer.parseInt(m.group(2)) : 0;
                    suffix = m.group(3);
                    if (strong) break;
                }
            }
            if (h == null) return null;
            hour = h;
        }
        if (hour > 23 || minute > 59) return null;
        boolean suffixSaysHalf = suffix != null && (MORNING.matcher(suffix).find() || EVENING.matcher(suffix).find());
        String said = suffixSaysHalf ? suffix : t;
        boolean am = MORNING.matcher(said).find();
        boolean pm = EVENING.matcher(said).find();
        if (hour <= 12) {
            if (pm && !am) {
                if (hour < 12) hour += 12;
            } else if (am && !pm) {
                if (hour == 12) hour = 0;
            } else if (hour >= 1 && hour <= 6) {
                hour += 12; // a bare "at 5" for a daily routine is the evening
            }
        }
        return new int[]{hour, minute};
    }

    /** "8 AM", "7:30 PM". */
    public static String english(int hour, int minute) {
        int h12 = hour % 12 == 0 ? 12 : hour % 12;
        return (minute == 0 ? String.valueOf(h12) : String.format(Locale.ROOT, "%d:%02d", h12, minute))
                + (hour < 12 ? " AM" : " PM");
    }

    /** "காலை 8 மணி", "மாலை 7:30 மணி". */
    public static String tamil(int hour, int minute) {
        int h12 = hour % 12 == 0 ? 12 : hour % 12;
        String num = minute == 0 ? String.valueOf(h12) : String.format(Locale.ROOT, "%d:%02d", h12, minute);
        String period = hour < 4 ? "இரவு" : hour < 12 ? "காலை" : hour < 16 ? "மதியம்" : hour < 19 ? "மாலை" : "இரவு";
        return period + " " + num + " மணி";
    }

    /** "seven thirty" -> "7 thirty", so the digit patterns can read spoken numbers. */
    private static String words(String t) {
        String out = t;
        for (int i = NUMBERS.length - 1; i >= 1; i--) out = out.replaceAll("\\b" + NUMBERS[i] + "\\b", String.valueOf(i));
        return out.replaceAll("\\s+", " ").trim();
    }

    private static int minutesWord(String w) {
        switch (w) {
            case "thirty": return 30;
            case "fifteen": return 15;
            case "forty": return 40;
            case "twenty": return 20;
            default: return 45; // "forty 5"
        }
    }
}
