package com.example.voiceassistant.features.money;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Finds a rupee amount in a spoken command: digits ("1,250", "1 25 000" after the recognizer's commas
 * became spaces, "99.50"), shorthand ("2k", "1.5 lakh") and words ("two and a half thousand",
 * "one lakh twenty five thousand"). Pure Java so it can be unit-tested.
 */
public final class MoneyParser {
    private MoneyParser() {}

    /** An amount found in {@link #prep(String)} output, as token positions. */
    public static final class Amount {
        public final double value;
        /** First and last-exclusive token of the number itself. */
        public final int start, end;
        /** Token range including currency words right before/after the number. */
        public final int spanStart, spanEnd;
        public final boolean hasCurrency;
        public final List<String> tokens;

        Amount(double value, int start, int end, int spanStart, int spanEnd, boolean hasCurrency, List<String> tokens) {
            this.value = value;
            this.start = start;
            this.end = end;
            this.spanStart = spanStart;
            this.spanEnd = spanEnd;
            this.hasCurrency = hasCurrency;
            this.tokens = tokens;
        }

        /** The word after the amount and its currency, or "" at the end. */
        public String nextWord() {
            return spanEnd < tokens.size() ? tokens.get(spanEnd) : "";
        }

        /** The command with the amount (and its currency words) removed. */
        public String remainder() {
            List<String> rest = new ArrayList<>(tokens.subList(0, spanStart));
            rest.addAll(tokens.subList(spanEnd, tokens.size()));
            return String.join(" ", rest);
        }
    }

    static final Set<String> CURRENCY = new HashSet<>(Arrays.asList(
            "rupees", "rupee", "rs", "inr", "₹", "bucks", "ரூபாய்", "ரூ", "only"));

    private static final Map<String, Integer> UNITS = new HashMap<>();
    private static final Map<String, Double> MULTIPLIERS = new HashMap<>();

    static {
        String[] ones = {"zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
                "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen"};
        for (int i = 0; i < ones.length; i++) UNITS.put(ones[i], i);
        String[] tens = {"twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety"};
        for (int i = 0; i < tens.length; i++) UNITS.put(tens[i], (i + 2) * 10);
        UNITS.put("fourty", 40);
        MULTIPLIERS.put("thousand", 1e3);
        MULTIPLIERS.put("thousands", 1e3);
        MULTIPLIERS.put("k", 1e3);
        MULTIPLIERS.put("lakh", 1e5);
        MULTIPLIERS.put("lakhs", 1e5);
        MULTIPLIERS.put("lac", 1e5);
        MULTIPLIERS.put("lacs", 1e5);
        MULTIPLIERS.put("lakh's", 1e5);
        MULTIPLIERS.put("million", 1e6);
        MULTIPLIERS.put("crore", 1e7);
        MULTIPLIERS.put("crores", 1e7);
    }

