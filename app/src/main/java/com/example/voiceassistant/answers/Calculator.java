package com.example.voiceassistant.answers;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Evaluates spoken arithmetic on the device: "what is 25 times 4", "18 percent of 2500",
 * "square root of 144", "2 to the power of 10", "100 வகுத்தல் 4".
 */
public final class Calculator {
    private Calculator() {}

    private static final String[][] SPOKEN_OPERATORS = {
            {"multiplied by", "*"}, {"divided by", "/"}, {"to the power of", "^"}, {"raised to", "^"},
            {"plus", "+"}, {"add", "+"}, {"minus", "-"}, {"subtract", "-"}, {"times", "*"}, {"into", "*"},
            {"x", "*"}, {"over", "/"}, {"squared", "^2"}, {"cubed", "^3"},
            {"square root of", "√"}, {"root of", "√"}, {"sqrt of", "√"}, {"sqrt", "√"},
            {"கூட்டல்", "+"}, {"பிளஸ்", "+"}, {"கழித்தல்", "-"}, {"மைனஸ்", "-"}, {"பெருக்கல்", "*"},
            {"இன்டு", "*"}, {"வகுத்தல்", "/"}, {"வர்க்கமூலம்", "√"},
    };
    private static final Pattern PERCENT_OF = Pattern.compile(
            "(\\d+(?:\\.\\d+)?)\\s*(?:%|percent|per cent|சதவீதம்)\\s*(?:of)?\\s*(\\d+(?:\\.\\d+)?)");
    private static final Pattern FILLER = Pattern.compile(
            "\\b(what is|what's|whats|how much is|calculate|compute|equals|equal to|is|the|value of|please)\\b|என்ன|எவ்வளவு|=|\\?");

    private static final String NUM = "(-?\\d+(?:\\.\\d+)?)";
    /** "sum of 5 and 7", "product of 5 and 7", "difference between 10 and 7", "half of 300". */
    private static final String[][] PHRASES = {
            {"\\bsum of " + NUM + " and " + NUM + "\\b", "($1)+($2)"},
            {"\\bproduct of " + NUM + " and " + NUM + "\\b", "($1)*($2)"},
            {"\\bdifference between " + NUM + " and " + NUM + "\\b", "($1)-($2)"},
            {"\\bhalf of " + NUM + "\\b", "($1)/2"},
            {"\\b(?:a )?quarter of " + NUM + "\\b", "($1)/4"},
            {"\\bdouble (?:of )?" + NUM + "\\b", "($1)*2"},
    };

    /** The spoken result, or null when the text isn't a calculation. */
    public static String evaluate(String question) {
        String q = question.toLowerCase(Locale.ROOT).replace(",", "");
        for (String[] p : PHRASES) q = q.replaceAll(p[0], p[1]);
        Matcher pct = PERCENT_OF.matcher(q);
        if (pct.find()) {
            double result = Double.parseDouble(pct.group(1)) / 100 * Double.parseDouble(pct.group(2));
            return format(result);
        }
        String expr = q;
        for (String[] op : SPOKEN_OPERATORS) {
            String word = op[0];
            String regex = word.matches("[a-z ]+") ? "\\b" + Pattern.quote(word) + "\\b" : Pattern.quote(word);
            expr = expr.replaceAll(regex, " " + Matcher.quoteReplacement(op[1]) + " ");
        }
        expr = expr.replace('×', '*').replace('÷', '/');
        expr = FILLER.matcher(expr).replaceAll(" ").replaceAll("\\s+", "");
        // Must be a pure expression with at least one operator.
        if (expr.isEmpty() || !expr.matches("[0-9.+\\-*/^()√]+") || !expr.matches(".*[+\\-*/^√].*")
                || !expr.matches(".*\\d.*")) {
            return null;
        }
        try {
            Parser parser = new Parser(expr);
            double value = parser.parseExpression();
            if (parser.pos != expr.length() || Double.isNaN(value) || Double.isInfinite(value)) return null;
            return format(value);
        } catch (RuntimeException e) {
            return null;
        }
    }

    static String format(double value) {
        if (Math.abs(value - Math.rint(value)) < 1e-9 && Math.abs(value) < 1e15) {
            return String.format(Locale.ROOT, "%d", (long) Math.rint(value));
        }
        String s = String.format(Locale.ROOT, "%.4f", value);
        return s.replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    /** Recursive-descent parser: expression := term (+|- term)*, term := factor (*|/ factor)*, ... */
    private static final class Parser {
        final String s;
        int pos;

        Parser(String s) {
            this.s = s;
        }

        double parseExpression() {
            double v = parseTerm();
            while (pos < s.length()) {
                char c = s.charAt(pos);
                if (c == '+') { pos++; v += parseTerm(); }
                else if (c == '-') { pos++; v -= parseTerm(); }
                else break;
            }
            return v;
        }

        double parseTerm() {
            double v = parsePower();
            while (pos < s.length()) {
                char c = s.charAt(pos);
                if (c == '*') { pos++; v *= parsePower(); }
                else if (c == '/') {
                    pos++;
                    double d = parsePower();
                    if (d == 0) throw new ArithmeticException("division by zero");
                    v /= d;
                } else break;
            }
            return v;
        }

        double parsePower() {
            double base = parseUnary();
            if (pos < s.length() && s.charAt(pos) == '^') {
                pos++;
                return Math.pow(base, parsePower());
            }
            return base;
        }

        double parseUnary() {
            // "-2^2" is -(2^2): the sign binds looser than the power.
            if (pos < s.length() && s.charAt(pos) == '-') { pos++; return -parsePower(); }
            if (pos < s.length() && s.charAt(pos) == '√') { pos++; return Math.sqrt(parseUnary()); }
            return parsePrimary();
        }

        double parsePrimary() {
            if (pos < s.length() && s.charAt(pos) == '(') {
                pos++;
                double v = parseExpression();
                if (pos >= s.length() || s.charAt(pos) != ')') throw new IllegalArgumentException("missing )");
                pos++;
                return v;
            }
            int start = pos;
            while (pos < s.length() && (Character.isDigit(s.charAt(pos)) || s.charAt(pos) == '.')) pos++;
            if (start == pos) throw new IllegalArgumentException("number expected");
            return Double.parseDouble(s.substring(start, pos));
        }
    }
}
