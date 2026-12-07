package com.example.voiceassistant.features.money;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Works out what a money command asks for. Pure Java: input is the normalized English command
 * (lower-case, punctuation stripped). Returns null for anything that isn't a money command, so
 * currency conversions ("how much is 50 euros in rupees") and general questions fall through.
 */
public final class MoneyIntent {
    public enum Type {
        ADD_EXPENSE, ADD_INCOME, TOTAL, INCOME_TOTAL, LIST, BIGGEST, BY_CATEGORY, BALANCE,
        DELETE_LAST, CLEAR_ALL, SET_BUDGET, BUDGET_STATUS, CLEAR_BUDGET,
        /** "I paid the electricity bill": an expense without an amount, so ask for it. */
        NEED_AMOUNT
    }

    public final Type type;
    public double amount;
    public String category;
    public String note = "";
    /** Days back for a new entry ("yesterday" = 1). */
    public int daysAgo;
    /** For queries; null when the user didn't name one. */
    public Period period;
    public Ledger.Filter filter = Ledger.Filter.NONE;
    /** For DELETE_LAST: TRUE income, FALSE expense, null either. */
    public Boolean incomeScope;

    MoneyIntent(Type type) {
        this.type = type;
    }

    private static Pattern p(String regex) {
        return Pattern.compile(regex);
    }

    // Commands owned by other features: never treat them as money entries.
    private static final Pattern NOT_OURS = p("\\b(remind me|reminder|remind|note down|take a note|make a note|"
            + "write down|remember that|alarm|timer|convert|exchange rate|in dollars|to dollars|in euros|"
            + "send money|transfer money|upi|gpay|google pay|phonepe|paytm|bank balance|account balance|"
            + "balance in my account|data balance|talktime|main balance|sim balance|recharge balance|"
            + "message|msg|sms|whatsapp|telegram|text|email|mail|send|tell \\S+ that|search|google|calendar)\\b");
    private static final Pattern FIRST_PERSON = p("\\b(i|my|me|i've|i'm|im|ive|mine)\\b|எவ்வளவு செலவ");
    private static final Pattern FOREIGN = p("\\b(dollars?|usd|euros?|eur|pounds?|gbp|dirhams?|aed|yen|ringgit|"
            + "riyals?|dinars?|bitcoins?)\\b");
    private static final Pattern QUESTION = p("^(how|what|what's|whats|when|where|why|who|which|did|do|does|"
            + "should|can|could|would|will|is|are|was|were|shall|tell me)\\b");

    private static final Pattern DELETE_LAST = p("\\b(delete|remove|undo|erase|cancel|scratch|discard)\\b.*\\b(last|latest|previous|recent)\\b"
            + ".*\\b(expense|expenses|entry|income|transaction|spend|spending|payment|record)\\b");
    private static final Pattern UNDO_THAT = p("^(undo|delete|remove) (that|this) (expense|entry|income|payment)$");
    private static final Pattern CLEAR_ALL = p("\\b(delete|clear|remove|erase|reset|wipe)\\b (?:out )?(?:all )?(?:of )?(?:my |the )?"
            + "(expenses|expense data|expense history|expense records|spending history|spending records|money records|expense tracker)\\b");

    private static final Pattern BUDGET = p("\\bbudget\\b");
    private static final Pattern BUDGET_CLEAR = p("\\b(remove|clear|delete|cancel|turn off|disable|stop|reset)\\b.*\\bbudget\\b|\\bno budget\\b");
    private static final Pattern BUDGET_SET = p("\\b(set|change|update|make|fix|keep|increase|reduce|raise|lower|put)\\b.*\\bbudget\\b"
            + "|\\bbudget (is|to|at|as|of|should be|will be)\\b|\\bmy (monthly )?budget\\b \\S+|^(monthly )?budget\\b");
    private static final Pattern CAN_SPEND = p("\\bhow much (more )?(money )?can i (still )?spend\\b|\\bam i over (my )?budget\\b");

