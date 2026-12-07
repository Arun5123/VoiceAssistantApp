package com.example.voiceassistant.features.followups;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.time.temporal.WeekFields;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the deadline in a promise, in English, Tanglish or Tamil script: "today", "tonight",
 * "tomorrow", "naalaiku", "நாளைக்கு", "day after tomorrow", "by Friday", "next Monday", "velli",
 * "வெள்ளி", "by 5th", "on the 12th of December", "5/11", "5aam thethi", "next week", "this week",
 * "weekend", "month end", "next month", "in 2 days", "in an hour", "by 5 pm", "at 6:30",
 * "5 manikku", "evening", "asap", "later". Pure Java, so it is unit-tested with a fixed "now".
 */
public final class DueParser {
    private DueParser() {}

    /** A bare day means "by that evening". */
    static final LocalTime DAY_END = LocalTime.of(19, 0);

    private static final String B = "(?<![\\p{L}\\p{N}])";
    private static final String E = "(?![\\p{L}\\p{N}])";

    private static final Pattern REL = Pattern.compile(B + "(?:in|within|after|in the next|within the next)\\s+"
            + "(\\d+|a|an|one|two|three|four|five|six|seven|ten|half an?|a couple of|couple of)\\s*"
            + "(mins?|minutes?|hours?|hrs?|days?|weeks?)" + E);
    private static final Pattern REL_TANGLISH = Pattern.compile(B + "(\\d{1,3})\\s*(naal|naala|naalla|naalil|naalula|days? ?la|days? ?le"
            + "|days? ?kulla|mani neram|hours? ?la|hours? ?kulla|நாளில்|நாளுக்குள்|நாள்ல|மணி நேரத்தில்)(?![a-z])");

    private static final Pattern DAY_AFTER = Pattern.compile(B + "(day after tomorrow|day after tmrw|naalai maru ?naal|nalai maru ?nal"
            + "|naalanniku|nalanniku)" + E + "|நாளை மறுநாள்|நாளன்னைக்கு");
    private static final Pattern TOMORROW = Pattern.compile(B + "(tomorrow|tmrw|tmr|tomo|tommorow|tommorrow|tomorow|2moro|2mrw"
            + "|naalaik?ku|nalaik?ku|naalaiki|nalaiki|naalai|nalai)" + E + "|நாளைக்கு|நாளை");
    private static final Pattern TODAY = Pattern.compile(B + "(today|tonight|tonite|this evening|this afternoon|this morning"
            + "|innaik?ku|innik?ku|inniki|indru|eod|end of (the )?day)" + E + "|இன்னைக்கு|இன்றைக்கு|இன்று|இன்னிக்கு");
    private static final Pattern NEXT_WEEK = Pattern.compile(B + "(next week|next wk|adh?utha vaaram|aduththa vaaram|adh?utha week)" + E
            + "|அடுத்த வாரம்");
    private static final Pattern THIS_WEEK = Pattern.compile(B + "(this week|end of (the |this )?week|within (the|this) week|week end of"
            + "|indha vaaram|inda vaaram|intha vaaram)" + E + "|இந்த வாரம்");
    private static final Pattern WEEKEND = Pattern.compile(B + "(weekend|week end)" + E);
    private static final Pattern MONTH_END = Pattern.compile(B + "(end of (the |this )?month|month end|monthend|before the month ends"
            + "|masa kadaisi|maasa kadaisi)" + E + "|மாத கடைசி|மாசக் கடைசி");
    private static final Pattern NEXT_MONTH = Pattern.compile(B + "(next month|adh?utha maasam|adh?utha month)" + E + "|அடுத்த மாதம்|அடுத்த மாசம்");

    private static final String[][] WEEKDAYS = {
            {"monday", "thingal", "thinkal", "திங்கள்", "திங்கட்கிழமை"},
            {"tuesday", "sevvai", "chevvai", "செவ்வாய்"},
            {"wednesday", "budhan", "puthan", "bhudhan", "budhan", "புதன்"},
            {"thursday", "viyazhan", "vyazhan", "viyalan", "vyalan", "வியாழன்", "வியாழக்கிழமை"},
            {"friday", "velli", "வெள்ளி"},
            {"saturday", "sani", "shani", "சனி"},
            {"sunday", "nyayiru", "gnayiru", "nyayitru", "ஞாயிறு", "ஞாயிற்றுக்கிழமை"},
    };
    private static final String[] WEEKDAY_SHORT = {"mon", "tue|tues", "wed", "thu|thur|thurs", "fri", "sat", "sun"};

