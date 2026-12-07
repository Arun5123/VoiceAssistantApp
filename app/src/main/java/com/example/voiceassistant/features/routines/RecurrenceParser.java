package com.example.voiceassistant.features.routines;

import com.example.voiceassistant.utils.TimeParser;

import java.util.Calendar;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads recurring reminders from English commands: "remind me to take my bp tablet every day at 8 am",
 * "every monday at 9 am remind me to submit the report", "remind me every month on the 5th to pay
 * rent", "remind me every weekday at 7 pm to call home", "remind me every 3 hours to stand up".
 */
public final class RecurrenceParser {
    private RecurrenceParser() {}

    /** A parsed request. {@code recurrence} has no time (hour -1) when none was spoken. */
    public static final class Result {
        public final Recurrence recurrence;
        public final String task;

        Result(Recurrence recurrence, String task) {
            this.recurrence = recurrence;
            this.task = task;
        }
    }

    private static final String DAY = "(?:sun|mon|tues|tue|wednes|wed|thurs|thu|fri|satur|sat)(?:day)?s?\\b";
    private static final String DAY_FULL = "(?:sun|mon|tues|wednes|thurs|fri|satur)days?\\b";
    private static final String DAY_LIST = DAY + "(?:\\s*(?:,|and|&)?\\s*" + DAY + ")*";
    private static final String NUM = "(\\d+|an?|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve"
            + "|fifteen|twenty|thirty|forty five|forty|half an?|half)";

    private static final Pattern REMIND = Pattern.compile("\\b(?:remind|reminder|reminders|reminding)\\b");
    private static final Pattern RECURRING_WORD = Pattern.compile("\\b(?:recurring|repeating|repeated)\\b");

    private static final Pattern INTERVAL = Pattern.compile(
            "\\b(?:every|each)\\s+(?:" + NUM + "\\s+)?(hours?|hrs?|minutes?|mins?)\\b"
                    + "|\\bevery\\s+half\\s+(?:an\\s+)?(hour)\\b|\\b(hourly)\\b");
    private static final Pattern WEEKDAYS = Pattern.compile(
            "\\b(?:(?:every|each|on|all)\\s+)?(?:week\\s?days?|working\\s+days?|work\\s+days?)\\b"
                    + "|\\bmonday\\s+(?:to|through|till|until)\\s+friday\\b");
    private static final Pattern WEEKENDS = Pattern.compile("\\b(?:(?:every|each|on|all)\\s+)?weekends?\\b");
    private static final Pattern DAYS_EVERY = Pattern.compile(
            "\\b(?:every|each|weekly\\s+on|every\\s+week\\s+on|on)\\s+(" + DAY_LIST + ")");
    private static final Pattern DAYS_PLURAL = Pattern.compile(
            "\\b(?:sun|mon|tues|wednes|thurs|fri|satur)days\\b");
    private static final Pattern WEEKLY = Pattern.compile("\\b(?:weekly|every\\s+week|each\\s+week|once\\s+a\\s+week)\\b");
    private static final Pattern MONTHLY = Pattern.compile(
            "\\b(?:monthly|every\\s+month|each\\s+month|once\\s+a\\s+month|of\\s+(?:every|each)\\s+month)\\b");
    private static final Pattern DAILY = Pattern.compile(
            "\\b(?:every\\s*day|each\\s+day|every\\s+single\\s+day|daily|all\\s+days|once\\s+a\\s+day|(?:every|each)\\s+(?:morning|afternoon|evening|night)s?|(?:morning|evening|night)ly)\\b");
    private static final Pattern DAYPART = Pattern.compile("\\b(morning|afternoon|evening|night|tonight)s?\\b");

    private static final Pattern DAY_OF_MONTH = Pattern.compile(
            "\\b(\\d{1,2})\\s*(?:st|nd|rd|th)\\b|\\bon\\s+(?:the\\s+)?(\\d{1,2})\\b(?!\\s*(?::|\\.\\d|[ap]\\.?\\s?m\\b|o'?\\s?clock|hours?|minutes?))"
                    + "|\\b(\\d{1,2})\\s+of\\s+(?:every|each|the)\\s+month\\b"
                    + "|\\b(first|second|third|fourth|fifth|sixth|seventh|eighth|ninth|tenth|fifteenth|twentieth|last)\\s+(?:day\\s+)?(?:of\\b)?");
    private static final String[] ORDINAL_WORDS = {"first", "second", "third", "fourth", "fifth", "sixth",
            "seventh", "eighth", "ninth", "tenth"};

