package com.example.voiceassistant.features.vocabulary;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Turns what the user said into the word to learn: spelled letters ("k a u s h i k",
 * "K-A-U-S-H-I-K", "t h i r u double l u v a r") become "Kaushik"; anything else is tidied and
 * capitalised ("thiruvalluvar" becomes "Thiruvalluvar"). Also spells a word back for the
 * "is that right?" question. Pure Java.
 */
final class Spelling {
    private Spelling() {}

    private static final Map<String, String> LETTER_NAMES = new HashMap<>();
    /** "it's Kaushik", "the name is Ezhil", "the word Ezhil": the word is what follows. */
    private static final Pattern LEAD_IN = Pattern.compile(
            "^(?i:(?:it'?s|it is|that'?s|that is|(?:the |a |my )?(?:name|word|spelling) is|the (?:name|word)|a (?:name|word))\\s+)");

    static {
        String[][] names = {
                {"ay", "a"}, {"bee", "b"}, {"be", "b"}, {"see", "c"}, {"sea", "c"}, {"dee", "d"}, {"ee", "e"}, {"ef", "f"}, {"eff", "f"},
                {"gee", "g"}, {"ji", "g"}, {"aitch", "h"}, {"etch", "h"}, {"eye", "i"}, {"jay", "j"}, {"kay", "k"}, {"el", "l"}, {"ell", "l"},
                {"em", "m"}, {"en", "n"}, {"oh", "o"}, {"pee", "p"}, {"pea", "p"}, {"cue", "q"}, {"queue", "q"}, {"are", "r"}, {"ar", "r"},
                {"ess", "s"}, {"es", "s"}, {"tee", "t"}, {"tea", "t"}, {"you", "u"}, {"vee", "v"}, {"double you", "w"}, {"ex", "x"},
                {"why", "y"}, {"wai", "y"}, {"zed", "z"}, {"zee", "z"}
        };
        for (String[] n : names) LETTER_NAMES.put(n[0], n[1]);
    }

    /**
     * The letters joined when {@code text} is spelled out (at least 3 letters, nearly all of the
     * words single letters), else null.
     */
    static String spelledWord(String text) {
        if (text == null) return null;
        String s = text.toLowerCase(Locale.ROOT).replace("double you", "w").replaceAll("[-,.;:]+", " ").trim();
        if (s.isEmpty()) return null;
        String[] words = s.split("\\s+");
        // Find the longest run of spelled letters ("it's k a u s h i k" -> "kaushik").
        String best = "";
        int bestTokens = 0;
        StringBuilder run = new StringBuilder();
        int runTokens = 0;
        for (int i = 0; i <= words.length; i++) {
            String w = i < words.length ? words[i] : null;
            boolean inRun = runTokens > 0;
            String piece = null;
            int used = 1;
            if (w != null) {
                if ((w.equals("double") || w.equals("triple")) && i + 1 < words.length && letter(words[i + 1], true) != null) {
                    piece = letter(words[i + 1], true).repeat(w.equals("double") ? 2 : 3);
                    used = 2;
                } else if (inRun && (w.equals("capital") || w.equals("small"))) {
                    piece = "";
                } else if (inRun && w.equals("space")) {
                    piece = " ";
                } else if (w.equals("capital") && i + 1 < words.length && letter(words[i + 1], true) != null) {
                    piece = "";
                } else {
                    boolean nextIsLetter = i + 1 < words.length && words[i + 1].length() == 1 && letter(words[i + 1], false) != null;
                    piece = letter(w, inRun || nextIsLetter);
                }
            }
            if (piece != null) {
                run.append(piece);
                runTokens += used;
                i += used - 1;
                continue;
            }
            String joined = run.toString().trim().replaceAll(" +", " ");
            if (joined.replace(" ", "").length() > best.replace(" ", "").length()) {
                best = joined;
                bestTokens = runTokens;
            }
            run.setLength(0);
            runTokens = 0;
        }
        if (best.replace(" ", "").length() < 3 || bestTokens * 10 < words.length * 6) return null;
        return capitalise(best);
    }

    /** The word to learn from a spoken phrase: spelled letters joined, else the phrase tidied. Null when unusable. */
    static String word(String spoken) {
        String spelled = spelledWord(spoken);
        if (spelled != null) return spelled;
        if (spoken == null) return null;
        String s = spoken.trim().replaceAll("^[\"'“‘]+|[\"'”’.!?]+$", "");
        s = stripLeadIn(s);
        s = s.replaceAll("\\s+", " ");
        String cleaned = HintRanker.clean(s);
        if (cleaned == null || cleaned.length() > 30 || cleaned.split(" ").length > 4) return null;
        return cleaned.equals(cleaned.toLowerCase(Locale.ROOT)) ? capitalise(cleaned) : cleaned;
    }

    /** "it's Kaushik" becomes "Kaushik". */
    static String stripLeadIn(String s) {
        return s == null ? null : LEAD_IN.matcher(s.trim()).replaceFirst("").trim();
    }

    /** "Kaushik" spoken letter by letter: "K, A, U, S, H, I, K". */
    static String spellOut(String word) {
        List<String> parts = new ArrayList<>();
        for (String w : word.split(" ")) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < w.length(); i++) {
                char ch = w.charAt(i);
                int type = Character.getType(ch);
                if ((type == Character.NON_SPACING_MARK || type == Character.COMBINING_SPACING_MARK) && sb.length() > 0) {
                    sb.append(ch); // a Tamil vowel sign stays with its letter: "கௌ, ஷி, க்"
                    continue;
                }
                if (!Character.isLetterOrDigit(ch)) continue;
                if (sb.length() > 0) sb.append(", ");
                sb.append(Character.toUpperCase(ch));
            }
            if (sb.length() > 0) parts.add(sb.toString());
        }
        return String.join(", space, ", parts);
    }

    /** Capitalises each word: "thiru valluvar" becomes "Thiru Valluvar". */
    static String capitalise(String s) {
        StringBuilder sb = new StringBuilder();
        for (String w : s.split(" ")) {
            if (w.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return sb.toString();
    }

    /** The letter a word stands for: a single letter always, a letter name ("kay") only when {@code names}. */
    private static String letter(String w, boolean names) {
        if (w.length() == 1 && Character.isLetter(w.charAt(0)) && w.charAt(0) < 128) return w;
        return names ? LETTER_NAMES.get(w) : null;
    }
}