    private static final String MONTHS = "jan|january|feb|february|mar|march|apr|april|may|jun|june|jul|july|aug|august"
            + "|sep|sept|september|oct|october|nov|november|dec|december";
    private static final Pattern DAY_MONTH = Pattern.compile(B + "(\\d{1,2})\\s?(?:st|nd|rd|th)?\\s+(?:of\\s+)?(" + MONTHS + ")" + E);
    private static final Pattern MONTH_DAY = Pattern.compile(B + "(" + MONTHS + ")\\s+(\\d{1,2})(?:st|nd|rd|th)?" + E);
    private static final Pattern ORDINAL = Pattern.compile(B + "(\\d{1,2})\\s?(st|nd|rd|th)" + E);
    private static final Pattern SLASH = Pattern.compile(B + "(\\d{1,2})[/-](\\d{1,2})(?:[/-](\\d{2,4}))?" + E);
    private static final Pattern DATE_WORD = Pattern.compile(B + "(\\d{1,2})\\s?(?:aam|am|ம்|ஆம்)?\\s?(?:date|thethi|theti|thedhi|tharikku|தேதி)"
            + "|" + B + "date\\s(\\d{1,2})" + E);

    private static final Pattern CLOCK = Pattern.compile(B + "(\\d{1,2})[:.](\\d{2})\\s?(am|pm|a m|p m)?" + E);
    private static final Pattern AMPM = Pattern.compile(B + "(\\d{1,2})\\s?(am|pm|a m|p m)" + E);
    private static final Pattern OCLOCK = Pattern.compile(B + "(\\d{1,2})\\s?(o'?clock|oclock|o clock|manikku|manikkulla|manikulla"
            + "|maniku|mani|மணிக்குள்|மணிக்கு|மணி)");
    private static final Pattern AT_HOUR = Pattern.compile(B + "(?:at|by|before|around|till|until|latest by)\\s(\\d{1,2})" + E
            + "(?!\\s?(?:st|nd|rd|th|days?|hours?|hrs?|mins?|minutes?|weeks?|naal|/|-))");

    private static final Pattern NOON = Pattern.compile(B + "(noon|midday|mid day)" + E);
    private static final Pattern AFTERNOON = Pattern.compile(B + "(afternoon|madhiyam|mathiyam|lunch)" + E + "|மதியம்");
    private static final Pattern EVENING = Pattern.compile(B + "(evening|eve|eod|end of (the )?day|saayangalam|sayangalam|saayankalam)" + E
            + "|சாயங்காலம்|மாலை");
    private static final Pattern NIGHT = Pattern.compile(B + "(night|tonight|tonite|nite|raathiri|rathiri|raatri)" + E + "|இரவு|ராத்திரி");
    private static final Pattern MORNING = Pattern.compile(B + "(morning|kaalai|kaalaila|kalaila|kaalaiyila)" + E + "|காலை");

    private static final Pattern ASAP = Pattern.compile(B + "(asap|right away|right now|now itself|immediately|udane|udanae|in a few minutes)" + E
            + "|உடனே");
    private static final Pattern SOON = Pattern.compile(B + "(soon|shortly|later|in a bit|in a while|in some time|konja neram|konjam neram"
            + "|apram|aprom|apparam|appuram|aprm)" + E + "|அப்புறம்|கொஞ்ச நேரத்தில்|கொஞ்ச நேரம்");

    /** The deadline in {@code text}, or null when it names no time at all. */
    public static Due parse(String text, LocalDateTime now) {
        if (text == null) return null;
        String t = normalize(text);
        if (t.isEmpty()) return null;
        LocalDate today = now.toLocalDate();

        Matcher rel = REL.matcher(t);
        if (rel.find()) {
            int n = amount(rel.group(1));
            String unit = rel.group(2);
            boolean half = rel.group(1).startsWith("half");
            if (unit.startsWith("min")) return new Due(now.plusMinutes(n), true, false);
            if (unit.startsWith("h")) return new Due(half ? now.plusMinutes(30) : now.plusHours(n), true, false);
            LocalDate d = unit.startsWith("w") ? today.plusWeeks(n) : today.plusDays(n);
            return withTime(d, timeOf(t), now, true);
        }
        Matcher relT = REL_TANGLISH.matcher(t);
        if (relT.find()) {
            int n = Integer.parseInt(relT.group(1));
            String unit = relT.group(2);
            if (unit.contains("mani") || unit.contains("hour") || unit.contains("மணி")) return new Due(now.plusHours(n), true, false);
            return withTime(today.plusDays(n), timeOf(t), now, true);
        }

        LocalDate date = dateOf(t, today);
        LocalTime time = timeOf(t);
        if (date == null && time == null) {
            if (ASAP.matcher(t).find()) return new Due(now.plusHours(1), true, true);
            if (SOON.matcher(t).find()) return new Due(now.plusHours(3), true, true);
            return null;
        }
        if (date == null) {
            LocalDateTime at = today.atTime(time);
            if (!at.isAfter(now)) at = at.plusDays(1);
            return new Due(at, true, false);
        }
        return withTime(date, time, now, date.equals(today));
    }