    private static final Pattern AMPM = Pattern.compile("\\d\\s*(?:[:.\\s]\\d{2})?\\s*[ap]\\.?\\s?m\\b");
    private static final Pattern NOON = Pattern.compile("\\b(?:noon|midday|mid day)\\b");
    private static final Pattern MIDNIGHT = Pattern.compile("\\bmidnight\\b");
    private static final Pattern OCLOCK = Pattern.compile("\\b(\\d{1,2})(?:[:.](\\d{2}))?\\s*o'?\\s?clock\\b");
    private static final Pattern BARE_WITH_PART = Pattern.compile(
            "\\b(\\d{1,2})(?:[:.](\\d{2}))?\\s+(?:in\\s+the\\s+|at\\s+)?(?:morning|afternoon|evening|night)\\b"
                    + "|\\b(?:morning|afternoon|evening|night)\\s+(?:at\\s+)?(\\d{1,2})(?:[:.](\\d{2}))?\\b(?!\\s*(?:st|nd|rd|th|hours?|minutes?))");
    private static final Pattern BY_HOUR = Pattern.compile("\\bby\\s+(\\d{1,2})(?:[:.](\\d{2}))?\\b");

    /** True when the command asks for a repeating reminder (not a one-time one). */
    public static boolean isRecurringReminder(String command) {
        if (command == null) return false;
        String c = command.toLowerCase(Locale.ROOT);
        if (!REMIND.matcher(c).find()) return false;
        return hasRecurrence(c) || RECURRING_WORD.matcher(c).find();
    }

    /** Whether the text names a repetition ("every day", "on mondays", "every 3 hours", ...). */
    public static boolean hasRecurrence(String c) {
        return INTERVAL.matcher(c).find() || WEEKDAYS.matcher(c).find() || WEEKENDS.matcher(c).find()
                || DAYS_EVERY.matcher(c).find() && everyDays(c) != 0 || DAYS_PLURAL.matcher(c).find()
                || WEEKLY.matcher(c).find() || MONTHLY.matcher(c).find() || DAILY.matcher(c).find();
    }

    /**
     * Parses a command, using {@code original} (the untranslated utterance, may be Tamil) as a
     * fallback for the time. Null when no repetition is found.
     */
    public static Result parse(String command, String original, long now, java.util.TimeZone tz) {
        String c = command.toLowerCase(Locale.ROOT).trim();
        Recurrence r = recurrence(c, now, tz);
        if (r == null) return null;
        int[] time = clock(c);
        if (time == null && original != null && !original.equalsIgnoreCase(command)) {
            time = TimeParser.parseClockTime(original);
        }
        if (time != null) r = r.withTime(time[0], time[1]);
        else if (r.kind != Recurrence.Kind.INTERVAL) {
            int part = daypartHour(c);
            if (part >= 0) r = r.withTime(part, 0);
        }
        return new Result(r, task(c));
    }

    /** The repetition alone, with no time (hour -1); null when none is named. */
    static Recurrence recurrence(String c, long now, java.util.TimeZone tz) {
        Matcher m = INTERVAL.matcher(c);
        if (m.find()) {
            int minutes;
            if (m.group(3) != null) {
                minutes = 30;
            } else if (m.group(4) != null) {
                minutes = 60;
            } else {
                int n = number(m.group(1));
                boolean hours = m.group(2).startsWith("h");
                minutes = n == -30 ? (hours ? 30 : 1) : hours ? n * 60 : n;
            }
            return Recurrence.interval(minutes, -1, -1);
        }
        if (WEEKDAYS.matcher(c).find()) return Recurrence.weekly(Recurrence.MON_TO_FRI, -1, -1);
        int days = everyDays(c);
        if (days == 0 && DAYS_PLURAL.matcher(c).find()) days = dayMask(c);
        if (WEEKENDS.matcher(c).find()) days |= Recurrence.WEEKEND;
        if (days != 0) return Recurrence.weekly(days, -1, -1);
        Calendar today = Calendar.getInstance(tz);
        today.setTimeInMillis(now);
        if (MONTHLY.matcher(c).find()) {
            int dom = dayOfMonth(c);
            return Recurrence.monthly(dom > 0 ? dom : today.get(Calendar.DAY_OF_MONTH), -1, -1);
        }
        if (WEEKLY.matcher(c).find()) {
            int mask = dayMask(c);
            return Recurrence.weekly(mask != 0 ? mask : Recurrence.bit(today.get(Calendar.DAY_OF_WEEK)), -1, -1);
        }
        if (DAILY.matcher(c).find()) return Recurrence.daily(-1, -1);
        return null;
    }

    /** Days named right after "every"/"each"/"on", e.g. "every monday and thursday". */
    private static int everyDays(String c) {
        int mask = 0;
        Matcher m = DAYS_EVERY.matcher(c);
        while (m.find()) {
            String list = m.group(1);
            // "on monday" alone is a one-time date; "every"/"each"/"weekly" or a plural makes it repeat.
            String lead = c.substring(m.start(), m.start(1)).trim();
            if (lead.equals("on") && !DAYS_PLURAL.matcher(list).find()) continue;
            mask |= dayMask(list);
        }
        return mask;
    }

