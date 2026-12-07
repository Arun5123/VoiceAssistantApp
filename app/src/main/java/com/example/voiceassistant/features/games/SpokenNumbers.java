package com.example.voiceassistant.features.games;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Reads whole numbers out of a spoken reply: "42", "forty two", "a hundred", "sixty-five". */
public final class SpokenNumbers {
    private SpokenNumbers() {}

    private static final Map<String, Integer> UNITS = new HashMap<>();
    private static final Map<String, Integer> TENS = new HashMap<>();

    static {
        String[] u = {"zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
                "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen"};
        for (int i = 0; i < u.length; i++) UNITS.put(u[i], i);
        UNITS.put("oh", 0);
        UNITS.put("nil", 0);
        String[] t = {"twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety"};
        for (int i = 0; i < t.length; i++) TENS.put(t[i], (i + 2) * 10);
        TENS.put("fourty", 40);
    }

    /** All numbers in reading order. Spelled-out numbers up to the thousands. */
    public static List<Integer> all(String text) {
        List<Integer> out = new ArrayList<>();
        if (text == null) return out;
        String s = text.toLowerCase(Locale.ROOT).replace('-', ' ').replace(",", "");
        String[] tokens = s.split("[^a-z0-9]+");
        int current = -1;   // number being built from words, -1 = none
        int total = 0;
        String last = "";   // kind of the previous number word: unit, ten, hundred, thousand
        for (String tok : tokens) {
            if (tok.isEmpty()) continue;
            if (tok.matches("\\d{1,9}")) {
                if (current >= 0) out.add(total + current);
                current = -1; total = 0; last = "";
                out.add(Integer.parseInt(tok));
                continue;
            }
            Integer unit = UNITS.get(tok);
            Integer ten = TENS.get(tok);
            Integer value = unit != null ? unit : ten;
            if (value != null) {
                // "twenty five" and "hundred and five" add up; "five five" starts a new number.
                boolean joins = last.equals("hundred") || last.equals("thousand") || (unit != null && last.equals("ten"));
                if (current >= 0 && !joins) { out.add(total + current); total = 0; current = -1; }
                current = (current < 0 ? 0 : current) + value;
                last = unit != null ? "unit" : "ten";
            } else if (tok.equals("hundred")) {
                current = (current <= 0 ? 1 : current) * 100;
                last = "hundred";
            } else if (tok.equals("thousand")) {
                total += (current <= 0 ? 1 : current) * 1000;
                current = 0;
                last = "thousand";
            } else if (tok.equals("and") && current >= 0) {
                continue;
            } else if (tok.equals("a") || tok.equals("an")) {
                if (current >= 0) { out.add(total + current); current = -1; total = 0; last = ""; }
            } else if (current >= 0) {
                out.add(total + current); current = -1; total = 0; last = "";
            }
        }
        if (current >= 0) out.add(total + current);
        return out;
    }

    /** The first number, or null. */
    public static Integer first(String text) {
        List<Integer> all = all(text);
        return all.isEmpty() ? null : all.get(0);
    }
}
