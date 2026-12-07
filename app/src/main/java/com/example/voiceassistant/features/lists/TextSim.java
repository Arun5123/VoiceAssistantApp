package com.example.voiceassistant.features.lists;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Small text helpers shared by lists and memory: similarity, crude stemming, keyword extraction. */
public final class TextSim {
    /** Words that carry no meaning when comparing a question with a stored sentence. */
    private static final Set<String> STOP = new HashSet<>(Arrays.asList(
            "a", "an", "the", "my", "i", "me", "is", "are", "was", "were", "am", "be", "been", "it", "its",
            "of", "on", "in", "at", "to", "for", "and", "or", "that", "this", "what", "whats", "what's",
            "where", "wheres", "where's", "when", "who", "how", "which", "did", "do", "does", "you", "your",
            "about", "tell", "remember", "know", "please", "sir", "jarvis", "have", "has", "had", "with",
            "from", "by", "there", "here", "so", "just", "some", "any", "can", "could", "would", "i'm", "im",
            "i've", "ive", "mine", "now", "again", "keep", "kept", "put", "left", "leave"));

    private TextSim() {}

    /** Levenshtein similarity in [0,1]. */
    public static float similarity(String s1, String s2) {
        if (s1 == null || s2 == null) return 0f;
        String a = s1.toLowerCase(Locale.ROOT).trim();
        String b = s2.toLowerCase(Locale.ROOT).trim();
        if (a.equals(b)) return 1f;
        if (a.isEmpty() || b.isEmpty()) return 0f;
        int[] prev = new int[b.length() + 1];
        int[] cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(prev[j] + 1, cur[j - 1] + 1), prev[j - 1] + cost);
            }
            int[] t = prev;
            prev = cur;
            cur = t;
        }
        return 1f - (float) prev[b.length()] / Math.max(a.length(), b.length());
    }

    /** Crude English stemmer: "parked" / "parking" / "parks" -> "park". Good enough for matching. */
    public static String stem(String word) {
        String w = word.toLowerCase(Locale.ROOT).replace("'s", "");
        if (w.length() > 5 && w.endsWith("ing")) return w.substring(0, w.length() - 3);
        if (w.length() > 4 && w.endsWith("ed")) return w.substring(0, w.length() - 2);
        if (w.length() > 4 && w.endsWith("es") && !w.endsWith("ses")) return w.substring(0, w.length() - 2);
        if (w.length() > 3 && w.endsWith("s") && !w.endsWith("ss")) return w.substring(0, w.length() - 1);
        return w;
    }

    /** Meaningful, stemmed words of a sentence. */
    public static List<String> keywords(String text) {
        List<String> out = new ArrayList<>();
        if (text == null) return out;
        for (String w : text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}']+")) {
            if (w.isEmpty() || STOP.contains(w)) continue;
            String s = stem(w);
            if (!s.isEmpty() && !out.contains(s)) out.add(s);
        }
        return out;
    }

    /** Whether two (stemmed) words are the same word, allowing a small recognition slip. */
    public static boolean sameWord(String a, String b) {
        if (a.equals(b)) return true;
        if (a.length() < 4 || b.length() < 4) return false;
        return similarity(a, b) >= 0.8f;
    }

    /**
     * Fraction of the query's keywords found in the candidate, in [0,1]. 0 when the query has no
     * keywords at all.
     */
    public static float overlap(List<String> query, List<String> candidate) {
        if (query.isEmpty()) return 0f;
        int hit = 0;
        for (String q : query) {
            for (String c : candidate) {
                if (sameWord(q, c)) {
                    hit++;
                    break;
                }
            }
        }
        return (float) hit / query.size();
    }
}
