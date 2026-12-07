package com.example.voiceassistant.features.expenses;

import com.example.voiceassistant.features.money.MoneyIntent;
import com.example.voiceassistant.features.money.Period;
import com.example.voiceassistant.utils.TextMatcher;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What a spending or card-bill question asks. Spending questions are recognised with the expense
 * tracker's {@link MoneyIntent} (so both features agree on the phrases), plus a few of our own.
 * Pure Java; input is the normalized English command. Null when it isn't ours.
 */
public final class ExpenseIntent {
    public enum Type { TOTAL, WHERE, BIGGEST, UNUSUAL, ALERTS_ON, ALERTS_OFF, CARD, CARD_PAID }

    public final Type type;
    /** Never null for spending questions (this month when none is named). */
    public Period period;
    public Spending.Filter filter = Spending.Filter.NONE;
    /** CARD / CARD_PAID: the bank or last 4 digits named, "" for none. */
    public String card = "";

    ExpenseIntent(Type type) {
        this.type = type;
    }

    private static final Pattern NOT_OURS = TextMatcher.keywords("remind me", "reminder", "set a", "note down",
            "budget", "debit card", "block my card", "block card", "card number", "apply for", "send money");
    private static final Pattern CARD = Pattern.compile("\\b(credit card|card bill|card bills|card statement|card due|"
            + "card payment|cc bill|(?:hdfc|icici|sbi|axis|kotak|amex|onecard|rbl|indusind|idfc|hsbc|citi|yes bank) card)\\b"
            + "|கிரெடிட் கார்டு");
    private static final Pattern CARD_TOPIC = Pattern.compile("\\b(bill|bills|due|dues|statement|minimum|outstanding|"
            + "pay|paid|payment|owe|amount)\\b|பில்");
    private static final Pattern CARD_PAID = Pattern.compile("\\b(i (?:have |just |already )?paid|i've paid|ive paid|"
            + "mark (?:it|that|my|the|this) .{0,40}?paid|mark (?:it|that|this) as paid|(?:it's|its|it is) paid|"
            + "paid (?:off )?(?:my|the) .{0,30}?card)\\b|கட்டிவிட்டேன்|கட்டிட்டேன்|கட்டியாச்சு");
    private static final Pattern PAID_QUESTION = Pattern.compile("^(did|have|has|is|was) ");
    private static final Pattern SPEND_WORDS = Pattern.compile("\\b(spend|spent|spending|expenses?)\\b");
    private static final Pattern ALERTS = Pattern.compile("\\b(spending|expense|unusual spending|card bill|credit card|card)"
            + " (alerts?|warnings?|reminders?|notifications?)\\b");
    private static final Pattern OFF = TextMatcher.keywords("stop", "turn off", "disable", "don't", "do not", "no more",
            "switch off", "mute", "நிறுத்து");
    private static final Pattern ON = TextMatcher.keywords("start", "turn on", "enable", "switch on", "resume");
    private static final Pattern UNUSUAL = Pattern.compile("\\b(unusual|strange|suspicious|odd) (spending|expenses?|payments?|transactions?)\\b"
            + "|\\bam i (over ?spending|spending too much)\\b|\\bspending too much\\b|\\boverspending\\b");
    private static final Pattern SUMMARY = Pattern.compile("\\b(spending|expense|expenses|money|bank) (summary|report)\\b"
            + "|\\b(?:real|actual|net) (?:spending|expenses?|spend)\\b"
            + "|\\bsummar(?:y|ise|ize) (?:of )?my (spending|expenses)\\b|\\bwhere (?:did|does|has|is) (?:all )?my money (?:go|going|gone)\\b");
    private static final Pattern ON_WHAT = Pattern.compile("\\b(?:spend|spent|spending|expenses?|paid|pay)\\s+(?:on|for|at|towards|with|in)\\s+(.+)$");
    private static final Pattern CATEGORY_BEFORE = Pattern.compile("\\b(\\S+) (?:expenses|expense|spending)\\b");
    private static final Pattern BANK = Pattern.compile("\\b(hdfc|icici|sbi|axis|kotak|amex|onecard|rbl|indusind|idfc|hsbc|citi|yes bank)\\b"
            + "|\\b(\\d{4})\\b");

