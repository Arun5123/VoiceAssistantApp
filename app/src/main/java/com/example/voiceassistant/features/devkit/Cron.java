package com.example.voiceassistant.features.devkit;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Cron in words and words in cron. Standard five fields (minute hour day-of-month month day-of-week);
 * a Quartz-style six-field expression with seconds first is read too. Pure Java.
 */
public final class Cron {
    private Cron() {}

    private static final String[] DOW_EN = {"Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"};
    private static final String[] DOW_TA = {"ஞாயிறு", "திங்கள்", "செவ்வாய்", "புதன்", "வியாழன்", "வெள்ளி", "சனி"};
    private static final String[] MON_EN = {"January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"};
    private static final String[] MON_TA = {"ஜனவரி", "பிப்ரவரி", "மார்ச்", "ஏப்ரல்", "மே", "ஜூன்", "ஜூலை", "ஆகஸ்ட்", "செப்டம்பர்", "அக்டோபர்", "நவம்பர்", "டிசம்பர்"};
    private static final String[] DOW_ABBR = {"sun", "mon", "tue", "wed", "thu", "fri", "sat"};
    private static final String[] MON_ABBR = {"jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec"};

    /** Pulls a cron expression out of a sentence: five or six fields made of digits, star, slash, comma, dash, names, or spoken forms. */
    public static String extract(String text) {
        String t = text.toLowerCase(Locale.ROOT)
                .replaceAll("\\b(?:asterisk|asterix|star)\\b", "*")
                .replaceAll("\\s*\\bslash\\b\\s*", "/")
                .replaceAll("\\s*\\bto\\b\\s*(?=\\d)", "-")
                .replaceAll("\\s*\\bdash\\b\\s*", "-")
                .replaceAll("\\s*\\bcomma\\b\\s*", ",");
        t = t.replaceAll("[\\s,]*,[\\s,]*", ",");
        String field = "(?:[0-9*?/,\\-]+|[a-z]{3}(?:[,\\-][a-z]{3})*)";
        Matcher m = Pattern.compile("(?<![\\w*/,\\-])((?:@\\w+)|(?:" + field + "(?: +" + field + "){4,5}))(?![\\w*/,\\-])").matcher(t);
        while (m.find()) {
            String cand = m.group(1).trim().replaceAll(" +", " ");
            if (cand.startsWith("@")) return cand;
            String[] f = cand.split(" ");
            if (f.length != 5 && f.length != 6) continue;
            // the minute field must be numeric-ish
            int minuteIx = f.length == 6 ? 1 : 0;
            if (!f[minuteIx].matches("[0-9*?/,\\-]+")) continue;
            return cand;
        }
        return null;
    }

    /** The expression as it is read out: "0 9 * * 1-5" is "0 9 star star 1 to 5". */
    public static String spoken(String expr) {
        return expr.replaceAll("(?<=[0-9a-z])-(?=[0-9a-z])", " to ").replace("*/", "star slash ").replace("*", "star").replace("/", " slash ").replace(",", " comma ")
                .replaceAll("\\s+", " ").trim();
    }

    private static int[] range(int field) {
        switch (field) {
            case 0: return new int[] {0, 59};
            case 1: return new int[] {0, 23};
            case 2: return new int[] {1, 31};
            case 3: return new int[] {1, 12};
            default: return new int[] {0, 7};
        }
    }

    private static int val(String s, int field) {
        String x = s.toLowerCase(Locale.ROOT);
        if (field == 3) for (int i = 0; i < 12; i++) if (MON_ABBR[i].equals(x)) return i + 1;
        if (field == 4) for (int i = 0; i < 7; i++) if (DOW_ABBR[i].equals(x)) return i;
        return Integer.parseInt(x);
    }

    private static boolean valid(String f, int field) {
        int[] r = range(field);
        for (String part : f.split(",")) {
            if (part.isEmpty()) return false;
            String[] step = part.split("/", -1);
            if (step.length > 2) return false;
            try {
                if (step.length == 2) {
                    if (Integer.parseInt(step[1]) < 1) return false;
                }
                String body = step[0];
                if (body.equals("*") || body.equals("?")) continue;
                if (body.contains("-")) {
                    String[] ab = body.split("-", -1);
                    if (ab.length != 2) return false;
                    int a = val(ab[0], field);
                    int b = val(ab[1], field);
                    if (a < r[0] || b > r[1] || a > b) return false;
                } else {
                    int a = val(body, field);
                    if (a < r[0] || a > r[1]) return false;
                }
            } catch (NumberFormatException e) {
                return false;
            }
        }
        return true;
    }

