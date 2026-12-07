package com.example.voiceassistant.features.billcards;

import com.example.voiceassistant.features.billdue.Billers;

import java.time.LocalDate;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What a general bills sentence asks. Pure Java; the input is the normalized English command. Since the bills merge (batch 17)
 * every general bills question is ours, with or without a time ("any pending bills", "any bills due", "my bills", "pay my bills",
 * "what bills are due this week", "what do I need to pay this week", "bill due dates"): one answer from {@link BillsAnswer}.
 * Null when a specialist owns it: one named bill's date ("when is my electricity bill due": billdue), "did I pay the rent"
 * (billcheck), plans / afford / pay order / salary (billplan), validity and balance (plan), spending (expenses), reminders, alerts
 * and anything about the past.
 */
public final class BillCardsIntent {
    public enum Type { LIST, RECHARGE }

    /** The time a question asks about; ALL when it says none. */
    public enum Period { ALL, SOON, WEEK, NEXT_WEEK, TWO_WEEKS, MONTH, NEXT_MONTH, DAYS }

    public final Type type;
    /** A bill type named in the question ("electricity", "mobile"...), or "" for all. */
    public final String only;
    public final Period period;
    /** DAYS: how many days ahead ("in the next 10 days"). */
    public final int days;
    /** "remind me to pay the pending bills": the one answer, then the morning reminder offer (P22). */
    public final boolean remind;

    BillCardsIntent(Type type, String only) {
        this(type, only, Period.ALL, 0, false);
    }

    BillCardsIntent(Type type, String only, Period period, int days) {
        this(type, only, period, days, false);
    }

    BillCardsIntent(Type type, String only, Period period, int days, boolean remind) {
        this.type = type;
        this.only = only == null ? "" : only;
        this.period = period == null ? Period.ALL : period;
        this.days = days;
        this.remind = remind;
    }

    /** A general bills answer for everything (the SMS feature's fallback uses it). */
    public static BillCardsIntent all() {
        return new BillCardsIntent(Type.LIST, "");
    }

    /** Asking about the past: "what bills did I pay last month" is not a pending-bills question. */
    private static final Pattern PAST = Pattern.compile("\\b(?:last (?:week|month|year|few days)|yesterday|past|previous|ago|earlier this)\\b");
    private static final Pattern NOT_OURS = Pattern.compile("\\b(?:remind me|reminder|set a|add|plan|planner|planning|schedule|organi[sz]e|sort out|"
            + "map out|lay out|calendar|overview|afford|enough|left after|salary|how much did i|did i pay|have i paid|did i|first|order|"
            + "prioriti[sz]e|split|alerts?|stop|turn off|turn on|spent|spend|spending|expenses?|history|paid bills?|expire[sd]?|validity|"
            + "balance|scan|send|share|email|mail|delete|remove|explain|photo|picture|download|print|save|split)\\b");
    private static final String BILLS = "(?:bills?|dues|payments)";
    private static final String PENDING = "(?:pending|unpaid|outstanding|overdue|remaining|waiting)";
    private static final Pattern LIST = Pattern.compile(
            // "any pending bills", "show my unpaid bills", "pending bills", "what are my pending bills"
            "\\b" + PENDING + " (?:\\w+ )?" + BILLS + "\\b"
                    // "what bills are pending", "which bills are unpaid", "bills pending", "bills to pay", "what bills do i have to pay"
                    + "|\\b" + BILLS + " (?:are |is )?(?:" + PENDING + "|to pay|left to pay|yet to (?:be )?paid?)\\b"
                    + "|\\b(?:what|which) (?:all )?bills (?:do i|should i|have i|must i) (?:have to |need to |got to )?(?:pay|owe)\\b"
                    // "do i have any bills to pay", "do i have bills pending", "have i got any bills to pay"
                    + "|\\b(?:do i have|have i got|is there|are there|got) (?:any |some |a |an )?(?:other )?" + BILLS + " (?:to pay|left to pay|pending|unpaid|waiting)\\b"
                    // "show bill cards", "open my bill cards"
                    + "|\\bbill cards?\\b"
                    + "|\\b(?:anything|something|what) (?:is |do i have )?(?:pending|to pay|due)\\b.*\\b" + BILLS + "\\b"
                    // merged in batch 17: "any bills due", "what bills are due this week", "bills due this month", "bill due dates",
                    // "what bills are coming up", "upcoming bills"
                    + "|\\bbills? (?:are |is )?(?:due|coming up|coming|upcoming)\\b|\\b(?:upcoming|due) bills?\\b"
                    // "my bills", "pay my bills", "show my bills", "do i have any bills", "any bills this week", "list all my bills"
                    + "|\\b(?:my|all|any|some|the|all my|all the) (?:\\w+ )?bills\\b"
                    // "what bills do i have", "which bills are there"
                    + "|\\b(?:what|which) (?:all )?bills\\b"
                    // "any bill payments due", "any dues", "my dues"
                    // "bills next month", "my bills this week"
                    + "|^(?:my |all |all my )?bills (?:for |due |in )?(?:this|next|the coming) (?:week|month)$"
                    + "|\\bbill payments? (?:are |is )?(?:due|pending)\\b|\\b(?:any|my|all) dues\\b"
                    // "what do i need to pay this week", "what do i have to pay"
                    + "|^(?:so )?what (?:all )?(?:do|will|should) i (?:need|have|got) to pay(?: (?:for |in )?(?:this|next|the coming) (?:week|month)"
                    + "| today| tomorrow| soon)?$");
    private static final Pattern RECHARGE = Pattern.compile(
            // "when is my recharge due", "is my recharge due", "any recharge due", "recharge due"
            "\\brecharges? (?:is |are )?due\\b|\\bdue recharges?\\b"
                    + "|\\b(?:when|what day|which day) (?:do i|should i|must i|shall i|will i|to) (?:need to |have to |want to )?recharge\\b"
                    + "|\\bwhen (?:is|are) (?:my|the) (?:\\w+ )?recharges?\\b"
                    + "|\\b(?:any|which|what) (?:\\w+ )?recharges? (?:pending|due|left|to do)\\b"
                    + "|\\bdo i (?:need|have) to recharge\\b");
    private static final Pattern WITH_EXPIRY = Pattern.compile("\\b(?:expire[sd]?|expiry|validity|ends?|run out|data|balance|talk ?time)\\b");
    /** One named bill's date stays with billdue: "when is my electricity bill due", "what's my EB bill due date". */
    private static final Pattern ONE_BILL = Pattern.compile("\\bbill\\b|\\bemis?\\b|\\bpremium\\b");
    private static final Pattern DAYS_AHEAD = Pattern.compile("\\b(?:next|in|within) (?:the next )?(\\d{1,2}) days\\b");
    /**
     * P22: "remind me to pay the pending bills" asks for a reminder about the bills; the one answer is its reminder, with billdue's
     * morning offer. The lead is taken off before the general checks. A time in the sentence ("remind me tomorrow to pay...") is a
     * real, timed reminder and stays the built-in's.
     */
    private static final Pattern REMIND_PAY = Pattern.compile(
            "^(?:please |jarvis )?(?:remind me|reminder)(?: to)?\\s+(?:pay|settle|clear|remember to pay)\\s+");
    private static final Pattern TIME_WORDS = Pattern.compile(
            "\\b(?:today|tonight|tomorrow|at \\d|on (?:mon|tues|wednes|thurs|fri|satur|sun)day|"
                    + "in \\d+ (?:minutes?|hours?|days?|weeks?)|every (?:day|week|month|morning|evening))\\b");

