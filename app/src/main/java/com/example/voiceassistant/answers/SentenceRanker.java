package com.example.voiceassistant.answers;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Picks the sentence from fetched text that best answers a question: word overlap with the
 * question plus cues for the kind of answer wanted (a year for "when", a number for "how many").
 */
public final class SentenceRanker {
    private SentenceRanker() {}

    private static final Set<String> STOP = new HashSet<>(Arrays.asList((
            "a an the is are was were be been being of in on at to for from by with and or what whats who whos whom "
                    + "which when where why how much many does do did can could should would will tell me about please i "
                    + "you your my it its this that these those there their as than then also into over under up down out "
                    + "name know current currently present now today latest last recent "
                    + "யார் என்ன எது எப்போது எங்கே ஏன் எப்படி எவ்வளவு எத்தனை சொல்லு சொல்லுங்க ஒரு அந்த இந்த உள்ள தற்போதைய இப்போது")
            .split(" ")));
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{M}\\p{N}]+");
    private static final Pattern YEAR = Pattern.compile("\\b(1[0-9]{3}|20[0-9]{2})\\b");
    private static final Pattern NUMBER = Pattern.compile("\\d");

    public static List<String> keywords(String question) {
        List<String> out = new ArrayList<>();
        Matcher m = WORD.matcher(question.toLowerCase(Locale.ROOT));
        while (m.find()) {
            String w = m.group();
            if (w.length() > 1 && !STOP.contains(w)) out.add(w);
        }
        return out;
    }

    /** Light stemming that works for English inflections and Tamil suffixes alike. */
    public static String stem(String w) {
        return w.length() > 5 ? w.substring(0, 5) : w;
    }

    /**
     * A sentence-final token that is really an abbreviation: "Dr.", "St.", "Mrs.", an initial
     * ("A."), or dotted forms ("U.S.", "பொ.ஊ."). Ordinary short words ("city.", "India.") end sentences.
     */
    private static final Pattern ABBREVIATION = Pattern.compile(
            ".*(?:^|\\s|\\()(?:\\p{Lu}\\p{Ll}{0,2}|\\p{L}|[\\p{L}\\p{M}]{1,4}(?:\\.[\\p{L}\\p{M}]{1,4})+|vs|approx|ca|no)\\.$");

    public static List<String> sentences(String text) {
        List<String> out = new ArrayList<>();
        String cleaned = text.replaceAll("(?m)^=+.*=+$", " ").replaceAll("\\s+", " ");
        StringBuilder pending = new StringBuilder();
        for (String s : cleaned.split("(?<=[.!?])\\s+(?=[\\p{Lu}\\u0B80-\\u0BFF0-9\"'])")) {
            pending.append(pending.length() > 0 ? " " : "").append(s.trim());
            // "Dr.", "St.", "பொ.ஊ." end in a short dotted token: not a sentence end.
            if (ABBREVIATION.matcher(pending).matches() && !pending.toString().matches(".*\\d\\.$")) continue;
            String t = pending.toString();
            pending.setLength(0);
            if (t.length() >= 20 && t.length() <= 450) out.add(t);
        }
        if (pending.length() >= 20 && pending.length() <= 450) out.add(pending.toString());
        return out;
    }

    /**
     * @param position how far into its source the sentence is (0 = first); earlier is better
     * @param titleMatch whether the sentence's article title matches the question's subject
     */
    public static double score(String question, List<String> keywords, String sentence, int position, boolean titleMatch) {
        if (keywords.isEmpty()) return 0;
        Set<String> words = new HashSet<>();
        Matcher m = WORD.matcher(sentence.toLowerCase(Locale.ROOT));
        while (m.find()) words.add(stem(m.group()));
        int hits = 0;
        for (String k : keywords) if (words.contains(stem(k))) hits++;
        double score = 3.0 * hits / keywords.size();

        String q = question.toLowerCase(Locale.ROOT);
        if (q.matches(".*\\b(when|what year)\\b.*") || q.contains("எப்போது")) {
            if (YEAR.matcher(sentence).find()) score += 0.8;
        }
        if (q.matches(".*\\b(how many|how much|how far|how long|how big|population|distance|height|speed)\\b.*")
                || q.contains("எவ்வளவு") || q.contains("எத்தனை")) {
            if (NUMBER.matcher(sentence).find()) score += 0.8;
        }
        if (q.matches(".*\\b(who)\\b.*") || q.contains("யார்")) {
            if (sentence.matches(".*\\b(is|was|are|were) (a|an|the)\\b.*")) score += 0.3;
            // "who" wants a person: a name like "Alexander Graham Bell" after the first word.
            if (sentence.matches("\\S+.*\\b\\p{Lu}\\p{Ll}+ \\p{Lu}\\p{Ll}+.*")) score += 0.4;
        }
        if (titleMatch) score += 0.5;
        score -= Math.min(position, 20) * 0.04;
        score -= Math.max(0, sentence.length() - 250) / 400.0;
        return score;
    }
}