    /** A plain reading of the expression, or null when it is not valid cron. */
    public static Say explain(String expr) {
        if (expr == null) return null;
        String e = expr.trim().replaceAll("\\s+", " ");
        switch (e) {
            case "@yearly": case "@annually": return new Say("It runs once a year, at midnight on 1 January.", "ஆண்டுக்கு ஒருமுறை, ஜனவரி 1 நள்ளிரவில் இயங்கும்.");
            case "@monthly": return new Say("It runs once a month, at midnight on the 1st.", "மாதம் ஒருமுறை, 1-ஆம் தேதி நள்ளிரவில் இயங்கும்.");
            case "@weekly": return new Say("It runs once a week, at midnight on Sunday.", "வாரம் ஒருமுறை, ஞாயிறு நள்ளிரவில் இயங்கும்.");
            case "@daily": case "@midnight": return new Say("It runs every day at midnight.", "தினமும் நள்ளிரவில் இயங்கும்.");
            case "@hourly": return new Say("It runs at the start of every hour.", "ஒவ்வொரு மணி நேரத் தொடக்கத்திலும் இயங்கும்.");
            case "@reboot": return new Say("It runs once, when the machine starts.", "கணினி தொடங்கும்போது ஒருமுறை இயங்கும்.");
            default:
        }
        String[] f = e.split(" ");
        String quartzNote = "";
        String quartzNoteTa = "";
        if (f.length == 6) {
            if (!f[0].equals("0")) return null;
            quartzNote = " This looks like Quartz style, with a seconds field first.";
            quartzNoteTa = " இது Quartz வடிவம் போல உள்ளது; முதலில் விநாடி field.";
            f = new String[] {f[1], f[2], f[3], f[4], f[5]};
        }
        if (f.length != 5) return null;
        for (int i = 0; i < 5; i++) if (!valid(f[i], i)) return null;
        Say time = timePart(f[0], f[1]);
        Say day = dayPart(f[2], f[3], f[4]);
        String en = "It runs " + time.en + (day.en.isEmpty() ? "" : ", " + day.en) + ".";
        String ta = time.ta + (day.ta.isEmpty() ? "" : ", " + day.ta) + " இயங்கும்.";
        if (!f[2].equals("*") && !f[2].equals("?") && !f[4].equals("*") && !f[4].equals("?")) {
            en += " Note: when both the day of the month and the weekday are set, cron runs on either match.";
            ta += " கவனிக்க: நாள் மற்றும் வார நாள் இரண்டும் இருந்தால், ஏதேனும் ஒன்று பொருந்தினால் இயங்கும்.";
        }
        return new Say(en + quartzNote, ta + quartzNoteTa);
    }

    private static boolean isNum(String s) {
        return s.matches("\\d+");
    }

    private static boolean isStar(String s) {
        return s.equals("*") || s.equals("?");
    }

    static String clock12(int h, int m) {
        int h12 = h % 12 == 0 ? 12 : h % 12;
        return h12 + ":" + String.format(Locale.ROOT, "%02d", m) + (h < 12 ? " AM" : " PM");
    }

    private static Say timePart(String min, String hour) {
        if (isStar(min) && isStar(hour)) return new Say("every minute", "ஒவ்வொரு நிமிடமும்");
        if (min.matches("\\*/\\d+") && isStar(hour)) {
            int n = Integer.parseInt(min.substring(2));
            return new Say("every " + n + " minutes", "ஒவ்வொரு " + n + " நிமிடத்துக்கும்");
        }
        if (isNum(min) && isStar(hour)) return new Say("at minute " + min + " of every hour", "ஒவ்வொரு மணி நேரத்திலும் " + min + "-ஆம் நிமிடத்தில்");
        if (isNum(min) && isNum(hour)) {
            String c = clock12(Integer.parseInt(hour), Integer.parseInt(min));
            return new Say("at " + c, c + "-க்கு");
        }
        if (isNum(min) && hour.matches("\\*/\\d+")) {
            int n = Integer.parseInt(hour.substring(2));
            return new Say("at minute " + min + " of every " + ordinalHour(n) + " hour", "ஒவ்வொரு " + n + " மணி நேரத்திலும் " + min + "-ஆம் நிமிடத்தில்");
        }
        if (isNum(min) && hour.matches("[\\d,]+")) {
            List<String> en = new ArrayList<>();
            for (String h : hour.split(",")) en.add(clock12(Integer.parseInt(h), Integer.parseInt(min)));
            String j = joinAnd(en, "and");
            return new Say("at " + j, joinAnd(en, "மற்றும்") + "-க்கு");
        }
        if (hour.matches("\\d+-\\d+") && (isStar(min) || min.matches("\\*/\\d+") || isNum(min))) {
            String[] r = hour.split("-");
            int a = Integer.parseInt(r[0]);
            int b = Integer.parseInt(r[1]);
            String every = isStar(min) ? "every minute" : isNum(min) ? "at minute " + min + " of every hour" : "every " + min.substring(2) + " minutes";
            String everyTa = isStar(min) ? "ஒவ்வொரு நிமிடமும்" : isNum(min) ? "ஒவ்வொரு மணியிலும் " + min + "-ஆம் நிமிடம்" : "ஒவ்வொரு " + min.substring(2) + " நிமிடத்துக்கும்";
            return new Say(every + " from " + clock12(a, 0) + " to " + clock12(b, isNum(min) ? Integer.parseInt(min) : 59),
                    everyTa + " " + clock12(a, 0) + " முதல் " + clock12(b, isNum(min) ? Integer.parseInt(min) : 59) + " வரை");
        }
        return new Say("with minute " + min + " and hour " + hour, "நிமிடம் " + min + ", மணி " + hour + " உடன்");
    }

