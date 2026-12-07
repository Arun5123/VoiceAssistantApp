package com.example.voiceassistant.features.shop;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Rupee amounts as shown on shopping screens ("₹27,999", "Rs. 1,299.50", "₹1.2L" is not used) and spoken back. Pure Java. */
public final class Money {
    private Money() {}

    private static final Pattern AMOUNT = Pattern.compile("(?:₹|Rs\\.?|INR)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)");
    private static final Pattern BARE = Pattern.compile("^\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)\\s*$");

    /** The first rupee amount in {@code s}, or NaN. */
    public static double first(String s) {
        if (s == null) return Double.NaN;
        Matcher m = AMOUNT.matcher(s);
        return m.find() ? number(m.group(1)) : Double.NaN;
    }

    /** True when the whole string is one rupee amount ("₹27,999"). */
    public static boolean isAmount(String s) {
        if (s == null) return false;
        String t = s.trim();
        Matcher m = AMOUNT.matcher(t);
        return m.matches() || (m.reset().find() && m.start() == 0 && m.end() == t.length());
    }

    /** A bare number with commas ("25,638") as an amount, or NaN. */
    public static double bare(String s) {
        if (s == null) return Double.NaN;
        Matcher m = BARE.matcher(s);
        return m.matches() ? number(m.group(1)) : Double.NaN;
    }

    private static double number(String digits) {
        try {
            return Double.parseDouble(digits.replace(",", ""));
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    /** "27,999" (Indian grouping not needed for speech: digits stay digits). */
    public static String num(double v) {
        if (Double.isNaN(v)) return "";
        if (v == Math.rint(v)) return String.format(Locale.US, "%,d", (long) v);
        return String.format(Locale.US, "%,.2f", v);
    }

    /** "27,999 rupees". */
    public static String say(double v) {
        return num(v) + " rupees";
    }

    /** A count such as "46,399", "1.5 lac", "21K+", "(59,469)" or "50+"; -1 when it isn't one. */
    public static long count(String s) {
        if (s == null) return -1;
        String t = s.replaceAll("[()+\\s]", "").toLowerCase(Locale.ROOT);
        Matcher m = Pattern.compile("^([0-9][0-9,]*(?:\\.[0-9]+)?)(k|l|lac|lakh|m)?$").matcher(t);
        if (!m.matches()) return -1;
        double v;
        try {
            v = Double.parseDouble(m.group(1).replace(",", ""));
        } catch (NumberFormatException e) {
            return -1;
        }
        String u = m.group(2);
        if (u != null) {
            switch (u) {
                case "k": v *= 1000; break;
                case "m": v *= 1_000_000; break;
                default: v *= 100_000; break;
            }
        }
        return Math.round(v);
    }
}
