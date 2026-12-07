package com.example.voiceassistant.features.language;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Spelling out words letter by letter and turning CMU/ARPAbet pronunciations (from Datamuse's
 * "pron:" tag) into a simple respelling a listener can follow, e.g. "WOOS-tuh-sher". Pure Java.
 */
public final class WordSounds {
    private static final Map<String, String> VOWELS = new HashMap<>();
    private static final Map<String, String> CONSONANTS = new HashMap<>();

    static {
        String[] v = {"AA", "ah", "AE", "a", "AH", "uh", "AO", "aw", "AW", "ow", "AY", "eye", "EH", "eh", "ER", "er",
                "EY", "ay", "IH", "ih", "IY", "ee", "OW", "oh", "OY", "oy", "UH", "oo", "UW", "oo"};
        for (int i = 0; i < v.length; i += 2) VOWELS.put(v[i], v[i + 1]);
        String[] k = {"B", "b", "CH", "ch", "D", "d", "DH", "th", "F", "f", "G", "g", "HH", "h", "JH", "j", "K", "k",
                "L", "l", "M", "m", "N", "n", "NG", "ng", "P", "p", "R", "r", "S", "s", "SH", "sh", "T", "t",
                "TH", "th", "V", "v", "W", "w", "Y", "y", "Z", "z", "ZH", "zh"};
        for (int i = 0; i < k.length; i += 2) CONSONANTS.put(k[i], k[i + 1]);
    }

    private WordSounds() {}

    /** "necessary" -> "N, E, C, E, S, S, A, R, Y"; words are separated by ", space, ". */
    public static String spell(String text) {
        List<String> parts = new ArrayList<>();
        for (char ch : text.trim().toCharArray()) {
            if (Character.isLetterOrDigit(ch)) parts.add(String.valueOf(Character.toUpperCase(ch)));
            else if (ch == ' ') {
                if (!parts.isEmpty() && !parts.get(parts.size() - 1).equals("space")) parts.add("space");
            } else if (ch == '\'') parts.add("apostrophe");
            else if (ch == '-') parts.add("hyphen");
        }
        while (!parts.isEmpty() && parts.get(parts.size() - 1).equals("space")) parts.remove(parts.size() - 1);
        return String.join(", ", parts);
    }

    /**
     * ARPAbet ("W UH1 S T AH0 SH ER0") to a hyphenated respelling with the stressed syllable in
     * capitals ("WOOS-tuh-sher"). Returns "" for input it can't read.
     */
    public static String respell(String arpabet) {
        if (arpabet == null) return "";
        String[] phones = arpabet.trim().toUpperCase(Locale.ROOT).split("\\s+");
        // Split into syllables: each vowel is a nucleus; of the consonants between two vowels the
        // last one starts the next syllable (WOOS-tuh), or the last two when they blend (BIH-kwih).
        List<StringBuilder> syllables = new ArrayList<>();
        List<Boolean> stressed = new ArrayList<>();
        List<String> pending = new ArrayList<>();
        for (String p : phones) {
            if (p.isEmpty()) continue;
            String base = p.replaceAll("[0-9]", "");
            if (VOWELS.containsKey(base)) {
                StringBuilder syl = new StringBuilder();
                int toPrev = syllables.isEmpty() || pending.isEmpty() ? 0 : pending.size() - (blends(pending) ? 2 : 1);
                for (int i = 0; i < toPrev; i++) syllables.get(syllables.size() - 1).append(CONSONANTS.get(pending.get(i)));
                for (int i = toPrev; i < pending.size(); i++) syl.append(CONSONANTS.get(pending.get(i)));
                pending.clear();
                syl.append(VOWELS.get(base));
                syllables.add(syl);
                stressed.add(p.endsWith("1"));
            } else if (CONSONANTS.containsKey(base)) {
                pending.add(base);
            } else {
                return "";
            }
        }
        if (syllables.isEmpty()) return "";
        for (String c : pending) syllables.get(syllables.size() - 1).append(CONSONANTS.get(c));
        List<String> out = new ArrayList<>();
        for (int i = 0; i < syllables.size(); i++) {
            String s = syllables.get(i).toString();
            out.add(stressed.get(i) && syllables.size() > 1 ? s.toUpperCase(Locale.ROOT) : s);
        }
        return String.join("-", out);
    }

    /** Whether the last two consonants blend into one onset, like "kw", "pr", "bl". */
    private static boolean blends(List<String> consonants) {
        int n = consonants.size();
        if (n < 2) return false;
        String a = consonants.get(n - 2), b = consonants.get(n - 1);
        boolean glide = b.equals("R") || b.equals("L") || b.equals("W") || b.equals("Y");
        boolean firstOk = !(a.equals("R") || a.equals("L") || a.equals("W") || a.equals("Y") || a.equals("NG") || a.equals("M") || a.equals("N"));
        return glide && firstOk;
    }

    /** The ARPAbet from a Datamuse tag list entry like "pron:N EH1 S AH0 S EH0 R IY0 ", or null. */
    public static String pronFromTag(String tag) {
        if (tag == null || !tag.startsWith("pron:")) return null;
        String p = tag.substring(5).trim();
        return p.isEmpty() ? null : p;
    }
}