    public static BillCardsIntent parse(String command) {
        if (command == null) return null;
        String c = command.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        if (c.isEmpty() || c.length() > 90) return null;
        if (PAST.matcher(c).find()) return null;
        boolean remind = false;
        String q = c;
        Matcher rm = REMIND_PAY.matcher(c);
        if (rm.find() && !TIME_WORDS.matcher(c).find()) {
            remind = true;
            q = c.substring(rm.end()).trim();
        }
        if (q.isEmpty()) return null;
        if (RECHARGE.matcher(q).find() && !WITH_EXPIRY.matcher(q).find()
                && !q.matches(".*\\b(?:remind|set|add|change)\\b.*")) return new BillCardsIntent(Type.RECHARGE, "");
        if (NOT_OURS.matcher(q).find()) return null;
        if (!LIST.matcher(q).find()) return null;
        String named = Billers.canonical(q);
        // A question about one named bill (singular) is billdue's; "any pending electricity bills" filters the list.
        if (!Billers.fromQuestion(q).isEmpty() && !q.matches(".*\\b(?:bills|dues)\\b.*") && ONE_BILL.matcher(q).find()) return null;
        String type = BillTypes.normalize(named).equals(BillTypes.OTHER) ? "" : BillTypes.normalize(named);
        int[] days = new int[1];
        Period p = period(q, days);
        return new BillCardsIntent(Type.LIST, type, p, days[0], remind);
    }

    /** The time asked about; {@code days[0]} gets the count for DAYS. */
    static Period period(String c, int[] days) {
        Matcher d = DAYS_AHEAD.matcher(c);
        if (d.find()) {
            int n = Integer.parseInt(d.group(1));
            if (n == 7) return Period.WEEK;
            if (n > 0) {
                days[0] = n;
                return Period.DAYS;
            }
        }
        if (c.matches(".*\\b(?:today|tonight|tomorrow)\\b.*")) return Period.SOON;
        if (c.matches(".*\\b(?:next (?:two|2) weeks|next (?:15|fifteen) days|coming weeks|fortnight)\\b.*")) return Period.TWO_WEEKS;
        if (c.contains("next month")) return Period.NEXT_MONTH;
        if (c.contains("next week")) return Period.NEXT_WEEK;
        if (c.matches(".*\\b(?:this week|coming week|next seven days|next few days|this weekend|coming days)\\b.*")) return Period.WEEK;
        if (c.matches(".*\\b(?:this month|rest of the month|month end|end of the month|coming month)\\b.*")) return Period.MONTH;
        return Period.ALL;
    }

    /** The first and last day the period covers, or null for ALL. */
    LocalDate[] range(LocalDate today) {
        switch (period) {
            case SOON:
                return new LocalDate[]{today, today.plusDays(1)};
            case WEEK:
                return new LocalDate[]{today, today.plusDays(6)};
            case NEXT_WEEK:
                return new LocalDate[]{today.plusDays(7), today.plusDays(13)};
            case TWO_WEEKS:
                return new LocalDate[]{today, today.plusDays(13)};
            case MONTH:
                return new LocalDate[]{today, today.withDayOfMonth(today.lengthOfMonth())};
            case NEXT_MONTH:
                LocalDate first = today.plusMonths(1).withDayOfMonth(1);
                return new LocalDate[]{first, first.withDayOfMonth(first.lengthOfMonth())};
            case DAYS:
                return new LocalDate[]{today, today.plusDays(Math.max(0, days))};
            default:
                return null;
        }
    }

    @Override
    public String toString() {
        return type + (only.isEmpty() ? "" : "/" + only) + (period == Period.ALL ? "" : "@" + period + (period == Period.DAYS ? days : ""))
                + (remind ? "+remind" : "");
    }
}