    public static ExpenseIntent parse(String command) {
        if (command == null) return null;
        String c = command.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        if (c.isEmpty()) return null;
        boolean off = TextMatcher.contains(c, OFF);
        if (ALERTS.matcher(c).find() && (off || TextMatcher.contains(c, ON))) {
            return new ExpenseIntent(off ? Type.ALERTS_OFF : Type.ALERTS_ON);
        }
        if (TextMatcher.contains(c, NOT_OURS)) return null;
        if (CARD.matcher(c).find() && !SPEND_WORDS.matcher(c).find()) {
            if (!CARD_TOPIC.matcher(c).find()) return null;
            ExpenseIntent i = new ExpenseIntent(CARD_PAID.matcher(c).find() && !PAID_QUESTION.matcher(c).find()
                    ? Type.CARD_PAID : Type.CARD);
            Matcher b = BANK.matcher(c);
            if (b.find()) i.card = b.group(1) != null ? b.group(1) : b.group(2);
            return i;
        }
        if (UNUSUAL.matcher(c).find()) {
            ExpenseIntent i = new ExpenseIntent(Type.UNUSUAL);
            i.period = Period.of(Period.Kind.TODAY);
            return i;
        }
        ExpenseIntent i = null;
        if (SUMMARY.matcher(c).find()) {
            i = new ExpenseIntent(c.contains("money") && c.contains("where") ? Type.WHERE : Type.TOTAL);
        } else {
            MoneyIntent m = MoneyIntent.parse(c);
            if (m == null) return null;
            switch (m.type) {
                case TOTAL: i = new ExpenseIntent(Type.TOTAL); break;
                case BY_CATEGORY: i = new ExpenseIntent(Type.WHERE); break;
                case BIGGEST: i = new ExpenseIntent(Type.BIGGEST); break;
                default: return null;
            }
            i.filter = filter(c, m);
        }
        i.period = Period.find(c);
        if (i.period == null) i.period = Period.of(Period.Kind.THIS_MONTH);
        return i;
    }

    /** "on food" -> food; "on petrol" -> fuel; "at swiggy" -> payee words "swiggy". */
    static Spending.Filter filter(String c, MoneyIntent m) {
        Matcher on = ON_WHAT.matcher(c);
        if (on.find()) {
            String term = Period.strip(on.group(1)).replaceAll("^((the|my|a|an|all) )+", "")
                    .replaceAll("\\b(so far|in total|altogether|alone|only)$", "").trim();
            // "on my credit card", "from my bank account": how it was paid, not what for.
            term = term.replaceAll("^(?:(?:hdfc|icici|sbi|axis|kotak) )?(?:credit card|card|cards|upi|bank|bank account|account)$", "");
            if (!term.isEmpty() && !term.matches("(it|that|this|them|average|each day|a day|per day)")) {
                String cat = SpendCategories.fromName(term);
                return cat != null ? new Spending.Filter(cat, null) : new Spending.Filter(null, term);
            }
        }
        Matcher before = CATEGORY_BEFORE.matcher(c);
        while (before.find()) {
            String cat = SpendCategories.fromName(before.group(1));
            if (cat != null) return new Spending.Filter(cat, null);
        }
        if (m != null && m.filter != null) {
            if (m.filter.category != null) {
                String cat = SpendCategories.fromName(m.filter.category);
                return new Spending.Filter(cat != null ? cat : m.filter.category, null);
            }
            if (m.filter.term != null) {
                String cat = SpendCategories.fromName(m.filter.term);
                return cat != null ? new Spending.Filter(cat, null) : new Spending.Filter(null, m.filter.term);
            }
        }
        return Spending.Filter.NONE;
    }
}