    private static final Pattern BALANCE = p("\\bmy (net |monthly )?balance\\b|\\bbalance (this|last|for|in|so far|till)\\b|\\bhow much (money )?(did|have) i (save|saved)\\b|\\bmy savings\\b"
            + "|\\bincome minus (spending|expenses?)\\b|\\bnet savings\\b|\\bam i in (the )?(profit|loss|red|green)\\b");
    private static final Pattern INCOME_TOTAL = p("\\bhow much (money )?(did|have) i (earn|earned|receive|received|get|got|make|made)\\b"
            + "|\\b(my|total) (income|earnings)\\b|\\bhow much (is|was) my (income|salary|earnings)\\b");
    private static final Pattern LIST = p("\\b(show|list|read|tell|give|display|open|check|what are|what were|go through)( me)?( out)? (all )?(of )?my "
            + "(recent |latest |last few )?(expenses|expense list|expense report|expense summary|spendings?|transactions|money records|income and expenses)\\b"
            + "|^(my )?(recent |latest )?expenses$|\\bexpense (report|summary|list|details)\\b|\\b(recent|latest|last few) (expenses|transactions)\\b");
    private static final Pattern BY_CATEGORY = p("\\b(where|what) (did|have|do) i (spend|spent)( the)? most\\b|\\bspen[dt] (the )?most (on|money)\\b"
            + "|\\bwhere (did|does|is) (all )?my money (go|going|gone)\\b|\\b(spending|expenses?) by category\\b"
            + "|\\bcategory wise\\b|\\b(spending|expense) breakdown\\b|\\bbreakdown of (my )?(spending|expenses)\\b");
    private static final Pattern BIGGEST = p("\\b(biggest|largest|highest|costliest|maximum|max|top|single biggest|most expensive|largest single)"
            + " (expense|expenses|spend|spending|purchase|payment|bill)\\b");
    private static final Pattern TOTAL = p("\\bhow much (money )?(did|have|had|do) i (really |actually |truly )?(spend|spent|pay|paid)\\b|\\bhow much i (spend|spent|paid)\\b"
            + "|\\bwhat (did|have) i (really )?spen[dt]\\b|\\b(?:total|real|actual|net) (spending|expenses?|spent|spend)\\b"
            + "|\\bhow much (is|was|are|were) my (spending|expenses?|total)\\b"
            + "|\\bmy (total |real |actual )?(\\S+ )?(spending|expenses|expense)\\b( \\S+)? (today|yesterday|this|last|in|for|so far|till|during)\\b"
            + "|\\bhow much (have|did) i (really )?(spend|spent) (on|for)\\b|எவ்வளவு செலவ");

    private static final Pattern EXPENSE_VERB = p("\\b(i (have )?(spent|paid|spend|bought|purchased)|i've (spent|paid)|spent|paid|bought|purchased"
            + "|(add|log|record|note|save|put|enter) (an |a |my |one |new )?(expense|expenses|spending|spend|payment)"
            + "|expense of|expense for|expense)\\b|செலவு|செலவழித்த|கொடுத்தேன்");
    private static final Pattern NO_AMOUNT_EXPENSE = p("^(i (have |just )?(spent|paid)|i've (spent|paid)|(add|log|record) (an |a |new )?expense)\\b");
    private static final Pattern INCOME_VERB = p("\\b(i (have )?(got|received|earned|made)|i've (got|received|earned)|got|received|earned"
            + "|(add|log|record|note|save|put|enter) (an |a |my |one |new )?(income|salary|earning|earnings)"
            + "|income of|income|salary|credited|bonus|paid me|gave me|sent me)\\b|வருமானம்|சம்பளம்");
    private static final Pattern INCOME_WORDS = p("\\b(salary|income|bonus|from|credited|refund|cashback|interest|rent received|pension|stipend|wages|payment)\\b");

    /** Words that may follow an amount: it's money, not "2 hours" or "3 messages". */
    private static final Set<String> AFTER_AMOUNT = new HashSet<>(Arrays.asList(
            "", "on", "for", "from", "to", "at", "as", "in", "towards", "toward", "salary", "income", "bonus", "today",
            "yesterday", "this", "last", "via", "by", "through", "cash", "and", "expense", "worth", "of", "into",
            "credited", "refund", "rent", "fees", "fee", "petrol", "diesel"));

    // "to" and "from" stay at the start: "to ravi", "from ravi" say who the money went to or came from.
    private static final String LEAD_EDGES = "(on|for|at|towards|toward|the|a|an|my|of|as|in|and|worth|cash|by|via|today|"
            + "it|this|that|some|just|only|was|were|is|rupees|rupee|rs)";
    private static final String STOP_EDGES = "(on|for|at|to|from|towards|toward|the|a|an|my|of|as|in|and|for the|on the|worth|cash|by|via|today|"
            + "it|this|that|some|just|only|was|were|is|rupees|rupee|rs)";

