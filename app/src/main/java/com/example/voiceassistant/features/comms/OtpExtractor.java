package com.example.voiceassistant.features.comms;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds a one-time code in a notification's text: a 4-8 digit number close to a word like OTP,
 * code, verification, passcode or PIN. Amounts, card/account endings, reference numbers, times
 * and dates are skipped. The code is only ever spoken to the user, never sent anywhere.
 */
final class OtpExtractor {
    private OtpExtractor() {}

    private static final Pattern KEYWORD = Pattern.compile(
            "(?i)(\\botp\\b|one[ -]?time[ -]?(?:password|pass ?code|pin)|verification|\\bverify\\b|pass ?code|\\bpin\\b"
                    + "|\\bcode\\b|security code|login code|authenticat|ஓடிபி|சரிபார்ப்பு|குறியீடு|கடவுச்சொல்)");

    // A run of digits, optionally split once by a dash or space in the middle ("123-456", "123 456").
    private static final Pattern NUMBER = Pattern.compile("(?<![0-9A-Za-z/])(?<!\\d[.,:])(\\d{3,4}[- ]\\d{3,4}|\\d{4,8})(?![0-9%]|[.,:/]\\d)");

    // Text just before a number that means it isn't the code.
    private static final Pattern BAD_PREFIX = Pattern.compile(
            "(?i)(?:\\b(?:rs|inr|acct|account|card|ending|ending with|ref|reference|order|txn|transaction|id|no|number|"
                    + "amount|balance|bal|mobile|phone|call|dial|year)\\.?|₹|\\$|a/c|xx+|\\*+)\\s*[:#-]?\\s*$");
    // Text just after a number that means it isn't the code.
    private static final Pattern BAD_SUFFIX = Pattern.compile(
            "(?i)^\\s*(rs\\b|inr\\b|rupees|mins?\\b|minutes|hrs?\\b|hours|seconds|secs?\\b|days|am\\b|pm\\b|a\\.m|p\\.m|gb|mb|%)");

    /** The code (digits only), or null when the text holds no recognisable one-time code. */
    static String extract(String text) {
        if (text == null || text.isEmpty()) return null;
        List<int[]> keywords = new ArrayList<>();
        Matcher k = KEYWORD.matcher(text);
        while (k.find()) keywords.add(new int[]{k.start(), k.end()});
        if (keywords.isEmpty()) return null;

        String best = null;
        int bestScore = Integer.MAX_VALUE;
        Matcher m = NUMBER.matcher(text);
        while (m.find()) {
            String raw = m.group(1);
            String digits = raw.replaceAll("[^0-9]", "");
            if (digits.length() < 4 || digits.length() > 8) continue;
            String before = text.substring(Math.max(0, m.start() - 16), m.start());
            String after = text.substring(m.end(), Math.min(text.length(), m.end() + 10));
            if (BAD_PREFIX.matcher(before).find() || BAD_SUFFIX.matcher(after).find()) continue;
            if (looksLikeYear(digits, before)) continue;
            int distance = Integer.MAX_VALUE;
            for (int[] kw : keywords) {
                int d = m.start() >= kw[1] ? m.start() - kw[1] : kw[0] >= m.end() ? kw[0] - m.end() : 0;
                distance = Math.min(distance, d);
            }
            if (distance > 80) continue;
            // Six digits is by far the most common OTP length: break near-ties in its favour.
            int score = distance + (digits.length() == 6 ? 0 : 6);
            if (score < bestScore) {
                bestScore = score;
                best = digits;
            }
        }
        return best;
    }

    /**
     * A speakable sender from an SMS header: "VM-HDFCBK-S" -> "HDFCBK", "AD-AMAZON" -> "AMAZON".
     * Returns "" for phone numbers or empty titles (the app name is said instead).
     */
    static String senderLabel(String title) {
        if (title == null) return "";
        String t = title.trim();
        if (t.isEmpty() || t.replaceAll("[^0-9]", "").length() >= 6) return "";
        t = t.replaceAll("^[A-Za-z]{2}-", "").replaceAll("-[A-Za-z]$", "");
        return t.length() > 30 ? t.substring(0, 30) : t;
    }

    private static boolean looksLikeYear(String digits, String before) {
        if (digits.length() != 4) return false;
        int n = Integer.parseInt(digits);
        if (n < 1990 || n > 2099) return false;
        String b = before.toLowerCase(Locale.ROOT);
        return b.matches("(?s).*\\b(in|since|of|year|jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec|january|february|"
                + "march|april|june|july|august|september|october|november|december)\\s*$");
    }
}
