package com.example.voiceassistant.features.health;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns spelled-out numbers into digits ("seventy five kg" -> "75 kg", "five feet nine" -> "5 feet 9").
 * Tamil speech is machine-translated, which often spells numbers out.
 */
final class NumberWords {
    private NumberWords() {}

    private static final Map<String, Integer> UNITS = new HashMap<>();
    private static final Map<String, Integer> TENS = new HashMap<>();

    static {
        String[] u = {"zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
                "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen"};
        for (int i = 0; i < u.length; i++) UNITS.put(u[i], i);
        String[] t = {"twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety"};
        for (int i = 0; i < t.length; i++) TENS.put(t[i], 20 + i * 10);
    }

    /**
     * Replaces each run of number words with digits. A new number starts when a unit word follows a
     * unit word ("five nine" -> "5 9"), so "five feet nine inches" stays two numbers.
     */
    static String toDigits(String text) {
        if (text == null) return "";
        String[] tokens = text.split(" ", -1);
        StringBuilder out = new StringBuilder();
        List<String> run = new ArrayList<>();
        for (int i = 0; i < tokens.length; i++) {
            String w = tokens[i];
            boolean number = isNumberWord(w);
            // "and" joins number words only between two of them ("one hundred and five")
            boolean joiner = w.equals("and") && !run.isEmpty() && i + 1 < tokens.length && isNumberWord(tokens[i + 1]);
            if (number || joiner) {
                run.add(w);
                continue;
            }
            flush(run, out);
            if (out.length() > 0) out.append(' ');
            out.append(w);
        }
        flush(run, out);
        return out.toString();
    }

    private static boolean isNumberWord(String w) {
        return UNITS.containsKey(w) || TENS.containsKey(w) || w.equals("hundred");
    }

    private static void flush(List<String> run, StringBuilder out) {
        if (run.isEmpty()) return;
        if (out.length() > 0) out.append(' ');
        out.append(convertRun(String.join(" ", run)));
        run.clear();
    }

    private static String convertRun(String run) {
        String[] words = run.split("[\\s-]+");
        StringBuilder out = new StringBuilder();
        int total = 0;
        int current = 0;
        boolean any = false;
        // What the previous word was: 0 none, 1 unit (0-19), 2 tens, 3 hundred
        int prev = 0;
        for (String w : words) {
            if (w.equals("and")) continue;
            Integer unit = UNITS.get(w);
            Integer tens = TENS.get(w);
            boolean startNew = (unit != null && (prev == 1 || (prev == 2 && unit >= 10)))
                    || (tens != null && (prev == 1 || prev == 2));
            if (startNew && any) {
                if (out.length() > 0) out.append(' ');
                out.append(total + current);
                total = 0;
                current = 0;
                prev = 0;
            }
            if (unit != null) {
                current += unit;
                prev = 1;
            } else if (tens != null) {
                current += tens;
                prev = 2;
            } else if (w.equals("hundred")) {
                current = (current == 0 ? 1 : current) * 100;
                prev = 3;
            }
            any = true;
        }
        if (any) {
            if (out.length() > 0) out.append(' ');
            out.append(total + current);
        }
        return out.toString();
    }

    /** "a"/"an"/"one".."twelve"/digits -> number, else -1. */
    static int smallNumber(String word) {
        if (word == null) return -1;
        String w = word.trim();
        if (w.isEmpty()) return -1;
        if (w.equals("a") || w.equals("an") || w.equals("another") || w.equals("single")) return 1;
        if (w.equals("couple of") || w.equals("a couple of") || w.equals("couple")) return 2;
        if (w.matches("\\d{1,5}")) return Integer.parseInt(w);
        Integer u = UNITS.get(w);
        return u == null ? -1 : u;
    }
}