    private static String ordinalHour(int n) {
        return n == 1 ? "" : n == 2 ? "second" : n == 3 ? "third" : n == 4 ? "fourth" : n == 6 ? "sixth" : n == 8 ? "eighth" : n == 12 ? "twelfth" : n + "th";
    }

    private static String joinAnd(List<String> items, String and) {
        if (items.size() == 1) return items.get(0);
        return String.join(", ", items.subList(0, items.size() - 1)) + " " + and + " " + items.get(items.size() - 1);
    }

    private static Say dayPart(String dom, String month, String dow) {
        List<String> en = new ArrayList<>();
        List<String> ta = new ArrayList<>();
        if (isStar(dom) && isStar(dow)) {
            en.add("every day");
            ta.add("தினமும்");
        } else {
            if (!isStar(dow)) {
                Say d = dowSay(dow);
                en.add(d.en);
                ta.add(d.ta);
            }
            if (!isStar(dom)) {
                Say d = domSay(dom);
                en.add(d.en);
                ta.add(d.ta);
            }
        }
        if (!isStar(month)) {
            Say m = monthSay(month);
            en.add(m.en);
            ta.add(m.ta);
        }
        return new Say(String.join(", and ", en), String.join(", மற்றும் ", ta));
    }

    private static int dowIndex(String s) {
        int v = val(s, 4);
        return v == 7 ? 0 : v;
    }

    private static Say dowSay(String f) {
        if (f.matches("(?:\\d|[a-z]{3})-(?:\\d|[a-z]{3})") ) {
            String[] r = f.split("-");
            int a = dowIndex(r[0]);
            int b = dowIndex(r[1]);
            if (a == 1 && b == 5) return new Say("Monday to Friday", "திங்கள் முதல் வெள்ளி வரை");
            return new Say(DOW_EN[a] + " to " + DOW_EN[b], DOW_TA[a] + " முதல் " + DOW_TA[b] + " வரை");
        }
        List<String> en = new ArrayList<>();
        List<String> ta = new ArrayList<>();
        for (String p : f.split(",")) {
            if (p.matches("(?:\\d|[a-z]{3})")) {
                en.add(DOW_EN[dowIndex(p)]);
                ta.add(DOW_TA[dowIndex(p)]);
            } else if (p.matches("(?:\\d|[a-z]{3})-(?:\\d|[a-z]{3})")) {
                Say s = dowSay(p);
                en.add(s.en);
                ta.add(s.ta);
            } else {
                en.add("weekday " + p);
                ta.add("வார நாள் " + p);
            }
        }
        return new Say("on " + joinAnd(en, "and"), joinAnd(ta, "மற்றும்") + " அன்று");
    }

    private static Say domSay(String f) {
        if (f.matches("\\d+")) return new Say("on day " + f + " of the month", "மாதத்தின் " + f + "-ஆம் நாள்");
        if (f.matches("\\*/\\d+")) return new Say("every " + f.substring(2) + " days", "ஒவ்வொரு " + f.substring(2) + " நாளுக்கும்");
        if (f.matches("[\\d,]+")) return new Say("on days " + joinAnd(java.util.Arrays.asList(f.split(",")), "and") + " of the month", "மாதத்தின் " + f + " நாட்களில்");
        if (f.matches("\\d+-\\d+")) return new Say("on days " + f.replace("-", " to ") + " of the month", "மாதத்தின் " + f + " நாட்களில்");
        return new Say("on days " + f + " of the month", "மாதத்தின் " + f + " நாட்களில்");
    }