    public static MoneyIntent parse(String command) {
        if (command == null) return null;
        String c = command.trim().toLowerCase(java.util.Locale.ROOT).replaceAll("\\s+", " ");
        // Polite openers would make "can you add expense 500 for petrol" look like a question.
        c = c.replaceAll("^((please|jarvis|hey jarvis|ok jarvis|can you|could you|will you|would you|kindly) )+", "");
        if (c.isEmpty() || NOT_OURS.matcher(c).find()) return null;

        if (DELETE_LAST.matcher(c).find() || UNDO_THAT.matcher(c).find()) {
            MoneyIntent i = new MoneyIntent(Type.DELETE_LAST);
            boolean inc = c.matches(".*\\bincome\\b.*");
            boolean exp = c.matches(".*\\b(expense|expenses|spend|spending|payment)\\b.*");
            i.incomeScope = inc && !exp ? Boolean.TRUE : exp && !inc ? Boolean.FALSE : null;
            return i;
        }
        if (CLEAR_ALL.matcher(c).find()) return new MoneyIntent(Type.CLEAR_ALL);

        boolean question = QUESTION.matcher(c).find();
        MoneyParser.Amount amount = MoneyParser.find(c);
        if (!question && isCount(amount)) {
            // "bought 2 shirts for 900": 2 counts shirts, the price is the next number. Without one,
            // "spent 2 hours" is no expense (don't ask how much), "my expenses for the last 3 days" a query.
            amount = MoneyParser.find(maskCount(amount));
            if (amount == null && NO_AMOUNT_EXPENSE.matcher(c).find()) return null;
        }
        boolean foreign = FOREIGN.matcher(c).find();

        if (BUDGET.matcher(c).find() || CAN_SPEND.matcher(c).find()) {
            // "the union budget" is news, not the user's own budget.
            boolean mine = FIRST_PERSON.matcher(c).find() || c.matches(".*\\b(monthly budget|budget (is )?(left|remaining))\\b.*")
                    || c.matches("^(set|change|update|increase|reduce|raise|lower|fix|remove|clear|delete|cancel) (the )?budget\\b.*");
            if (!mine) return null;
            if (BUDGET_CLEAR.matcher(c).find()) return new MoneyIntent(Type.CLEAR_BUDGET);
            if (amount != null && !foreign && !question && BUDGET_SET.matcher(c).find()) {
                MoneyIntent i = new MoneyIntent(Type.SET_BUDGET);
                i.amount = amount.value;
                return i;
            }
            if (amount == null) {
                MoneyIntent i = new MoneyIntent(Type.BUDGET_STATUS);
                return i;
            }
            return null;
        }

        if (amount == null && !question && NO_AMOUNT_EXPENSE.matcher(c).find()) {
            MoneyIntent i = new MoneyIntent(Type.NEED_AMOUNT);
            i.note = cleanNote(c, EXPENSE_VERB);
            i.category = Categories.of(i.note);
            if (c.matches(".*\\bday before yesterday\\b.*")) i.daysAgo = 2;
            else if (c.matches(".*\\byesterday\\b.*")) i.daysAgo = 1;
            return i;
        }
        if (amount == null || question) {
            // Queries are about the user's own money: "total government spending" is a web question.
            if (!FIRST_PERSON.matcher(c).find() && !(wordCount(c) <= 4 && c.matches(".*\\b(expenses|expense|spending)\\b.*"))) {
                return null;
            }
            if (c.matches(".*\\btax(es)?\\b.*")) return null;
            Type q = queryType(c);
            if (q == null) return null;
            MoneyIntent i = new MoneyIntent(q);
            i.period = Period.find(c);
            if (q == Type.TOTAL || q == Type.LIST || q == Type.BIGGEST) i.filter = queryFilter(c);
            return i;
        }
        if (foreign) return null;

        // A new entry. The word after the amount must fit money ("on lunch", "from ravi"), not "2 hours".
        String next = amount.nextWord();
        if (!amount.hasCurrency && !AFTER_AMOUNT.contains(next) && Categories.OTHER.equals(Categories.of(next))) {
            return null;
        }
        boolean incomeVerb = INCOME_VERB.matcher(c).find();
        boolean expenseVerb = EXPENSE_VERB.matcher(c).find();
        String rest = amount.remainder();
        int daysAgo = 0;
        if (c.matches(".*\\bday before yesterday\\b.*")) daysAgo = 2;
        else if (c.matches(".*\\byesterday\\b.*") || c.contains("நேற்று")) daysAgo = 1;

        if (expenseVerb && !(incomeVerb && isIncomeLead(c))) {
            MoneyIntent i = new MoneyIntent(Type.ADD_EXPENSE);
            i.amount = amount.value;
            i.note = cleanNote(rest, EXPENSE_VERB);
            i.category = Categories.of(i.note);
            i.daysAgo = daysAgo;
            return i;
        }
        if (incomeVerb && (amount.hasCurrency || INCOME_WORDS.matcher(c).find() || amount.nextWord().isEmpty()
                || c.matches(".*(வருமானம்|சம்பளம்).*"))) {
            MoneyIntent i = new MoneyIntent(Type.ADD_INCOME);
            i.amount = amount.value;
            String note = cleanNote(rest, INCOME_VERB);
            // Keep the word "salary"/"bonus" as the note when that's all the user said.
            if (note.isEmpty()) {
                Matcher m = p("\\b(salary|bonus|refund|cashback|interest|pension|stipend)\\b").matcher(c);
                if (m.find()) note = m.group(1);
            }
            i.note = note;
            i.category = Categories.INCOME;
            i.daysAgo = daysAgo;
            return i;
        }
        return null;
    }

