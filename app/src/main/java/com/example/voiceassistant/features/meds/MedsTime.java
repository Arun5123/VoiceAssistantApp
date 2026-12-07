package com.example.voiceassistant.features.meds;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Times of day for medicines (pure Java): reads "8 am", "8:30 pm", "21:00", "at 8", "eight thirty pm"
 * and, when no clock time is given, "every morning", "after dinner", "at bedtime"; says them back
 * ("8 AM", "காலை 8 மணி"); and turns days into keys (20261031) for the taken log.
 */
final class MedsTime {
    private MedsTime() {}

    static final long MINUTE = 60_000L;
    static final long HOUR = 60 * MINUTE;
    static final long DAY = 24 * HOUR;

    private static final String NUM_WORDS = "one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve";
    private static final Pattern WORD_AT = Pattern.compile("\\b(at|by|around)\\s+(" + NUM_WORDS + ")\\b");
    private static final Pattern WORD_CLOCK = Pattern.compile(
            "\\b(" + NUM_WORDS + ")(?:\\s+(fifteen|thirty|forty five|forty-five|o'?clock))?(?=\\s*(?:[ap]\\.?\\s?m\\b|o'?clock))");
    private static final Pattern OCLOCK = Pattern.compile("\\s*o'?clock\\b");

    /** "8 am", "8:30 pm", "8.30 p.m", "8 30 pm". */
    static final Pattern AMPM = Pattern.compile("\\b(\\d{1,2})(?:[:.](\\d{2})|\\s(\\d{2}))?\\s*([ap])\\.?\\s?m\\b\\.?");
    /** "21:00", "07.30". */
    static final Pattern H24 = Pattern.compile("\\b([01]?\\d|2[0-3])[:.]([0-5]\\d)\\b");
    /** "at 8" with no am/pm (not "at 8 minutes"). */
    static final Pattern BARE = Pattern.compile("\\b(?:at|by|around|@)\\s+(\\d{1,2})\\b(?!\\s*(?:minutes?|mins?|hours?|days?|[:.]\\d))");

    private static final Pattern MORNING_WORD = Pattern.compile("\\b(?:morning|breakfast|dawn|wake up|wakeup)\\b");
    private static final Pattern LATE_WORD = Pattern.compile(
            "\\b(?:night|evening|tonight|dinner|bed|bedtime|afternoon|lunch|sleep)\\b");
    /** "12 at night" is midnight, not noon. */
    private static final Pattern NIGHT_WORD = Pattern.compile("\\b(?:night|midnight|tonight|bed|bedtime|sleep)\\b");

    /** Spoken digits for number words in clock positions: "at eight" -> "at 8", "eight thirty pm" -> "8:30 pm". */
    static String digits(String text) {
        Matcher m = WORD_AT.matcher(text);
        StringBuffer sb = new StringBuffer();
        while (m.find()) m.appendReplacement(sb, m.group(1) + " " + number(m.group(2)));
        m.appendTail(sb);
        m = WORD_CLOCK.matcher(sb.toString());
        sb = new StringBuffer();
        while (m.find()) {
            String min = m.group(2);
            String rep = String.valueOf(number(m.group(1)));
            if (min != null && !min.startsWith("o")) rep += ":" + (min.startsWith("fifteen") ? "15" : min.startsWith("thirty") ? "30" : "45");
            m.appendReplacement(sb, rep);
        }
        m.appendTail(sb);
        return OCLOCK.matcher(sb.toString()).replaceAll("");
    }

    private static int number(String word) {
        String[] w = NUM_WORDS.split("\\|");
        for (int i = 0; i < w.length; i++) if (w[i].equals(word)) return i + 1;
        return 0;
    }

    /**
     * Every clock time in {@code text} as {hour 0-23, minute}, in the order spoken, without
     * repeats. When there's none, a part-of-day word picks a usual time ("every morning" 8 AM,
     * "after dinner" 9 PM). Empty when there's no time at all.
     */
    static List<int[]> parseTimes(String text) {
        List<int[]> out = new ArrayList<>();
        if (text == null) return out;
        String s = digits(text.toLowerCase(Locale.ROOT));
        boolean late = LATE_WORD.matcher(s).find();
        boolean morning = MORNING_WORD.matcher(s).find();
        boolean night = NIGHT_WORD.matcher(s).find();
        List<int[]> found = new ArrayList<>(); // {start, hour, minute}

        Matcher m = AMPM.matcher(s);
        while (m.find()) {
            int h = Integer.parseInt(m.group(1));
            String mm = m.group(2) != null ? m.group(2) : m.group(3);
            int min = mm != null ? Integer.parseInt(mm) : 0;
            if (h < 1 || h > 12 || min > 59) continue;
            boolean pm = m.group(4).equals("p");
            if (pm && h != 12) h += 12;
            if (!pm && h == 12) h = 0;
            found.add(new int[]{m.start(), h, min});
        }
        String rest = blank(s, AMPM);
        m = H24.matcher(rest);
        while (m.find()) {
            int h = Integer.parseInt(m.group(1));
            int min = Integer.parseInt(m.group(2));
            if (h >= 1 && h <= 12) h = guessHour(h, late, morning, night);
            found.add(new int[]{m.start(), h, min});
        }
        rest = blank(rest, H24);
        m = BARE.matcher(rest);
        while (m.find()) {
            int h = Integer.parseInt(m.group(1));
            if (h > 23) continue;
            if (h <= 12) h = guessHour(h, late, morning, night);
            found.add(new int[]{m.start(), h, 0});
        }
        found.sort((a, b) -> Integer.compare(a[0], b[0]));
        for (int[] f : found) add(out, f[1], f[2]);
        if (out.isEmpty()) {
            int[] part = partOfDay(s);
            if (part != null) out.add(part);
        }
        return out;
    }

