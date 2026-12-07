package com.example.voiceassistant.features.schemes;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What an interest-scheme sentence asks. Pure Java; input is the normalized English command. Null
 * when it isn't ours: loans, EMIs, "dollar rate", "gold rate" and a plain "what is PPF" stay where
 * they were.
 */
public final class SchemeIntent {
    public enum Type { BEST, FD_RATES, RATE_OF, WHERE, MATURITY, SET_MY_FD, UPDATE_RATE }

    public final Type type;
    /** The command, for picking the schemes it names. */
    public final String text;
    /** Rupees named (WHERE, MATURITY), else 0. */
    public final double amount;
    /** The time span named, in days, else 0. */
    public final int days;
    /** SET_MY_FD / UPDATE_RATE: the percentage said. */
    public final double percent;

    SchemeIntent(Type type, String text, double amount, int days, double percent) {
        this.type = type;
        this.text = text;
        this.amount = amount;
        this.days = days;
        this.percent = percent;
    }

    private static final Pattern NOT_OURS = Pattern.compile("\\b(?:loans?|emis?|credit cards?|repo|lending|mortgage|overdraft|borrow|borrowing|"
            + "remind me|reminder|dollar|gold|silver|exchange rate|petrol|diesel|share price|stock price|open|close my|break my|book an?|create an?)\\b");
    private static final Pattern FD = Pattern.compile("\\b(?:fds?|fixed deposits?|bank deposits?|term deposits?|time deposits?)\\b");
    private static final Pattern RATE = Pattern.compile("\\b(?:interest|rates?|returns?|percent|percentage|how much does|what does .{1,30} (?:pay|give))\\b");
    private static final Pattern SCHEME_WORDS = Pattern.compile("\\b(?:(?:interest|savings?|small savings?|post office|government|govt|deposit) (?:schemes?|plans?|options?)"
            + "|small savings? (?:rates?|interest)|schemes? (?:gives?|pays?|has|with|have|for) .{0,20}(?:interest|returns?)|post office (?:interest )?rates?"
            + "|(?:best|highest|safest|top) (?:interest|returns?)(?: rates?)?(?: scheme| schemes)?$|savings? schemes?)\\b");
    private static final Pattern WHERE = Pattern.compile("\\b(?:where|which (?:scheme|bank|place|option)|best (?:place|way|scheme|option)|how (?:should|can|do) i)\\b.*"
            + "\\b(?:keep|put|park|invest|deposit|save|grow)\\b");
    private static final Pattern MATURITY = Pattern.compile("\\bhow much (?:will|would|does|do|can) .*\\b(?:become|grow|be worth|give|fetch|earn|get|make|return)\\b"
            + "|\\bmaturity (?:value|amount)\\b|\\bwhat (?:will|would) .* (?:become|be worth|grow to)\\b");
    private static final Pattern MY_FD = Pattern.compile("^(?:my|our) (?:fd|fixed deposit|bank deposit)(?: interest)?(?: rate)? (?:is|gives|earns|pays|gets|is at|at)"
            + " (?:me )?(?:at )?\\d+(?:\\.\\d+)? ?(?:percent|per cent|%)(?: interest)?$"
            + "|^i (?:get|earn|am getting|am earning) \\d+(?:\\.\\d+)? ?(?:percent|per cent|%)(?: interest)? (?:on|for|from|in) my (?:fd|fixed deposit)$");
    private static final Pattern UPDATE = Pattern.compile("^(?:please )?(?:update|change|set|correct|make) (?:the )?(.+?) (?:interest )?rate (?:to|as|is now|at)"
            + " \\d+(?:\\.\\d+)? ?(?:percent|per cent|%)?$|^(?:the )?(.+?) (?:interest )?rate is now \\d+(?:\\.\\d+)? ?(?:percent|per cent|%)$");
    private static final Pattern DEFINITION = Pattern.compile("^(?:what is|what's|what are|define|explain|tell me about|how does|how do|who can open|how to open)\\b"
            + "(?!.*\\b(?:rates?|interest|returns?|percent)\\b).*");

    public static SchemeIntent parse(String command) {
        if (command == null) return null;
        String c = command.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        if (c.isEmpty() || c.length() > 140) return null;
        boolean fd = FD.matcher(c).find();
        if (MY_FD.matcher(c).matches()) return new SchemeIntent(Type.SET_MY_FD, c, 0, 0, Amounts.percent(c));
        Matcher u = UPDATE.matcher(c);
        if (u.matches()) {
            String named = u.group(1) != null ? u.group(1) : u.group(2);
            double pct = lastNumber(c);
            if (!Schemes.named(named, Schemes.all(null), FD.matcher(named).find()).isEmpty() && pct > 0 && pct < 20) {
                return new SchemeIntent(Type.UPDATE_RATE, named, 0, 0, pct);
            }
            return null;
        }
        if (NOT_OURS.matcher(c).find()) return null;
        boolean scheme = !Schemes.named(c, Schemes.all(null), fd).isEmpty();
        boolean schemeWords = SCHEME_WORDS.matcher(c).find();
        double amount = Amounts.rupees(c);
        int days = Amounts.days(c);
        if (MATURITY.matcher(c).find() && amount > 0 && (scheme || fd)) return new SchemeIntent(Type.MATURITY, c, amount, days, 0);
        if (WHERE.matcher(c).find() && amount > 0) return new SchemeIntent(Type.WHERE, c, amount, days, 0);
        if (DEFINITION.matcher(c).matches()) return null;
        if (scheme && (RATE.matcher(c).find() || fd)) return new SchemeIntent(Type.RATE_OF, c, amount, days, 0);
        if (fd && (RATE.matcher(c).find() || c.matches(".*\\b(?:best|highest|compare|which bank|top)\\b.*"))) {
            return new SchemeIntent(Type.FD_RATES, c, amount, days, 0);
        }
        if (schemeWords) return new SchemeIntent(Type.BEST, c, amount, days, 0);
        return null;
    }

    private static double lastNumber(String c) {
        Matcher m = Pattern.compile("(\\d+(?:\\.\\d+)?) ?(?:percent|per cent|%)?$").matcher(c);
        return m.find() ? Double.parseDouble(m.group(1)) : 0;
    }
}
