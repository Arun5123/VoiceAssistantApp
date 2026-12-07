package com.example.voiceassistant.features.tamil;

import java.util.HashMap;
import java.util.Map;

/** Small word helpers for {@link TamilCommands}: spoken numbers up to a few thousand and word counts. */
final class TamilCommandsWords {
    private TamilCommandsWords() {}

    private static final Map<String, Integer> UNITS = new HashMap<>();

    static {
        String[] small = {"zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
                "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen"};
        for (int i = 0; i < small.length; i++) UNITS.put(small[i], i);
        String[] tens = {"twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety"};
        for (int i = 0; i < tens.length; i++) UNITS.put(tens[i], (i + 2) * 10);
        UNITS.put("first", 1);
    }

    /**
     * The first run of number words in the text ("kural three hundred and ninety one" -> 391), or 0.
     * "a hundred" counts as 100. A lone "one" ("tell me one kural") is ignored.
     */
    static int wordsToNumber(String text) {
        String[] w = text.toLowerCase().replace('-', ' ').split("\\s+");
        int total = 0, current = 0;
        boolean started = false, big = false;
        int words = 0;
        for (int i = 0; i < w.length; i++) {
            String s = w[i];
            Integer u = UNITS.get(s);
            if (u != null && !s.equals("first")) {
                current += u;
                started = true;
                words++;
            } else if (s.equals("hundred")) {
                current = (current == 0 ? 1 : current) * 100;
                started = big = true;
                words++;
            } else if (s.equals("thousand")) {
                total += (current == 0 ? 1 : current) * 1000;
                current = 0;
                started = big = true;
                words++;
            } else if (started && s.equals("and")) {
                continue;
            } else if (started) {
                break;
            }
        }
        int n = total + current;
        if (!started) return 0;
        if (!big && words == 1 && n == 1) return 0;
        return n;
    }

    static int count(String text) {
        String t = text == null ? "" : text.trim();
        return t.isEmpty() ? 0 : t.split("\\s+").length;
    }
}
