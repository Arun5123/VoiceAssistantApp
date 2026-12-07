package com.example.voiceassistant.utils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Keyword matching for spoken commands.
 *
 * English keywords only match whole words, so "hi" no longer matches "this" and "phone" no longer
 * matches "phonepe". Tamil keywords match anywhere because Tamil attaches suffixes directly to the
 * stem (அழை -> அழைக்கவும்), so a word boundary would miss most real utterances.
 */
public final class TextMatcher {
    private TextMatcher() {}

    public static Pattern keywords(String... words) {
        List<String> parts = new ArrayList<>();
        for (String w : words) {
            String quoted = Pattern.quote(w.toLowerCase(Locale.ROOT));
            parts.add(isAscii(w) ? "\\b" + quoted + "\\b" : quoted);
        }
        return Pattern.compile("(?:" + String.join("|", parts) + ")",
                Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }

    public static boolean contains(String text, Pattern keywords) {
        return text != null && keywords.matcher(text).find();
    }

    /** Text after the first keyword match, or "" when the keyword is last / missing. */
    public static String after(String text, Pattern keywords) {
        Matcher m = keywords.matcher(text);
        return m.find() ? text.substring(m.end()).trim() : "";
    }

    /** Text before the first keyword match (Tamil puts the object first: "ரவியை அழை"). */
    public static String before(String text, Pattern keywords) {
        Matcher m = keywords.matcher(text);
        return m.find() ? text.substring(0, m.start()).trim() : text.trim();
    }

    /** Lower-cases and strips punctuation the recognizer adds, keeping Tamil marks and digits. */
    public static String normalize(String text) {
        if (text == null) return "";
        String t = text.toLowerCase(Locale.ROOT)
                // Curly quotes some keyboards and recognisers use: "what’s" is "what's".
                .replace('\u2019', '\'').replace('\u2018', '\'').replace('\u201C', ' ').replace('\u201D', ' ')
                .replaceAll("[\\p{Punct}&&[^:.'@/]]", " ")
                // A quote mark, not an apostrophe: "saying 'hi'" -> "saying hi".
                .replaceAll("(?<![\\p{L}\\d])'|'(?![\\p{L}])", " ")
                .replaceAll("[.](?=\\s|$)", " ")
                .replaceAll("\\s+", " ");
        return t.trim();
    }

    /** Removes filler words (case-insensitive, whole words only) and collapses whitespace. */
    public static String stripWords(String text, String... words) {
        String result = " " + text + " ";
        for (String w : words) {
            result = result.replaceAll("(?i)(?<=\\s)" + Pattern.quote(w) + "(?=\\s)", " ");
        }
        return result.replaceAll("\\s+", " ").trim();
    }

    public static boolean isAscii(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) > 127) return false;
        }
        return true;
    }

    /** True when the text is mostly Tamil script; used to pick the TTS voice and search wiki. */
    public static boolean isMostlyTamil(String text) {
        if (text == null) return false;
        int tamil = 0, latin = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= '஀' && c <= '௿') tamil++;
            else if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) latin++;
        }
        return tamil > 0 && tamil >= latin;
    }

    public static int wordCount(String text) {
        String t = text == null ? "" : text.trim();
        return t.isEmpty() ? 0 : t.split("\\s+").length;
    }
}