    /**
     * "at 8" with no am/pm: "night"/"evening" words make it PM, "morning" AM, else 7-11 AM, 12 noon,
     * 1-6 PM. "12 at night" is midnight.
     */
    private static int guessHour(int h, boolean late, boolean morning, boolean night) {
        if (morning && !late) return h == 12 ? 0 : h;
        if (late && !morning) return h == 12 ? (night ? 0 : 12) : h + 12;
        if (h == 12) return 12;
        return h <= 6 ? h + 12 : h;
    }

    /** A usual time for "every morning", "after lunch", "at night", or null. */
    static int[] partOfDay(String s) {
        if (s.matches(".*\\bbefore breakfast\\b.*")) return new int[]{7, 30};
        if (s.matches(".*\\b(?:after breakfast|with breakfast)\\b.*")) return new int[]{9, 0};
        if (s.matches(".*\\b(?:morning|breakfast|wake up)\\b.*")) return new int[]{8, 0};
        if (s.matches(".*\\b(?:before lunch)\\b.*")) return new int[]{12, 30};
        if (s.matches(".*\\b(?:lunch|afternoon|noon)\\b.*")) return new int[]{14, 0};
        if (s.matches(".*\\b(?:before dinner)\\b.*")) return new int[]{19, 30};
        if (s.matches(".*\\b(?:evening)\\b.*")) return new int[]{18, 0};
        if (s.matches(".*\\b(?:dinner|night|bedtime|bed|sleep|tonight)\\b.*")) return new int[]{21, 0};
        return null;
    }

    private static void add(List<int[]> out, int h, int m) {
        for (int[] t : out) if (t[0] == h && t[1] == m) return;
        out.add(new int[]{h, m});
    }

    private static String blank(String s, Pattern p) {
        Matcher m = p.matcher(s);
        StringBuffer sb = new StringBuffer();
        while (m.find()) m.appendReplacement(sb, " ".repeat(m.group().length()));
        m.appendTail(sb);
        return sb.toString();
    }

    /** "8 AM", "8:30 PM", "12 noon", "12 midnight". */
    static String speak(int hour, int minute) {
        if (minute == 0 && hour == 12) return "12 noon";
        if (minute == 0 && hour == 0) return "12 midnight";
        int h = hour % 12 == 0 ? 12 : hour % 12;
        return h + (minute == 0 ? "" : String.format(Locale.ROOT, ":%02d", minute)) + (hour < 12 ? " AM" : " PM");
    }

    /** "காலை 8 மணி", "இரவு 9:30 மணி". */
    static String speakTa(int hour, int minute) {
        String period = hour >= 4 && hour < 12 ? "காலை" : hour >= 12 && hour < 16 ? "மதியம்" : hour >= 16 && hour < 19 ? "மாலை" : "இரவு";
        int h = hour % 12 == 0 ? 12 : hour % 12;
        return period + " " + h + (minute == 0 ? "" : String.format(Locale.ROOT, ":%02d", minute)) + " மணி";
    }

    /** 20261031 for 31 Oct 2026, in the phone's time zone. */
    static int dayKey(long millis) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(millis);
        return c.get(Calendar.YEAR) * 10000 + (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DAY_OF_MONTH);
    }

    /** The millis of {@code hour}:{@code minute} on the day {@code dayKey}. */
    static long at(int dayKey, int hour, int minute) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(dayKey / 10000, dayKey / 100 % 100 - 1, dayKey % 100, hour, minute, 0);
        return c.getTimeInMillis();
    }

    /**
     * The day a dose alarm firing at {@code now} belongs to: today, or yesterday when the alarm for a
     * late-night dose arrives after midnight (an alarm is never early, but Doze can make it late).
     */
    static int doseDay(long now, int hour, int minute) {
        int today = dayKey(now);
        return at(today, hour, minute) > now + 30 * MINUTE ? minusDays(today, 1) : today;
    }

    /** The day key {@code days} days before {@code dayKey}. */
    static int minusDays(int dayKey, int days) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(dayKey / 10000, dayKey / 100 % 100 - 1, dayKey % 100, 12, 0, 0);
        c.add(Calendar.DAY_OF_MONTH, -days);
        return dayKey(c.getTimeInMillis());
    }

    /** The next {@code hour}:{@code minute} strictly after {@code now}. */
    static long nextAt(long now, int hour, int minute) {
        Calendar at = Calendar.getInstance();
        at.setTimeInMillis(now);
        at.set(Calendar.HOUR_OF_DAY, hour);
        at.set(Calendar.MINUTE, minute);
        at.set(Calendar.SECOND, 0);
        at.set(Calendar.MILLISECOND, 0);
        if (at.getTimeInMillis() <= now) at.add(Calendar.DAY_OF_MONTH, 1);
        return at.getTimeInMillis();
    }

    private static final String[] DAYS_EN = {"Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"};
    private static final String[] DAYS_TA = {"ஞாயிறு", "திங்கள்", "செவ்வாய்", "புதன்", "வியாழன்", "வெள்ளி", "சனி"};

    /** "today", "yesterday" or the weekday name. */
    static String dayName(int dayKey, int today, boolean tamil) {
        if (dayKey == today) return tamil ? "இன்று" : "today";
        if (dayKey == minusDays(today, 1)) return tamil ? "நேற்று" : "yesterday";
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(at(dayKey, 12, 0));
        int i = c.get(Calendar.DAY_OF_WEEK) - 1;
        return tamil ? DAYS_TA[i] : DAYS_EN[i];
    }
}
