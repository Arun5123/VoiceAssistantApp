package com.example.voiceassistant.features.vault;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dates as printed on Indian documents (day first: 14/03/2026, 14-03-26, 14.03.2026, 14-Mar-2026,
 * 14 March 2026, March 14, 2026, 2026-03-14) and as spoken ("14th of March 2027"), with OCR noise
 * such as "I4/O3/2O26" repaired.
 */
public final class DocDates {
    private DocDates() {}

    /** A date found in text, with where it was. */
    public static final class Found {
        public final LocalDate date;
        public final int start;
        public final int end;

        Found(LocalDate date, int start, int end) {
            this.date = date;
            this.start = start;
            this.end = end;
        }
    }

    private static final String MONTH = "(jan|feb|mar|apr|may|jun|jul|aug|sept?|oct|nov|dec)[a-z]*\\.?";
    private static final String D = "[0-9OoIlSB]";
    private static final Pattern NUMERIC_NOISY = Pattern.compile(
            "(?<![A-Za-z0-9])(" + D + "{1,2})(\\s?[/\\-.]\\s?)(" + D + "{1,2})(\\s?[/\\-.]\\s?)(" + D + "{4}|" + D + "{2})(?![A-Za-z0-9])");
    private static final Pattern NAMED_NOISY = Pattern.compile(
            "(?i)(?<![A-Za-z0-9])(" + D + "{1,2})((?:st|nd|rd|th)?(?:\\s*of)?[\\s\\-/.]*)"
                    + "((?:jan|feb|mar|apr|may|jun|jul|aug|sept?|oct|nov|dec)[a-z]*\\.?)"
                    + "([\\s\\-/.,]*)(" + D + "{4}|" + D + "{2})(?![A-Za-z0-9])");
    private static final Pattern DMY = Pattern.compile(
            "(?<![0-9])(\\d{1,2})\\s?[/\\-.]\\s?(\\d{1,2})\\s?[/\\-.]\\s?(\\d{4}|\\d{2})(?![0-9])");
    private static final Pattern YMD = Pattern.compile("(?<![0-9])(\\d{4})[/\\-.](\\d{1,2})[/\\-.](\\d{1,2})(?![0-9])");
    private static final Pattern D_MON_Y = Pattern.compile(
            "(?i)(?<![0-9])(\\d{1,2})(?:st|nd|rd|th)?(?:\\s*of)?[\\s\\-/.]*" + MONTH + "[\\s\\-/.,]*(\\d{4}|\\d{2})(?![0-9])");
    private static final Pattern MON_D_Y = Pattern.compile(
            "(?i)(?<![a-z])" + MONTH + "\\s*(\\d{1,2})(?:st|nd|rd|th)?,?\\s*(\\d{4})(?![0-9])");
    private static final Pattern D_MON = Pattern.compile("(?i)(?<![0-9])(\\d{1,2})(?:st|nd|rd|th)?(?:\\s*of)?\\s+" + MONTH + "(?![a-z])");
    private static final Pattern MON_D = Pattern.compile("(?i)(?<![a-z])" + MONTH + "\\s+(\\d{1,2})(?:st|nd|rd|th)?(?![0-9a-z])");

    /** Repairs digit look-alikes inside things that are shaped like dates. */
    static String repair(String text) {
        StringBuffer out = new StringBuffer();
        Matcher m = NUMERIC_NOISY.matcher(text);
        while (m.find()) {
            String all = m.group();
            if (OcrFix.digitCount(all) < 3) {
                m.appendReplacement(out, Matcher.quoteReplacement(all));
                continue;
            }
            String fixed = OcrFix.toDigits(m.group(1)) + m.group(2) + OcrFix.toDigits(m.group(3)) + m.group(4) + OcrFix.toDigits(m.group(5));
            m.appendReplacement(out, Matcher.quoteReplacement(fixed));
        }
        m.appendTail(out);
        StringBuffer out2 = new StringBuffer();
        Matcher n = NAMED_NOISY.matcher(out.toString());
        while (n.find()) {
            String fixed = OcrFix.toDigits(n.group(1)) + n.group(2) + n.group(3) + n.group(4) + OcrFix.toDigits(n.group(5));
            n.appendReplacement(out2, Matcher.quoteReplacement(fixed));
        }
        n.appendTail(out2);
        return out2.toString();
    }