    private static Say monthSay(String f) {
        List<String> en = new ArrayList<>();
        List<String> ta = new ArrayList<>();
        if (f.matches("\\*/\\d+")) return new Say("every " + f.substring(2) + " months", "ஒவ்வொரு " + f.substring(2) + " மாதத்துக்கும்");
        for (String p : f.split(",")) {
            if (p.contains("-")) {
                String[] r = p.split("-");
                int a = val(r[0], 3);
                int b = val(r[1], 3);
                en.add(MON_EN[a - 1] + " to " + MON_EN[b - 1]);
                ta.add(MON_TA[a - 1] + " முதல் " + MON_TA[b - 1] + " வரை");
            } else {
                int a = val(p, 3);
                en.add(MON_EN[a - 1]);
                ta.add(MON_TA[a - 1]);
            }
        }
        return new Say("in " + joinAnd(en, "and"), joinAnd(ta, "மற்றும்") + " மாதத்தில்");
    }

    // ------------------------------------------------------------------ words to cron

    /**
     * "every weekday at 9 am", "every 15 minutes", "every monday at 8:30", "daily at 2 am", "first of every month at midnight".
     * Returns the five-field expression or null.
     */
    public static String build(String words) {
        String t = " " + words.toLowerCase(Locale.ROOT).replace("a.m.", "am").replace("p.m.", "pm").replaceAll("\\s+", " ") + " ";
        Matcher m = Pattern.compile("every (\\d+) minutes?").matcher(t);
        if (m.find()) return "*/" + Integer.parseInt(m.group(1)) + " * * * *";
        if (t.contains(" every minute ")) return "* * * * *";
        m = Pattern.compile("every (\\d+) hours?").matcher(t);
        if (m.find()) return "0 */" + Integer.parseInt(m.group(1)) + " * * *";
        int[] hm = clock(t);
        int hour = hm == null ? 0 : hm[0];
        int minute = hm == null ? 0 : hm[1];
        if (hm == null && (t.contains(" every hour ") || t.contains(" hourly "))) return "0 * * * *";
        if (hm == null && !t.contains("midnight")) {
            if (!t.contains(" every ") && !t.contains(" daily ") && !t.contains(" weekly ") && !t.contains(" monthly ")) return null;
            if (t.contains(" every hour ") || t.contains(" hourly ")) return "0 * * * *";
        }
        String time = minute + " " + hour;
        if (t.contains("weekday")) return time + " * * 1-5";
        if (t.contains("weekend")) return time + " * * 6,0";
        String[] days = {"sunday", "monday", "tuesday", "wednesday", "thursday", "friday", "saturday"};
        List<String> found = new ArrayList<>();
        for (int i = 0; i < 7; i++) if (t.contains(days[i])) found.add(String.valueOf(i));
        if (!found.isEmpty()) return time + " * * " + String.join(",", found);
        m = Pattern.compile("(?:first|1st) of (?:every|each|the) month").matcher(t);
        if (m.find() || t.contains(" monthly ")) return time + " 1 * *";
        m = Pattern.compile("(?:on )?the (\\d{1,2})(?:st|nd|rd|th)? of (?:every|each) month").matcher(t);
        if (m.find()) return time + " " + Integer.parseInt(m.group(1)) + " * *";
        if (t.contains(" every day ") || t.contains(" daily ") || t.contains(" each day ") || t.contains("midnight") || hm != null) return time + " * * *";
        return null;
    }

    private static int[] clock(String t) {
        Matcher m = Pattern.compile("\\b(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm|a m|p m)\\b").matcher(t);
        if (m.find()) {
            int h = Integer.parseInt(m.group(1));
            int min = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
            boolean pm = m.group(3).startsWith("p");
            if (h < 1 || h > 12 || min > 59) return null;
            if (pm && h != 12) h += 12;
            if (!pm && h == 12) h = 0;
            return new int[] {h, min};
        }
        if (t.contains("midnight")) return new int[] {0, 0};
        if (t.contains(" noon ")) return new int[] {12, 0};
        m = Pattern.compile("\\bat (\\d{1,2})(?::(\\d{2}))?\\b").matcher(t);
        if (m.find()) {
            int h = Integer.parseInt(m.group(1));
            int min = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
            if (h > 23 || min > 59) return null;
            return new int[] {h, min};
        }
        return null;
    }
}
