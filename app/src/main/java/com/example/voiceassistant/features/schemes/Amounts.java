package com.example.voiceassistant.features.schemes;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Spoken money and time spans: "1 lakh", "one and a half lakhs", "50 thousand", "for 18 months". Pure Java. */
public final class Amounts {
    private Amounts() {}

    private static final String WORDS = "a|an|one|two|three|four|five|six|seven|eight|nine|ten|fifteen|twenty|twenty five|thirty|forty|fifty|half a";
    private static final Pattern UNIT = Pattern.compile("\\b(\\d+(?:\\.\\d+)?|" + WORDS + ")(?: and a half)? ?(lakhs?|lacs?|crores?|thousand|k)\\b");
    private static final Pattern HALF = Pattern.compile("\\b(?:\\d+(?:\\.\\d+)?|" + WORDS + ") and a half (?:lakhs?|lacs?|crores?|thousand|years?)\\b");
    private static final Pattern RUPEES = Pattern.compile("(?:\\brs\\.? ?|₹ ?|\\brupees )(\\d+(?:\\.\\d+)?)\\b|\\b(\\d+(?:\\.\\d+)?) ?(?:rupees|rs)\\b");
    private static final Pattern BARE = Pattern.compile("\\b(\\d{4,9})\\b(?! ?(?:years?|yrs?|months?|days?|percent|%))");
    private static final Pattern SPAN = Pattern.compile("\\b(\\d+(?:\\.\\d+)?|" + WORDS + ")(?: and a half)? ?(years?|yrs?|months?|days?)\\b");
    private static final Pattern PERCENT = Pattern.compile("\\b(\\d+(?:\\.\\d+)?) ?(?:percent|per cent|percentage|%)");

    /** The first rupee amount in the sentence, or 0. */
    public static double rupees(String text) {
        if (text == null) return 0;
        Matcher m = UNIT.matcher(text);
        if (m.find()) {
            double n = number(m.group(1)) + (HALF.matcher(text).find() ? 0.5 : 0);
            String u = m.group(2);
            double scale = u.startsWith("cr") ? 10_000_000 : u.startsWith("l") ? 100_000 : 1000;
            return n * scale;
        }
        m = RUPEES.matcher(text);
        if (m.find()) return number(m.group(1) != null ? m.group(1) : m.group(2));
        m = BARE.matcher(text);
        return m.find() ? number(m.group(1)) : 0;
    }

    /** The first time span in the sentence in days ("1 year" = 365, "6 months" = 183), or 0. */
    public static int days(String text) {
        if (text == null) return 0;
        Matcher m = SPAN.matcher(text);
        if (!m.find()) return 0;
        double n = number(m.group(1)) + (m.group().contains("and a half") ? 0.5 : 0);
        String u = m.group(2);
        return (int) Math.round(u.startsWith("y") ? n * 365 : u.startsWith("m") ? n * 30.44 : n);
    }

    /** The first "7.5 percent" in the sentence, or NaN. */
    public static double percent(String text) {
        if (text == null) return Double.NaN;
        Matcher m = PERCENT.matcher(text);
        return m.find() ? number(m.group(1)) : Double.NaN;
    }

    static double number(String s) {
        switch (s) {
            case "a": case "an": case "one": return 1;
            case "half a": return 0.5;
            case "two": return 2;
            case "three": return 3;
            case "four": return 4;
            case "five": return 5;
            case "six": return 6;
            case "seven": return 7;
            case "eight": return 8;
            case "nine": return 9;
            case "ten": return 10;
            case "fifteen": return 15;
            case "twenty": return 20;
            case "twenty five": return 25;
            case "thirty": return 30;
            case "forty": return 40;
            case "fifty": return 50;
            default:
                try {
                    return Double.parseDouble(s);
                } catch (NumberFormatException e) {
                    return 0;
                }
        }
    }
}
