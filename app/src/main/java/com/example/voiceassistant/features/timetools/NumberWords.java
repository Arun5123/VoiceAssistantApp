package com.example.voiceassistant.features.timetools;

import java.util.HashMap;
import java.util.Map;

/**
 * Turns spelled-out numbers into digits ("forty five days" -> "45 days", "a week" -> "1 week") so the
 * date and duration patterns only have to deal with digits. Speech recognizers usually give digits,
 * but translated Tamil often comes back in words.
 */
public final class NumberWords {
    private NumberWords() {}

    private static final Map<String, Integer> SMALL = new HashMap<>();
    private static final Map<String, Integer> TENS = new HashMap<>();

    static {
        String[] small = {"zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
                "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen",
                "nineteen"};
        for (int i = 0; i < small.length; i++) SMALL.put(small[i], i);
        String[] tens = {"twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety"};
        for (int i = 0; i < tens.length; i++) TENS.put(tens[i], 20 + 10 * i);
    }

    private static final String UNITS = "(?:second|minute|hour|day|week|fortnight|month|year)s?";

    public static String toDigits(String text) {
        if (text == null || text.isEmpty()) return "";
        // "a week", "an hour", "a couple of days", "a few days" (few -> 3, a guess people accept).
        String t = (" " + text + " ").replaceAll("(?<=\\s)a fortnight(?=\\s)", "2 weeks")
                .replaceAll("(?<=\\s)half an hour(?=\\s)", "30 minutes")
                .replaceAll("(?<=\\s)(?:a|an|one) (?=" + UNITS + "\\s)", "1 ")
                .replaceAll("(?<=\\s)a couple of (?=" + UNITS + "\\s)", "2 ")
                .replaceAll("(?<=\\s)a few (?=" + UNITS + "\\s)", "3 ");
        String[] words = t.trim().split("\\s+");
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < words.length) {
            int[] parsed = parseAt(words, i);
            if (parsed != null) {
                append(out, String.valueOf(parsed[0]));
                i = parsed[1];
            } else {
                append(out, words[i]);
                i++;
            }
        }
        return out.toString();
    }

    /** Parses a number starting at words[i]; returns {value, nextIndex} or null. */
    private static int[] parseAt(String[] w, int i) {
        int value = 0;
        int j = i;
        boolean any = false;
        int current = 0;
        while (j < w.length) {
            String word = w[j].replace("-", " ");
            if (word.contains(" ")) {
                // "forty-five" if the hyphen survived normalisation
                String[] p = word.split(" ");
                if (p.length == 2 && TENS.containsKey(p[0]) && SMALL.containsKey(p[1]) && SMALL.get(p[1]) < 10) {
                    current += TENS.get(p[0]) + SMALL.get(p[1]);
                    any = true;
                    j++;
                    continue;
                }
                break;
            }
            if (SMALL.containsKey(word)) {
                if (any && current % 10 != 0 && current < 100) break;
                current += SMALL.get(word);
            } else if (TENS.containsKey(word)) {
                if (any && current % 100 != 0) break;
                current += TENS.get(word);
            } else if (word.equals("hundred") && any) {
                current = Math.max(1, current) * 100;
            } else if (word.equals("thousand") && any) {
                value += Math.max(1, current) * 1000;
                current = 0;
            } else if (word.equals("and") && any && j + 1 < w.length
                    && (SMALL.containsKey(w[j + 1]) || TENS.containsKey(w[j + 1]))) {
                // "one hundred and five"
            } else {
                break;
            }
            any = true;
            j++;
        }
        if (!any) return null;
        // A lone "one" not followed by a unit stays a word ("which one").
        return new int[]{value + current, j};
    }

    private static void append(StringBuilder sb, String s) {
        if (sb.length() > 0) sb.append(' ');
        sb.append(s);
    }
}
