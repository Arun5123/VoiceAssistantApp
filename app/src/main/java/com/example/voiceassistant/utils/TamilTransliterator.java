package com.example.voiceassistant.utils;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Converts Tamil script to an approximate Latin spelling and reduces both scripts to a phonetic key,
 * so a name recognised as "கார்த்திக்" can match a contact saved as "Karthik".
 */
public final class TamilTransliterator {
    private TamilTransliterator() {}

    private static final Map<Character, String> VOWELS = new HashMap<>();
    private static final Map<Character, String> CONSONANTS = new HashMap<>();
    private static final Map<Character, String> VOWEL_SIGNS = new HashMap<>();
    private static final char VIRAMA = '்';

    static {
        String[][] vowels = {{"அ", "a"}, {"ஆ", "aa"}, {"இ", "i"}, {"ஈ", "ee"}, {"உ", "u"}, {"ஊ", "oo"},
                {"எ", "e"}, {"ஏ", "e"}, {"ஐ", "ai"}, {"ஒ", "o"}, {"ஓ", "o"}, {"ஔ", "au"}};
        for (String[] v : vowels) VOWELS.put(v[0].charAt(0), v[1]);

        String[][] consonants = {{"க", "k"}, {"ங", "ng"}, {"ச", "s"}, {"ஞ", "nj"}, {"ட", "d"},
                {"ண", "n"}, {"த", "th"}, {"ந", "n"}, {"ப", "p"}, {"ம", "m"}, {"ய", "y"}, {"ர", "r"},
                {"ல", "l"}, {"வ", "v"}, {"ழ", "zh"}, {"ள", "l"}, {"ற", "r"}, {"ன", "n"}, {"ஜ", "j"},
                {"ஷ", "sh"}, {"ஸ", "s"}, {"ஹ", "h"}};
        for (String[] c : consonants) CONSONANTS.put(c[0].charAt(0), c[1]);

        String[][] signs = {{"ா", "aa"}, {"ி", "i"}, {"ீ", "ee"}, {"ு", "u"},
                {"ூ", "oo"}, {"ெ", "e"}, {"ே", "e"}, {"ை", "ai"}, {"ொ", "o"},
                {"ோ", "o"}, {"ௌ", "au"}};
        for (String[] s : signs) VOWEL_SIGNS.put(s[0].charAt(0), s[1]);
    }

    public static String toLatin(String text) {
        if (text == null) return "";
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            String consonant = CONSONANTS.get(c);
            if (consonant != null) {
                out.append(consonant);
                char next = i + 1 < text.length() ? text.charAt(i + 1) : 0;
                if (next == VIRAMA) {
                    i++;
                } else if (VOWEL_SIGNS.containsKey(next)) {
                    out.append(VOWEL_SIGNS.get(next));
                    i++;
                } else {
                    out.append('a');
                }
            } else if (VOWELS.containsKey(c)) {
                out.append(VOWELS.get(c));
            } else if (!VOWEL_SIGNS.containsKey(c) && c != VIRAMA) {
                out.append(c);
            }
        }
        return out.toString();
    }

    /**
     * Phonetic key that tolerates the usual Tamil/English spelling differences
     * (th/t, sh/s, g/k, d/t, b/p, w/v, doubled letters, long vowels).
     */
    public static String phoneticKey(String text) {
        String s = toLatin(text).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", "");
        s = s.replace("aa", "a").replace("ee", "i").replace("oo", "u")
                .replace("zh", "l").replace("th", "t").replace("dh", "t")
                .replace("sh", "s").replace("ch", "s").replace("ph", "p").replace("bh", "p")
                .replace("kh", "k").replace("gh", "k");
        s = s.replace('g', 'k').replace('d', 't').replace('b', 'p').replace('w', 'v')
                .replace('z', 's').replace('c', 'k').replace('q', 'k');
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (i > 0 && s.charAt(i - 1) == c) continue;
            out.append(c);
        }
        // trailing 'a'/'h' are often dropped in English spellings (Siva / Sivah / Shiva)
        return out.toString().replaceAll("h\\b", "").replaceAll("\\s+", " ").trim();
    }
}