    private static Due withTime(LocalDate date, LocalTime time, LocalDateTime now, boolean mayBeToday) {
        LocalDateTime at = date.atTime(time != null ? time : DAY_END);
        if (!at.isAfter(now)) {
            // "today" said at 8 PM, or "by 5 pm today" at 6 PM: give it a couple of hours.
            at = now.plusHours(2).withSecond(0).withNano(0);
        }
        return new Due(at, time != null, false);
    }

    /** The day named in {@code t} (normalized), or null. */
    static LocalDate dateOf(String t, LocalDate today) {
        if (DAY_AFTER.matcher(t).find()) return today.plusDays(2);
        if (TOMORROW.matcher(t).find()) return today.plusDays(1);
        if (NEXT_WEEK.matcher(t).find()) return today.with(TemporalAdjusters.next(DayOfWeek.MONDAY)).plusDays(4);
        if (MONTH_END.matcher(t).find()) return today.with(TemporalAdjusters.lastDayOfMonth());
        if (NEXT_MONTH.matcher(t).find()) return today.withDayOfMonth(1).plusMonths(1).plusDays(6);
        if (THIS_WEEK.matcher(t).find()) {
            return today.getDayOfWeek().getValue() <= 5 ? today.with(TemporalAdjusters.nextOrSame(DayOfWeek.FRIDAY)) : today;
        }
        if (WEEKEND.matcher(t).find()) {
            return today.getDayOfWeek() == DayOfWeek.SUNDAY ? today : today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY));
        }
        LocalDate d = calendarDate(t, today);
        if (d != null) return d;
        d = weekday(t, today);
        if (d != null) return d;
        if (TODAY.matcher(t).find()) return today;
        return null;
    }

    private static LocalDate weekday(String t, LocalDate today) {
        for (int i = 0; i < 7; i++) {
            DayOfWeek dow = DayOfWeek.of(i + 1);
            for (String name : WEEKDAYS[i]) {
                Matcher m = Pattern.compile("(?:(next|this|coming)\\s)?" + (isLatin(name) ? B + name + "(?:kizhamai|kilamai)?" + E : name)).matcher(t);
                if (m.find()) return onWeekday(today, dow, "next".equals(m.group(1)));
            }
            Matcher m = Pattern.compile(B + "(by|on|before|till|until|next|this|coming)\\s(?:" + WEEKDAY_SHORT[i] + ")" + E).matcher(t);
            if (m.find()) return onWeekday(today, dow, "next".equals(m.group(1)));
        }
        return null;
    }

    /** The coming {@code dow} (today counts); "next Friday" said early in a week means the week after. */
    static LocalDate onWeekday(LocalDate today, DayOfWeek dow, boolean next) {
        LocalDate coming = today.with(TemporalAdjusters.nextOrSame(dow));
        if (!next) return coming;
        if (coming.equals(today)) return today.plusWeeks(1);
        WeekFields wf = WeekFields.ISO;
        boolean sameWeek = coming.get(wf.weekOfWeekBasedYear()) == today.get(wf.weekOfWeekBasedYear())
                && coming.get(wf.weekBasedYear()) == today.get(wf.weekBasedYear());
        return sameWeek ? coming.plusWeeks(1) : coming;
    }

    private static LocalDate calendarDate(String t, LocalDate today) {
        Matcher m = DAY_MONTH.matcher(t);
        if (m.find()) return dayInMonth(today, Integer.parseInt(m.group(1)), month(m.group(2)));
        m = MONTH_DAY.matcher(t);
        if (m.find()) return dayInMonth(today, Integer.parseInt(m.group(2)), month(m.group(1)));
        m = SLASH.matcher(t);
        if (m.find()) {
            int d = Integer.parseInt(m.group(1));
            int mo = Integer.parseInt(m.group(2));
            if (d >= 1 && d <= 31 && mo >= 1 && mo <= 12) return dayInMonth(today, d, mo);
        }
        m = ORDINAL.matcher(t);
        if (m.find()) return dayOfMonth(today, Integer.parseInt(m.group(1)));
        m = DATE_WORD.matcher(t);
        if (m.find()) return dayOfMonth(today, Integer.parseInt(m.group(1) != null ? m.group(1) : m.group(2)));
        return null;
    }

    /** The next {@code day} of a month: this month unless it has passed. */
    static LocalDate dayOfMonth(LocalDate today, int day) {
        if (day < 1 || day > 31) return null;
        LocalDate first = today.withDayOfMonth(1);
        LocalDate d = clamp(first, day);
        if (d.isBefore(today)) d = clamp(first.plusMonths(1), day);
        return d;
    }

    private static LocalDate dayInMonth(LocalDate today, int day, int month) {
        if (day < 1 || day > 31 || month < 1) return null;
        LocalDate d = clamp(LocalDate.of(today.getYear(), month, 1), day);
        if (d.isBefore(today)) d = clamp(LocalDate.of(today.getYear() + 1, month, 1), day);
        return d;
    }

    private static LocalDate clamp(LocalDate firstOfMonth, int day) {
        return firstOfMonth.withDayOfMonth(Math.min(day, firstOfMonth.lengthOfMonth()));
    }

    private static int month(String name) {
        String[] names = {"jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec"};
        for (int i = 0; i < names.length; i++) if (name.startsWith(names[i])) return i + 1;
        return -1;
    }

    /** The clock time named in {@code t}, or null. */
    static LocalTime timeOf(String t) {
        boolean pmHint = EVENING.matcher(t).find() || NIGHT.matcher(t).find() || AFTERNOON.matcher(t).find();
        boolean amHint = MORNING.matcher(t).find();
        Matcher m = CLOCK.matcher(t);
        if (m.find()) return clock(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), m.group(3), pmHint, amHint);
        m = AMPM.matcher(t);
        if (m.find()) return clock(Integer.parseInt(m.group(1)), 0, m.group(2), pmHint, amHint);
        m = OCLOCK.matcher(t);
        if (m.find()) return clock(Integer.parseInt(m.group(1)), 0, null, pmHint, amHint);
        m = AT_HOUR.matcher(t);
        if (m.find()) {
            int h = Integer.parseInt(m.group(1));
            if (h >= 1 && h <= 12) return clock(h, 0, null, pmHint, amHint);
        }
        if (NOON.matcher(t).find()) return LocalTime.NOON;
        if (NIGHT.matcher(t).find()) return LocalTime.of(21, 0);
        if (EVENING.matcher(t).find()) return DAY_END;
        if (AFTERNOON.matcher(t).find()) return LocalTime.of(15, 0);
        if (MORNING.matcher(t).find()) return LocalTime.NOON;
        return null;
    }

    private static LocalTime clock(int h, int min, String ampm, boolean pmHint, boolean amHint) {
        if (h > 23 || min > 59) return null;
        if (ampm != null) {
            boolean pm = ampm.startsWith("p");
            if (pm && h < 12) h += 12;
            if (!pm && h == 12) h = 0;
        } else if (h < 12) {
            if (pmHint) h += 12;
            else if (!amHint && h <= 7) h += 12; // "by 5" means 5 PM
        }
        return h > 23 ? null : LocalTime.of(h, min);
    }

    private static int amount(String word) {
        switch (word) {
            case "a": case "an": case "one": return 1;
            case "two": case "a couple of": case "couple of": return 2;
            case "three": return 3;
            case "four": return 4;
            case "five": return 5;
            case "six": return 6;
            case "seven": return 7;
            case "ten": return 10;
            default:
                if (word.startsWith("half")) return 0;
                try {
                    return Integer.parseInt(word);
                } catch (NumberFormatException e) {
                    return 1;
                }
        }
    }

    private static boolean isLatin(String s) {
        return s.matches("[a-z ]+");
    }

    /** Lower case, curly quotes straightened, punctuation (except ':' '.' '/' between digits) to spaces. */
    static String normalize(String text) {
        String t = text.toLowerCase(Locale.ROOT).replace('’', '\'').replace('‘', '\'');
        t = t.replaceAll("(?<=\\d)[.](?=\\d)", ":");
        t = t.replaceAll("[^\\p{L}\\p{M}\\p{N}:/' -]", " ").replaceAll("(?<!\\d)[:/]|[:/](?!\\d)", " ");
        return t.replaceAll("\\s+", " ").trim();
    }
}
