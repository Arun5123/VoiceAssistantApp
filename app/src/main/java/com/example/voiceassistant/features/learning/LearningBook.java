package com.example.voiceassistant.features.learning;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.IntFunction;
import java.util.regex.Pattern;

/**
 * The words learning mode has taught (English and Tamil), which word comes next, and a forgiving
 * check of a spoken quiz answer against the meaning. Pure Java; {@link LearningStore} keeps it.
 */
public final class LearningBook {
    public static final String EN = "en";
    public static final String TA = "ta";
    /** Keep about a year of words. */
    static final int MAX = 365;

    public static final class Entry {
        public final String lang;
        public final String word;     // English word, or the Tamil word in English letters
        public final String meaning;  // the English meaning
        public final long day;        // LocalDate.toEpochDay() it was taught

        public Entry(String lang, String word, String meaning, long day) {
            this.lang = lang;
            this.word = word == null ? "" : word;
            this.meaning = meaning == null ? "" : meaning;
            this.day = day;
        }
    }

    public final List<Entry> entries = new ArrayList<>();

    public boolean knows(String lang, String word) {
        for (Entry e : entries) if (e.lang.equals(lang) && e.word.equalsIgnoreCase(word)) return true;
        return false;
    }

    public void add(String lang, String word, String meaning, long day) {
        if (knows(lang, word)) return;
        entries.add(new Entry(lang, word, meaning, day));
        while (entries.size() > MAX) entries.remove(0);
    }

    public int count(String lang) {
        int n = 0;
        for (Entry e : entries) if (e.lang.equals(lang)) n++;
        return n;
    }

    /**
     * The next word to teach: today's place in the list (stepping by a prime so neighbouring days
     * differ), skipping words already taught; when every word is known, today's word again.
     */
    public int next(String lang, int size, long epochDay, IntFunction<String> wordAt) {
        if (size <= 0) return -1;
        int start = (int) Math.floorMod(epochDay * 7L, (long) size);
        for (int i = 0; i < size; i++) {
            int idx = (start + i) % size;
            if (!knows(lang, wordAt.apply(idx))) return idx;
        }
        return start;
    }

    /** A word taught before today to quiz on (rotating through the last ten), or null. */
    public Entry quizWord(String langOrNull, long today) {
        List<Entry> old = new ArrayList<>();
        for (Entry e : entries) {
            if (e.day < today && (langOrNull == null || e.lang.equals(langOrNull))) old.add(e);
        }
        if (old.isEmpty()) return null;
        List<Entry> recent = old.subList(Math.max(0, old.size() - 10), old.size());
        return recent.get((int) Math.floorMod(today, (long) recent.size()));
    }

    /** Up to {@code n} words to quiz on, newest first, any day (for "quick quiz"). */
    public List<Entry> quizRound(String langOrNull, int n) {
        List<Entry> out = new ArrayList<>();
        for (int i = entries.size() - 1; i >= 0 && out.size() < n; i--) {
            Entry e = entries.get(i);
            if (langOrNull == null || e.lang.equals(langOrNull)) out.add(e);
        }
        return out;
    }

    // ------------------------------------------------------------------ judging an answer

    public enum Verdict { RIGHT, WRONG, DONT_KNOW, SKIP }

    private static final Set<String> STOP = new HashSet<>(Arrays.asList(
            "a", "an", "the", "to", "of", "or", "and", "in", "on", "for", "it", "is", "be", "you", "your", "something",
            "someone", "very", "not", "that", "with", "about", "means", "mean", "meaning", "think", "i", "its", "it's",
            "by", "at", "as", "from", "into", "are", "was", "this", "do", "does", "doing", "being", "way", "thing", "things",
            "able", "who", "what", "when", "used", "say", "says", "like", "kind", "type", "feeling", "state", "quality"));
    private static final Pattern DONT_KNOW = Pattern.compile(
            "\\b(?:don'?t know|do not know|no idea|not sure|forgot|forgotten|can'?t remember|tell me|give up|pass)\\b|தெரியாது|மறந்து");
    private static final Pattern SKIP = Pattern.compile(
            "^(?:stop|skip|enough|later|not now|no|cancel|quit|exit|never ?mind|போதும்|நிறுத்து|வேண்டாம்)(?: (?:it|now|please|thanks|the quiz))?$");
    private static final Pattern SPLIT = Pattern.compile("[^\\p{L}\\p{M}\\p{N}']+");

    public static Verdict judge(String reply, String meaning) {
        String r = reply == null ? "" : reply.trim().toLowerCase(Locale.ROOT);
        if (r.isEmpty()) return Verdict.DONT_KNOW;
        if (SKIP.matcher(r).matches()) return Verdict.SKIP;
        Set<String> said = stems(r);
        for (String w : stems(meaning == null ? "" : meaning.toLowerCase(Locale.ROOT))) {
            if (said.contains(w)) return Verdict.RIGHT;
        }
        if (DONT_KNOW.matcher(r).find()) return Verdict.DONT_KNOW;
        return Verdict.WRONG;
    }

    static Set<String> stems(String text) {
        Set<String> out = new HashSet<>();
        for (String w : SPLIT.split(text)) {
            if (w.isEmpty() || STOP.contains(w) || w.length() < 3) continue;
            out.add(stem(w));
        }
        return out;
    }

    static String stem(String w) {
        String s = w.replace("'", "");
        if (s.length() > 5 && s.endsWith("ing")) s = s.substring(0, s.length() - 3);
        else if (s.length() > 4 && s.endsWith("ed")) s = s.substring(0, s.length() - 2);
        else if (s.length() > 4 && s.endsWith("ly")) s = s.substring(0, s.length() - 2);
        else if (s.length() > 3 && s.endsWith("s") && !s.endsWith("ss")) s = s.substring(0, s.length() - 1);
        if (s.length() > 4 && s.endsWith("e")) s = s.substring(0, s.length() - 1);
        return s;
    }
}