    static int month(String name) {
        String m = name.toLowerCase(Locale.ROOT);
        String[] names = {"jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec"};
        for (int i = 0; i < names.length; i++) if (m.startsWith(names[i])) return i + 1;
        return -1;
    }

    static int year(String y) {
        int v = Integer.parseInt(y);
        if (y.length() == 2) v += v < 70 ? 2000 : 1900;
        return v;
    }

    private static LocalDate make(int y, int m, int d) {
        if (y < 1900 || y > 2100) return null;
        try {
            return LocalDate.of(y, m, d);
        } catch (DateTimeException e) {
            return null;
        }
    }

    /** Every date in the text, in reading order. */
    public static List<Found> all(String text) {
        List<Found> found = new ArrayList<>();
        if (text == null || text.isEmpty()) return found;
        String t = repair(text);
        boolean[] used = new boolean[t.length() + 1];
        Matcher m = D_MON_Y.matcher(t);
        while (m.find()) {
            LocalDate d = make(year(m.group(3)), month(m.group(2)), Integer.parseInt(m.group(1)));
            add(found, used, d, m.start(), m.end());
        }
        m = MON_D_Y.matcher(t);
        while (m.find()) {
            LocalDate d = make(year(m.group(3)), month(m.group(1)), Integer.parseInt(m.group(2)));
            add(found, used, d, m.start(), m.end());
        }
        m = YMD.matcher(t);
        while (m.find()) {
            LocalDate d = make(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
            add(found, used, d, m.start(), m.end());
        }
        m = DMY.matcher(t);
        while (m.find()) {
            int a = Integer.parseInt(m.group(1));
            int b = Integer.parseInt(m.group(2));
            int y = year(m.group(3));
            // Day first in India; "03/14/2026" can only be month first.
            LocalDate d = b > 12 && a <= 12 ? make(y, a, b) : make(y, b, a);
            add(found, used, d, m.start(), m.end());
        }
        found.sort((x, y) -> Integer.compare(x.start, y.start));
        return found;
    }

    private static void add(List<Found> found, boolean[] used, LocalDate d, int start, int end) {
        if (d == null) return;
        for (int i = start; i < end; i++) if (used[i]) return;
        for (int i = start; i < end; i++) used[i] = true;
        found.add(new Found(d, start, end));
    }

    /** The first date in the text, or null. */
    public static LocalDate first(String text) {
        List<Found> f = all(text);
        return f.isEmpty() ? null : f.get(0).date;
    }

    /** The latest date in the text, or null. */
    public static LocalDate latest(String text) {
        LocalDate best = null;
        for (Found f : all(text)) if (best == null || f.date.isAfter(best)) best = f.date;
        return best;
    }

    /**
     * The first date printed after a label ("Valid Till", "Date of Expiry") within {@code window}
     * characters (same line or the next), trying each place the label appears; null if none.
     */
    public static LocalDate after(String text, Pattern label, int window) {
        List<LocalDate> all = allAfter(text, label, window);
        return all.isEmpty() ? null : all.get(0);
    }

    /** The dates right after each appearance of the label (one per appearance). */
    public static List<LocalDate> allAfter(String text, Pattern label, int window) {
        List<LocalDate> out = new ArrayList<>();
        if (text == null) return out;
        String t = repair(text);
        Matcher m = label.matcher(t);
        while (m.find()) {
            String tail = t.substring(m.end(), Math.min(t.length(), m.end() + window));
            List<Found> f = all(tail);
            if (!f.isEmpty()) out.add(f.get(0).date);
        }
        return out;
    }

    /**
     * A date as the user says it: "14 March 2027", "March 14th 2027", "14th of March", "14/03/2027".
     * Without a year it's the next such day on or after {@code today}. Null if there's none.
     */
    public static LocalDate spoken(String text, LocalDate today) {
        LocalDate full = first(text);
        if (full != null) return full;
        if (text == null) return null;
        Matcher m = D_MON.matcher(text);
        int day = -1;
        int mon = -1;
        if (m.find()) {
            day = Integer.parseInt(m.group(1));
            mon = month(m.group(2));
        } else {
            m = MON_D.matcher(text);
            if (m.find()) {
                mon = month(m.group(1));
                day = Integer.parseInt(m.group(2));
            }
        }
        if (day < 1 || mon < 1) return null;
        LocalDate d = make(today.getYear(), mon, day);
        if (d == null) return null;
        return d.isBefore(today) ? make(today.getYear() + 1, mon, day) : d;
    }
}