    /** Lower-cases and splits glued forms ("₹500", "rs.500", "2k") so the number becomes its own token. */
    public static String prep(String text) {
        if (text == null) return "";
        String t = text.toLowerCase(Locale.ROOT)
                .replace("₹", " ₹ ")
                .replace("/-", " ")
                .replaceAll("(?<=\\d),(?=\\d)", "")
                .replaceAll("\\brs\\.?(?=\\s|\\d|$)", " rs ")
                .replaceAll("(\\d)(k|lakhs?|lacs?|crores?|thousand|rupees?|rs)\\b", "$1 $2")
                .replaceAll("[,!?;]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        // The recognizer writes "1,25,000"; normalize() turned the commas into spaces: rejoin the groups.
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("\\b\\d{1,3}(?:(?: \\d{3})+|(?: \\d{2})* \\d{3})\\b").matcher(t);
        // StringBuffer: Matcher's StringBuilder overloads are API 34+ (minSdk is 26).
        StringBuffer sb = new StringBuffer();
        while (m.find()) m.appendReplacement(sb, m.group().replace(" ", ""));
        m.appendTail(sb);
        return sb.toString().replaceAll("(?<=\\d)\\.(?!\\d)", "").trim();
    }

    /** Parses the whole text as a number ("two thousand", "2.5k"), or returns NaN. */
    public static double parseNumber(String text) {
        Amount a = find(text);
        if (a == null || a.start != 0 || a.end != a.tokens.size()) return Double.NaN;
        return a.value;
    }

    /**
     * Finds the amount in a command. When several numbers appear, the one next to a currency word
     * wins ("paid for 2 coffees 120 rupees"), otherwise the first.
     */
    public static Amount find(String text) {
        List<String> tokens = new ArrayList<>(Arrays.asList(prep(text).split(" ")));
        if (tokens.size() == 1 && tokens.get(0).isEmpty()) return null;
        Amount first = null;
        for (int i = 0; i < tokens.size(); i++) {
            Amount a = runAt(tokens, i);
            if (a == null) continue;
            if (a.hasCurrency) return a;
            if (first == null) first = a;
            i = a.end - 1;
        }
        return first;
    }

    private static boolean isDigits(String s) {
        return s.matches("\\d+(\\.\\d+)?");
    }

    private static boolean isMultiplier(String s) {
        return MULTIPLIERS.containsKey(s) || s.equals("hundred") || s.equals("hundreds");
    }

    private static String at(List<String> tokens, int i) {
        return i < tokens.size() ? tokens.get(i) : "";
    }

    /** Reads one number starting at token i, or null when no number starts there. */
    private static Amount runAt(List<String> tokens, int i) {
        String t0 = tokens.get(i);
        boolean startsOk = isDigits(t0) || UNITS.containsKey(t0)
                || (t0.equals("a") && isMultiplier(at(tokens, i + 1)))
                || (t0.equals("half") && at(tokens, i + 1).equals("a") && isMultiplier(at(tokens, i + 2)));
        if (!startsOk) return null;
        // "a" alone ("a hundred") is fine, but "one" in "one plate" is not an amount without digits around.
        double total = 0, current = 0;
        String last = ""; // "digit", "unit", "tens", "hundred", "mult", "half"
        int j = i;
        while (j < tokens.size()) {
            String t = tokens.get(j);
            if (isDigits(t)) {
                if (!last.isEmpty() && !last.equals("mult") && !last.equals("hundred") && !last.equals("and")) break;
                current += Double.parseDouble(t);
                last = "digit";
            } else if (UNITS.containsKey(t)) {
                int v = UNITS.get(t);
                boolean ok = last.isEmpty() || last.equals("mult") || last.equals("hundred") || last.equals("and")
                        || (last.equals("tens") && v > 0 && v < 10);
                if (!ok) break;
                current += v;
                last = v >= 20 && v % 10 == 0 ? "tens" : "unit";
            } else if (t.equals("hundred") || t.equals("hundreds")) {
                if (last.equals("hundred") || last.equals("mult") && current == 0 && total > 0) break;
                current = (current == 0 ? 1 : current) * 100;
                last = "hundred";
            } else if (MULTIPLIERS.containsKey(t)) {
                if (last.isEmpty()) break;
                double m = MULTIPLIERS.get(t);
                if (current == 0) current = 1;
                // "one crore twenty lakh": a bigger multiplier after a smaller one scales everything so far.
                if (total > 0 && total < m) {
                    total = (total + current) * m;
                } else {
                    total += current * m;
                }
                current = 0;
                last = "mult";
            } else if (t.equals("a") && isMultiplier(at(tokens, j + 1)) && (last.isEmpty() || last.equals("half"))) {
                if (last.isEmpty()) current = 1;
                last = "a";
            } else if (t.equals("half") && last.isEmpty()) {
                current = 0.5;
                last = "half";
            } else if (t.equals("and") && at(tokens, j + 1).equals("a") && at(tokens, j + 2).equals("half")
                    && !last.isEmpty()) {
                current += 0.5;
                j += 3;
                last = "unit";
                continue;
            } else if (t.equals("and") && (last.equals("hundred") || last.equals("mult"))
                    && (UNITS.containsKey(at(tokens, j + 1)) || isDigits(at(tokens, j + 1)))) {
                last = "and";
                j++;
                continue;
            } else {
                break;
            }
            j++;
        }
        if (last.equals("and") || last.equals("a") || last.equals("half")) return null;
        double value = total + current;
        if (j == i || value <= 0) return null;
        int spanStart = i, spanEnd = j;
        boolean currency = false;
        while (spanStart > 0 && CURRENCY.contains(tokens.get(spanStart - 1)) && !tokens.get(spanStart - 1).equals("only")) {
            spanStart--;
            currency = true;
        }
        while (spanEnd < tokens.size() && CURRENCY.contains(tokens.get(spanEnd))) {
            if (!tokens.get(spanEnd).equals("only")) currency = true;
            spanEnd++;
        }
        return new Amount(value, i, j, spanStart, spanEnd, currency, tokens);
    }
}
