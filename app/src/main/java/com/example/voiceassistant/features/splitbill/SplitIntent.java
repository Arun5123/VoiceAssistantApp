package com.example.voiceassistant.features.splitbill;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Split-bill commands: a new split, "who owes me?", "how much does Ravi owe me?", "do I owe anyone?",
 * "Ravi paid me back (500)", "I paid Ravi back", "clear Ravi's dues". Pure Java; null when not ours
 * ("split screen", "how much do I owe on my credit card", "Ravi paid 500 for petrol" stay elsewhere).
 */
public final class SplitIntent {
    public enum Type { SPLIT, OWED, OWED_BY, SETTLED, I_SETTLED }

    public final Type type;
    public final String who;
    /** SETTLED / I_SETTLED: the amount, NaN for all of it. */
    public final double amount;

    SplitIntent(Type type, String who, double amount) {
        this.type = type;
        this.who = who == null ? "" : who;
        this.amount = amount;
    }

    private static final String NAME = "([a-z][a-z.']+(?: [a-z][a-z.']+)?)";
    private static final String AMOUNT = "(?: (?:rs\\.? ?|₹ ?)?(\\d+(?:\\.\\d{1,2})?)(?: rupees)?)?";
    private static final Pattern NOT_PEOPLE = Pattern.compile("\\b(?:card|credit|loan|bill|bills|emi|tax|bank|government|"
            + "electricity|rent|insurance)\\b");
    private static final Pattern OWED = Pattern.compile("^(?:so )?(?:who owes me(?: money| anything)?"
            + "|(?:does |do )?(?:anyone|anybody|someone|somebody) owes? me(?: money| anything)?"
            + "|who (?:hasn't|has not|haven't|have not|still hasn't) paid me back(?: yet)?"
            + "|who do i owe(?: money)?|do i owe (?:anyone|anybody|someone|somebody)(?: money| anything)?|what do i owe"
            + "|(?:show |read |check )?(?:my )?(?:split|splits|split bill|split bills) (?:ledger|balances?|dues|summary)"
            + "|how much (?:money )?(?:am i owed|do people owe me|is owed to me))$");
    private static final Pattern OWED_BY = Pattern.compile("^how much (?:does|do|did) " + NAME + " (?:still )?owe me$"
            + "|^(?:does|did) " + NAME + " (?:still )?owe me(?: money| anything)?$"
            + "|^how much do i owe " + NAME + "$|^do i owe " + NAME + "(?: money| anything)?$");
    private static final Pattern SETTLED = Pattern.compile("^" + NAME + " (?:has |have |just |finally |already )?"
            + "(?:paid me back|paid back|returned (?:the |my )?money|gave (?:me )?(?:the |my )?money back|gave me back|"
            + "settled up|settled|cleared (?:his|her|their) (?:dues|share)|sent (?:me )?(?:his|her|their) share)" + AMOUNT + "$"
            + "|^" + NAME + " paid me" + AMOUNT + " back$"
            + "|^(?:mark|clear) " + NAME + "(?:'s|s)? (?:dues|share|split|debt)(?: as)?(?: paid| settled| cleared)?$");
    private static final Pattern I_SETTLED = Pattern.compile("^i (?:have |just |already )?(?:paid|paid back|returned|gave) "
            + NAME + " back" + AMOUNT + "$|^i settled (?:up )?with " + NAME + "$|^i paid " + NAME + " back" + AMOUNT + "$");

    public static SplitIntent parse(String command, String original) {
        if (command == null) return null;
        String c = command.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        if (c.isEmpty()) return null;
        if (SplitParser.isSplit(c) || (original != null && SplitParser.isSplit(original))) return new SplitIntent(Type.SPLIT, "", Double.NaN);
        if (NOT_PEOPLE.matcher(c).find()) return null;
        if (OWED.matcher(c).matches()) return new SplitIntent(Type.OWED, "", Double.NaN);
        Matcher m = OWED_BY.matcher(c);
        if (m.matches()) return new SplitIntent(Type.OWED_BY, first(m), Double.NaN);
        m = I_SETTLED.matcher(c);
        if (m.matches()) return new SplitIntent(Type.I_SETTLED, first(m), amount(m));
        m = SETTLED.matcher(c);
        if (m.matches()) {
            String who = first(m);
            if (who.toLowerCase(Locale.ROOT).matches("(?:i|he|she|they|someone|somebody|nobody|everyone|it|you|we)")) return null;
            return new SplitIntent(Type.SETTLED, who, amount(m));
        }
        return null;
    }

    /** The first name group. */
    private static String first(Matcher m) {
        for (int i = 1; i <= m.groupCount(); i++) {
            String g = m.group(i);
            if (g != null && !g.matches("\\d.*")) return SplitParser.cap(g.trim());
        }
        return "";
    }

    private static double amount(Matcher m) {
        for (int i = 1; i <= m.groupCount(); i++) {
            String g = m.group(i);
            if (g != null && g.matches("\\d+(?:\\.\\d{1,2})?")) return Double.parseDouble(g);
        }
        return Double.NaN;
    }
}