    static int dayMask(String text) {
        int mask = 0;
        String[][] names = {{"sun"}, {"mon"}, {"tue"}, {"wed"}, {"thu"}, {"fri"}, {"sat"}};
        for (int i = 0; i < names.length; i++) {
            if (Pattern.compile("\\b" + names[i][0] + "[a-z]*day").matcher(text).find()
                    || Pattern.compile("\\b" + names[i][0] + "\\b").matcher(text).find()) {
                mask |= 1 << i;
            }
        }
        return mask;
    }

    /** Day of the month (1-31), 31 for "last", or -1. */
    static int dayOfMonth(String c) {
        Matcher m = DAY_OF_MONTH.matcher(c);
        while (m.find()) {
            for (int g = 1; g <= 3; g++) {
                if (m.group(g) != null) {
                    int d = Integer.parseInt(m.group(g));
                    if (d >= 1 && d <= 31) return d;
                }
            }
            String w = m.group(4);
            if (w != null) {
                if (w.equals("last")) return 31;
                if (w.equals("fifteenth")) return 15;
                if (w.equals("twentieth")) return 20;
                for (int i = 0; i < ORDINAL_WORDS.length; i++) if (ORDINAL_WORDS[i].equals(w)) return i + 1;
            }
        }
        return -1;
    }

    /** {hour, minute} spoken in the command, or null. Bare hours are read sensibly (5 -> 5 PM). */
    public static int[] clock(String c) {
        if (NOON.matcher(c).find()) return new int[]{12, 0};
        if (MIDNIGHT.matcher(c).find()) return new int[]{0, 0};
        if (AMPM.matcher(c).find()) return TimeParser.parseClockTime(c);
        int[] t = null;
        Matcher m = BARE_WITH_PART.matcher(c);
        if (m.find()) {
            String h = m.group(1) != null ? m.group(1) : m.group(3);
            String min = m.group(1) != null ? m.group(2) : m.group(4);
            t = new int[]{Integer.parseInt(h), min != null ? Integer.parseInt(min) : 0};
        }
        if (t == null) {
            m = OCLOCK.matcher(c);
            if (m.find()) t = new int[]{Integer.parseInt(m.group(1)), m.group(2) != null ? Integer.parseInt(m.group(2)) : 0};
        }
        if (t == null) t = TimeParser.parseClockTime(c);
        if (t == null) {
            m = BY_HOUR.matcher(c);
            if (m.find()) t = new int[]{Integer.parseInt(m.group(1)), m.group(2) != null ? Integer.parseInt(m.group(2)) : 0};
        }
        if (t == null || t[0] > 23 || t[1] > 59) return null;
        int part = daypartHour(c);
        if (t[0] >= 1 && t[0] < 12) {
            if (part >= 12) t[0] += 12;
            else if (part < 0 && t[0] <= 6) t[0] += 12;   // "at 5" almost always means 5 PM
        } else if (t[0] == 12 && part == 21) {
            t[0] = 0;
        }
        return t;
    }

    /** Default hour for "every morning/afternoon/evening/night", or -1. */
    static int daypartHour(String c) {
        Matcher m = DAYPART.matcher(c);
        if (!m.find()) return -1;
        switch (m.group(1)) {
            case "morning": return 8;
            case "afternoon": return 14;
            case "evening": return 18;
            default: return 21;
        }
    }

    private static int number(String s) {
        if (s == null || s.equals("a") || s.equals("an")) return 1;
        if (s.startsWith("half")) return -30;
        // "every 99999999999 minutes" overflowed int (NumberFormatException); cap it, the feature rejects > 12 hours.
        if (s.matches("\\d+")) return s.length() > 5 ? 99999 : Integer.parseInt(s);
        switch (s) {
            case "one": return 1;
            case "two": return 2;
            case "three": return 3;
            case "four": return 4;
            case "five": return 5;
            case "six": return 6;
            case "seven": return 7;
            case "eight": return 8;
            case "nine": return 9;
            case "ten": return 10;
            case "eleven": return 11;
            case "twelve": return 12;
            case "fifteen": return 15;
            case "twenty": return 20;
            case "thirty": return 30;
            case "forty": return 40;
            case "forty five": return 45;
            default: return 1;
        }
    }

    // ------------------------------------------------------------------ task text