    /** "received 2000 from ravi" is income even though "paid" isn't there; "got" alone loses to "spent". */
    private static boolean isIncomeLead(String c) {
        if (c.matches(".*\\b(paid me|gave me|sent me)\\b.*")) return true;
        return c.matches("^(i )?(have )?(got|received|earned|add income|log income|record income|salary)\\b.*")
                && !c.matches(".*\\b(spent|paid|bought)\\b.*");
    }

    /** A small whole number followed by a plural noun without a currency word: "2 shirts", "3 hours". */
    static boolean isCount(MoneyParser.Amount a) {
        if (a == null || a.hasCurrency || a.value >= 20 || a.value != Math.floor(a.value)) return false;
        String next = a.nextWord();
        return next.length() > 2 && next.endsWith("s") && !AFTER_AMOUNT.contains(next)
                && !MoneyParser.CURRENCY.contains(next);
    }

    /** The command with the count turned into one token ("#2") the number parser skips; cleanNote restores it. */
    private static String maskCount(MoneyParser.Amount a) {
        java.util.List<String> t = new java.util.ArrayList<>(a.tokens);
        String count = "#" + String.join("_", t.subList(a.start, a.end));
        for (int k = a.end - 1; k > a.start; k--) t.remove(k);
        t.set(a.start, count);
        return String.join(" ", t);
    }

    private static int wordCount(String c) {
        return c.isEmpty() ? 0 : c.split(" ").length;
    }

    private static Type queryType(String c) {
        if (BY_CATEGORY.matcher(c).find()) return Type.BY_CATEGORY;
        if (BIGGEST.matcher(c).find()) return Type.BIGGEST;
        if (LIST.matcher(c).find()) return Type.LIST;
        if (INCOME_TOTAL.matcher(c).find()) return Type.INCOME_TOTAL;
        if (BALANCE.matcher(c).find()) return Type.BALANCE;
        if (TOTAL.matcher(c).find()) return Type.TOTAL;
        return null;
    }

    private static final Pattern ON_WHAT = p("\\b(?:spend|spent|spending|expenses?|paid|pay|expense)\\s+(?:on|for|towards)\\s+(.+)$");
    private static final Pattern CATEGORY_BEFORE = p("\\b(\\S+) (expenses|expense|spending|bills?)\\b");

    /** "how much did i spend on food this month" -> category food; "on petrol" -> note word petrol. */
    static Ledger.Filter queryFilter(String c) {
        Matcher m = ON_WHAT.matcher(c);
        String term = null;
        if (m.find()) {
            term = Period.strip(m.group(1));
        } else {
            Matcher b = CATEGORY_BEFORE.matcher(c);
            while (b.find()) {
                String w = b.group(1);
                if (Categories.fromName(w) != null) return new Ledger.Filter(Categories.fromName(w), null);
                if (!Categories.OTHER.equals(Categories.of(w))) return new Ledger.Filter(null, w);
            }
        }
        if (term == null) return Ledger.Filter.NONE;
        term = term.replaceAll("^((the|my|a|an|all) )+", "").replaceAll("\\b(so far|in total|altogether)$", "").trim();
        if (term.isEmpty() || term.matches("(it|that|this|them|average|each day|a day|per day)")) return Ledger.Filter.NONE;
        String cat = Categories.fromName(term);
        if (cat != null) return new Ledger.Filter(cat, null);
        return new Ledger.Filter(null, term);
    }

    /** Removes the command verb, dates and dangling prepositions: "i spent on lunch yesterday" -> "lunch". */
    static String cleanNote(String rest, Pattern verb) {
        String t = verb.matcher(rest.replace("#", "").replace('_', ' ')).replaceAll(" ");
        t = t.replaceAll("\\b(day before yesterday|yesterday|today|just now|right now|now)\\b", " ")
                .replaceAll("\\b(rupees|rupee|rs|inr|bucks|only|amount|money)\\b", " ")
                .replaceAll("^\\s*i\\b", " ")
                .replaceAll("\\s+", " ").trim();
        String prev;
        do {
            prev = t;
            t = t.replaceAll("^" + LEAD_EDGES + "\\b\\s*", "").replaceAll("\\s*\\b" + STOP_EDGES + "$", "").trim();
        } while (!t.equals(prev));
        return t;
    }
}
