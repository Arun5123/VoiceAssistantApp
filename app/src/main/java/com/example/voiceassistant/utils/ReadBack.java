package com.example.voiceassistant.utils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Batch 12 (decision 6): the read-back before a yes. Money in the text is also said in number words in the reply language
 * ("That is one thousand five hundred rupees."), so "1500" and "15000" can't be confused by ear. The text that is sent is
 * never changed. Pure.
 */
public final class ReadBack {
    private ReadBack() {}

    private static final Pattern AMOUNT = Pattern.compile(
            "(?:₹|\\brs\\.?|\\binr|ரூ\\.?)\\s?(\\d[\\d,]*(?:\\.\\d{1,2})?)"
                    + "|(\\d[\\d,]*(?:\\.\\d{1,2})?)\\s?(?:rupees?\\b|rs\\b\\.?|bucks\\b|ரூபாய்|ரூ\\b)",
            Pattern.CASE_INSENSITIVE);

    /** The amounts named in the text, in rupees (at most three). */
    static List<Double> amounts(String text) {
        List<Double> out = new ArrayList<>();
        if (text == null) return out;
        Matcher m = AMOUNT.matcher(text);
        while (m.find() && out.size() < 3) {
            String n = (m.group(1) != null ? m.group(1) : m.group(2)).replace(",", "");
            try {
                out.add(Double.parseDouble(n));
            } catch (NumberFormatException ignored) {
                // not a number after all
            }
        }
        return out;
    }

    /** " That is one thousand five hundred rupees." (or Tamil), or "" when the text names no amount. */
    public static String amountsNote(String text, boolean tamil) {
        List<Double> a = amounts(text);
        if (a.isEmpty()) return "";
        List<String> words = new ArrayList<>();
        for (double d : a) words.add(com.example.voiceassistant.features.easy.Words.rupees(d, tamil));
        String joined = String.join(tamil ? ", " : " and ", words);
        return tamil ? " அதாவது " + joined + "." : " That is " + joined + ".";
    }

    /** Lower-cased for comparisons. */
    static String lower(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT);
    }
}