    private static final Pattern[] NOISE = {
            Pattern.compile("\\b(?:please|jarvis|kindly|can you|could you|would you|will you)\\b"),
            Pattern.compile("\\b(?:set|create|add|make|put)\\s+(?:up\\s+)?(?:an?\\s+)?(?:new\\s+)?(?:daily\\s+|weekly\\s+|monthly\\s+)?(?:recurring\\s+|repeating\\s+)?reminders?\\b"),
            Pattern.compile("\\b(?:a\\s+)?(?:recurring|repeating|repeated)\\s+reminders?\\b"),
            Pattern.compile("\\b(?:remind|reminder|reminders)\\s+me\\b|\\bremind\\b|\\breminders?\\b"),
            INTERVAL,
            Pattern.compile("\\b(?:from|starting(?:\\s+at)?)\\s+(?=\\d)"),
            Pattern.compile("\\b(?:on\\s+)?(?:the\\s+)?\\d{1,2}\\s*(?:st|nd|rd|th)\\s*(?:day\\s+)?(?:of\\s+(?:every|each|the)\\s+month)?(?=\\s|$)"),
            Pattern.compile("\\b(?:on\\s+)?(?:the\\s+)?(?:first|second|third|fourth|fifth|sixth|seventh|eighth|ninth|tenth|fifteenth|twentieth|last)\\s+(?:day\\s+)?of\\s+(?:every|each|the)\\s+month\\b"),
            Pattern.compile("\\b\\d{1,2}\\s+of\\s+(?:every|each|the)\\s+month\\b"),
            Pattern.compile("\\bon\\s+(?:the\\s+)?\\d{1,2}(?=\\s+(?:of|to|that|and)\\b|$)"),
            MONTHLY,
            WEEKDAYS,
            WEEKENDS,
            Pattern.compile("\\b(?:every|each|weekly\\s+on|every\\s+week\\s+on|on)\\s+" + DAY_LIST),
            Pattern.compile("\\b" + DAY_FULL),
            WEEKLY,
            DAILY,
            Pattern.compile("\\b(?:at|by|around)\\s+(?:\\d{1,2})(?:[:.\\s]\\d{2})?\\s*(?:[ap]\\.?\\s?m\\b\\.?|o'?\\s?clock\\b)?"),
            Pattern.compile("\\b\\d{1,2}(?:[:.\\s]\\d{2})?\\s*(?:[ap]\\.?\\s?m\\b\\.?|o'?\\s?clock\\b)"),
            Pattern.compile("\\b\\d{1,2}[:.]\\d{2}\\b"),
            Pattern.compile("\\b(?:at\\s+)?(?:noon|midday|midnight)\\b"),
            Pattern.compile("\\b\\d{1,2}(?:[:.]\\d{2})?\\s+(?:in\\s+the\\s+|at\\s+)?(?:morning|afternoon|evening|night)\\b"),
            Pattern.compile("\\b(?:morning|afternoon|evening|night)\\s+(?:at\\s+)?\\d{1,2}(?:[:.]\\d{2})?\\b(?!\\s*(?:st|nd|rd|th|hours?|minutes?))"),
            Pattern.compile("\\b(?:in\\s+the\\s+|at\\s+|every\\s+|each\\s+)?(?:morning|afternoon|evening|night)s?\\b"),
            Pattern.compile("\\bstarting\\s+(?:today|tomorrow|now)\\b"),
    };

    /** What to remind about, with the command words, repetition and time removed ("" if none). */
    static String task(String c) {
        String t = " " + c + " ";
        for (Pattern p : NOISE) t = p.matcher(t).replaceAll(" ");
        t = t.replaceAll("\\s+", " ").trim();
        // Leading/trailing glue left over: "me to", "to", "that", "about", "and".
        String prev;
        do {
            prev = t;
            t = t.replaceAll("^(?:me|to|that|about|of|for|and|so|i|should|also|again)\\b\\s*", "")
                    .replaceAll("\\s*\\b(?:to|that|and|about|at|on|from|starting|every|each|for)$", "")
                    .trim();
        } while (!t.equals(prev));
        return t;
    }

    /** "take my bp tablet" -> "take your BP tablet" for reading back to the user. */
    public static String forSpeech(String task) {
        if (task == null) return "";
        String[] words = task.trim().split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            String w = words[i];
            switch (w) {
                case "my": w = "your"; break;
                case "me": w = "you"; break;
                case "myself": w = "yourself"; break;
                case "mine": w = "yours"; break;
                case "i": w = "you"; break;
                case "am": if (i > 0 && words[i - 1].equals("i")) w = "are"; break;
                case "i'm": w = "you're"; break;
                default:
                    // Short vowel-less words are abbreviations: bp, emi, sms.
                    if (w.length() >= 2 && w.length() <= 3 && w.matches("[a-z]+") && !w.matches(".*[aeiouy].*")) {
                        w = w.toUpperCase(Locale.ROOT);
                    }
            }
            if (sb.length() > 0) sb.append(' ');
            sb.append(w);
        }
        return sb.toString();
    }
}
