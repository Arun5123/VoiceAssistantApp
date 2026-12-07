package com.example.voiceassistant.features.ledger;

import com.example.voiceassistant.features.money.Period;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What a "messages and money" question asks: balances, what was credited or debited, totals, who paid, the
 * last few transactions, spam and promotion counts, sorting the messages, salary, naming an account, switches.
 * Input is the normalised English command. Null when it isn't ours: spending ("how much did I spend"), bills,
 * "read my messages", the phone's own balance (data, talktime) and the expense tracker's "my balance this month"
 * all stay with their owners. Pure Java.
 */
public final class LedgerIntent {
    public enum Type {
        BALANCE, CREDITED, DEBITED, TOTALS, LAST, WHO_PAID, SPAM, PROMO, SORT, SALARY, NAME_ACCOUNT, AFTER_ON, AFTER_OFF,
        NOTIFY_ON, NOTIFY_OFF, OPEN, SYNC, FORGET,
        /** Batch 12: the weekly gap check by voice, and the editable list of senders left out of totals. */
        GAP_CHECK, SENDERS, IGNORE_SENDER, TRUST_SENDER,
        /** P30: full money book balance reconciliation + double-entry audit. */
        AUDIT_BOOK, DOUBLE_ENTRIES
    }

    public final Type type;
    public Period period;
    /** True when the user named a period (otherwise {@link #period} is the type's default). */
    public boolean periodNamed;
    public final LedgerBook.Selector selector = new LedgerBook.Selector();
    public int count = 5;
    /** NAME_ACCOUNT: what to call it. */
    public String name = "";

    LedgerIntent(Type type) {
        this.type = type;
        this.period = Period.of(Period.Kind.ALL);
    }

    private static final int F = Pattern.CASE_INSENSITIVE;

    private static final String BANKS = "hdfc|sbi|state bank|icici|axis|kotak|iob|indian overseas|canara|indian bank|paytm|phonepe|pnb|punjab national|bank of baroda|baroda|"
            + "bob|union bank|yes bank|idfc|indusind|federal|tmb|tamilnad mercantile|city union|karur vysya|south indian|idbi|bandhan|rbl|amex|onecard|au bank";

    /** Words that make a "balance" question somebody else's: the phone plan, leave, points, the expense tracker's month balance. */
    private static final Pattern NOT_BANK_BALANCE = Pattern.compile("\\b(data|talk ?time|sim|recharge|prepaid|postpaid|validity|mobile|jio|airtel|vi|bsnl|leave|battery|library|"
            + "work life|water|calorie|loyalty|reward|points|credit score|gift card|fastag|phone|sheet|checking|balance sheet|stock|portfolio|mutual|fund|pf|epf|ppf|"
            + "net worth|budget|expense|expenses|spent|spend|spending|remind|alarm|set|how do i|how to|send|transfer|pay|call|message|text|whatsapp|"
            + "this month|last month|this week|last week|this year|so far|till date|for the month|monthly)\\b", F);
    private static final Pattern BALANCE_WORD = Pattern.compile("\\bbalance\\b|\\bbal\\b", F);
    private static final Pattern BALANCE_ASK = Pattern.compile("\\b(?:what is|what's|whats|what are|tell me|show|show me|check|give me|say|read|read out|how much is|how much|let me know|find)\\b.*\\bbalance\\b"
            + "|^(?:my |the )?(?:bank |account |total |available |current |savings )?balance(?: now| please| today| in all (?:my )?accounts)?$"
            + "|\\bbalance (?:in|of|on|for|at|left in|remaining in)\\b|\\b(?:" + BANKS + ")\\b.{0,25}\\bbalance\\b|\\bbalance\\b.{0,25}\\b(?:" + BANKS + ")\\b"
            + "|\\b(?:my|all|each|every) (?:bank )?accounts?\\b.{0,25}\\bbalance\\b|\\bbalance\\b.{0,20}\\b(?:all|each|every) (?:my )?(?:bank )?accounts?\\b", F);
    private static final Pattern HOW_MUCH_HAVE = Pattern.compile("^(?:how much|what) (?:money|cash|amount|balance)?\\s*(?:do i have|have i got|i have|is there|is left|do i have left|is in)"
            + "(?: left| now| in total| altogether| overall| in all (?:my )?(?:bank )?accounts| in (?:my |the )?[a-z ]{2,30}(?:account|bank|a/c|wallet)| in (?:" + BANKS + ")(?: bank)?(?: account)?)?$"
            + "|^how much (?:money |cash )?(?:is )?(?:left )?in (?:all )?(?:my |the )?(?:bank |savings |salary )?(?:accounts?|bank|wallet)$"
            + "|^(?:what is|what's|whats) in my (?:bank |savings |salary )?(?:accounts?|bank)$|^how much (?:money )?(?:do i have|have i got) (?:in|across) (?:all )?(?:my )?(?:bank )?accounts?(?: together| altogether| in total)?$"
            + "|^(?:how rich am i|am i broke)$", F);

    private static final Pattern CREDIT_WORD = Pattern.compile("\\b(?:credited|credits?|deposits?|deposited|received|incoming|came in|came into|coming in|money in|arrived|got paid|landed)\\b", F);
    private static final Pattern DEBIT_WORD = Pattern.compile("\\b(?:debited|debits?|withdrawn|withdrawals?|deducted|went out|going out|money out|outgoing|taken out|cut from|charged)\\b", F);
    private static final Pattern NOT_THESE = Pattern.compile("\\b(?:credit card|credit cards|credit score|credit limit|debit card|debit cards|credit card bill|card bill|how much did i spend|spend|spent|spending|"
            + "expenses?|budget|remind|reminder|alarm|call|text|email|mail|whatsapp|telegram|import|bills?|due|emi|loan|invest|stock|share|mutual|fd|ppf|"
            + "how do i|how to|how can i|why|upi pin|pin|otp|atm card|block)\\b", F);
    private static final Pattern ASKING = Pattern.compile("\\b(?:what|which|any|anything|how much|how many|show|list|tell|did|has|have|was|were|is there|are there|check|give me|read|count|total)\\b|\\?$", F);
    private static final Pattern MONEY_CAME = Pattern.compile("\\b(?:did|has|have|was|is) (?:any |some )?(?:money|amount|payment|payments|cash)\\b.{0,25}\\b(?:come|came|arrive|arrived|credited|received|deposited|land|landed|in)\\b"
            + "|\\b(?:money|payment|payments|amount) (?:received|came|come|arrived|credited|deposited)\\b|\\bwhat (?:money )?(?:came|came in|came into|arrived|landed)\\b"
            + "|\\bwhat (?:money|payments?|amount) did i (?:receive|get)\\b", F);
    private static final Pattern MONEY_WENT = Pattern.compile("\\bwhat (?:money )?(?:went out|got cut|got deducted|got debited)\\b|\\b(?:money|amount|payment|payments) (?:went out|deducted|debited|withdrawn)\\b", F);
    private static final Pattern TOTALS_BOTH = Pattern.compile("\\b(?:credited|credits?|credit|income|money in|came in)\\b.{0,25}\\b(?:and|vs|versus|against|with)\\b.{0,25}\\b(?:debited|debits?|debit|expenses?|money out|went out|spent)\\b"
            + "|\\b(?:debited|debits?|debit|expenses?|money out|went out)\\b.{0,25}\\b(?:and|vs|versus|against|with)\\b.{0,25}\\b(?:credited|credits?|credit|income|money in|came in)\\b"
            + "|\\bmoney in and (?:money )?out\\b|\\bcame in and went out\\b|\\bin and out\\b", F);
    private static final Pattern TOTAL_WORD = Pattern.compile("\\btotal\\b|\\bhow much\\b|\\bsum\\b|\\baltogether\\b|\\boverall\\b", F);
    private static final Pattern LAST_TXN = Pattern.compile("\\b(?:last|latest|recent|previous|newest)\\s+(?:(\\d+|one|two|three|four|five|six|seven|eight|nine|ten|few|couple of)\\s+)?(?:bank |account |money |upi )?"
            + "(?:transactions?|txns?|credits?|debits?|payments?|bank messages?|money messages?)\\b|\\b(?:show|list|read|tell me|give me)\\s+(?:me\\s+)?(?:my\\s+)?(?:bank\\s+|account\\s+|money\\s+)?(?:transactions?|txns?)\\b"
            + "|^my (?:account |money )?(?:transactions?|txns?)$|\\bwhat (?:are|were) my (?:last|latest|recent) (?:\\d+ )?transactions\\b", F);
    private static final Pattern WHO_PAID = Pattern.compile("\\bwho (?:all )?(?:paid|sent|transferred|gave|credited|deposited)\\b.{0,25}\\b(?:me|my account|to me)\\b|\\bwho (?:paid|sent) me\\b"
            + "|\\b(?:money|payments?) (?:received|i received|i got) from (?:whom|who)\\b|\\bwho (?:all )?(?:sent|paid|transferred) (?:me )?(?:money|rs|rupees)\\b", F);
    private static final Pattern SPAM = Pattern.compile("\\b(?:spam|scam|scams|fraud|junk|phishing|suspicious)\\b.{0,25}\\b(?:messages?|sms|texts?)\\b|\\b(?:messages?|sms|texts?)\\b.{0,25}\\b(?:spam|scam|fraud|junk|phishing)\\b"
            + "|^(?:any|how much|how many) spam(?: today| yesterday| this week| this month)?$", F);
    private static final Pattern PROMO = Pattern.compile("\\b(?:promotional|promotion|promotions|marketing|advertis\\w+|ads|offer|offers)\\b.{0,25}\\b(?:messages?|sms|texts?)\\b|\\b(?:messages?|sms|texts?)\\b.{0,25}\\b(?:promotional|promotions?|marketing)\\b"
            + "|\\bhow many promo\\w*\\b", F);
    private static final Pattern SORT = Pattern.compile("\\b(?:sort|organi[sz]e|categori[sz]e|classify|sift|tidy|clean up|break down)\\b.{0,20}\\b(?:my )?(?:messages|sms|texts|inbox)\\b"
            + "|\\bwhat (?:kind|kinds|type|types|sort|sorts) of (?:messages|sms|texts) (?:did i|have i|do i)\\b|\\bsort (?:out )?(?:my )?(?:messages|sms)\\b", F);
    private static final Pattern SALARY = Pattern.compile("\\b(?:did|has|have|is|was|will)\\b.{0,20}\\bsalary\\b.{0,25}\\b(?:come|came|credit|credited|arrive|arrived|received|get|got|hit|in|reach|reached)\\b"
            + "|\\bsalary (?:credited|came|received|arrived|status)\\b|\\b(?:my )?salary (?:come|come in|credited)\\b|\\bhas my salary\\b|\\bdid i get (?:my )?salary\\b|\\bhave i got (?:my )?salary\\b", F);
    private static final Pattern NAME_A = Pattern.compile("(?:the |my )?(?:account|a/c|acct|card)\\s*(?:ending|number|no)?\\s*(?:in |with )?(?:xx)?(\\d{3,4})\\s+(?:is|=|as)\\s+(?:my |the |our )?(.+?)(?: account| card| a/c)?$", F);
    private static final Pattern NAME_B = Pattern.compile("^(?:call|name|label|save|mark)\\s+(?:the |my )?(?:" + BANKS + ")?\\s*(?:account|a/c|acct|card)\\s*(?:ending|number|no)?\\s*(?:in |with )?(?:xx)?(\\d{3,4})\\s+(?:(?:as|is)\\s+)?(?:my |the |our )?(.+?)(?: account| card| a/c)?$", F);
    private static final Pattern NAME_C = Pattern.compile("^(?:my )?(?:" + BANKS + ")\\s+(?:account |card )?(?:ending )?(?:xx)?(\\d{3,4})\\s+is\\s+(?:my |the |our )?(.+?)(?: account| card| a/c)?$", F);
    private static final Pattern AFTER_ON = Pattern.compile("\\b(?:tell|say|speak|announce|read|inform|notify|let|keep telling|start telling|start saying)\\b.{0,20}\\b(?:balance)\\b.{0,30}\\b(?:after|every|each|whenever|when|with)\\b.{0,20}\\b(?:transactions?|payments?|debits?|credits?|messages?)\\b"
            + "|\\bafter (?:every|each) (?:transaction|payment|debit|credit)\\b.{0,25}\\b(?:tell|say|announce|read)\\b|\\bannounce (?:every |each )?(?:transactions?|payments?|credits?|debits?)\\b", F);
    private static final Pattern STOP_WORD = Pattern.compile("\\b(?:stop|don't|dont|do not|no more|turn off|disable|switch off|quit|never)\\b", F);
    private static final Pattern NOTIFY = Pattern.compile("\\b(?:money|transaction|transactions|bank|balance|payment|credit|debit)\\s+(?:notifications?|alerts?|notes?)\\b|\\b(?:notifications?|alerts?) (?:for|about|after) (?:every |each )?(?:transactions?|payments?|credits?|debits?|money messages?)\\b", F);
    private static final Pattern START_WORD = Pattern.compile("\\b(?:start|turn on|enable|switch on|resume|give me|send me|show me)\\b", F);
    private static final Pattern OPEN = Pattern.compile("^(?:please )?(?:show|open|display|take me to|go to|launch|bring up|pull up)(?: me)?(?: to)?(?: the| my)? (?:messages (?:and|&) money|money book|my money book|money messages|bank messages|transactions screen|"
            + "money screen|messages screen|sorted messages|message summary|accounts screen|messages)(?: screen| page)?$", F);
    private static final Pattern SYNC = Pattern.compile("\\b(?:update|refresh|sync|rescan|reload)\\b.{0,15}\\b(?:money book|ledger|messages and money|money messages)\\b|\\b(?:scan|read|check)\\b.{0,20}\\b(?:messages|sms|inbox)\\b.{0,15}\\bfor (?:transactions|money|balances)\\b", F);
    private static final Pattern FORGET = Pattern.compile("\\b(?:delete|clear|erase|wipe|forget|reset|remove)\\b.{0,20}\\b(?:money book|messages and money|ledger|money messages)\\b", F);

    private static final Pattern GAP = Pattern.compile("(?=.*\\b(?:money book|ledger|bank (?:sms|messages)|balance messages)\\b)(?=.*\\b(?:missing|incomplete|gaps?|complete|accurate|up to date|lost any)\\b)", F);
    private static final Pattern AUDIT_BOOK = Pattern.compile("\\b(?:check|audit|reconcile|verify)\\s+(?:my\\s+)?(?:money book|ledger|accounts?\\s+balances?)\\b", F);
    private static final Pattern DOUBLE_ENTRIES = Pattern.compile("\\b(?:double entries|double entry|duplicate entries?|duplicate transactions?|counted twice)\\b"
            + "|\\bany duplicates\\b.{0,30}\\b(?:money book|ledger|transactions?|messages?)\\b"
            + "|^(?:any|check for|find|are there any) (?:double entries|duplicates)$", F);
    private static final Pattern SENDER_LIST = Pattern.compile("\\bunverified senders?\\b|\\b(?:which|what|list|show|tell me)\\b.{0,30}\\bsenders?\\b.{0,30}\\b(?:ignored|excluded|trusted|not counted|left out|blocked)\\b", F);
    private static final Pattern SENDER_IGNORE = Pattern.compile("\\b(?:ignore|exclude|distrust|don't count|dont count|do not count|stop counting)\\b.{0,40}?\\b(?:sender|messages? from|sms from|texts? from)\\s+(?:id\\s+)?([a-z0-9][a-z0-9\\-]{2,15})\\b", F);
    private static final Pattern SENDER_TRUST = Pattern.compile("\\b(?:trust|verify|count|include|allow)\\b.{0,40}?\\b(?:sender|messages? from|sms from|texts? from)\\s+(?:id\\s+)?([a-z0-9][a-z0-9\\-]{2,15})\\b", F);
    private static final Pattern SENDER_CTX = Pattern.compile("\\b(?:sender|senders|money book|ledger|totals?|bank|balance|balances)\\b", F);

    private static final Pattern BANK_WORD = Pattern.compile("\\b(" + BANKS + ")\\b", F);
    private static final Pattern DIGITS = Pattern.compile("\\b(?:ending|ends with|ends in|xx|account|a/c|acct|card|number|no)\\s*(?:in |with |no |number )?(?:xx)?(\\d{3,4})\\b", F);
    private static final Pattern NAME_IN = Pattern.compile("\\b(?:in|from|to|of|on|for|into) (?:my |the |our )?([a-z]+(?: [a-z]+){0,2}?) (?:account|a/c|acct)\\b", F);
    private static final Pattern GENERIC_NAME = Pattern.compile("^(?:bank|all|every|each|any|other|my|the|those|these|both|savings bank|all my|all of my|all the|different|two|three)$", F);

    public static LedgerIntent parse(String command) {
        if (command == null) return null;
        String c = command.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").replace("what’s", "what's");
        if (c.isEmpty() || c.length() > 140) return null;
        c = c.replaceAll("^(?:please |jarvis |hey jarvis |ok jarvis |can you |could you |would you |i want to know |i wanna know )+", "").trim();
        String orig = command.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");

        if (FORGET.matcher(c).find()) return new LedgerIntent(Type.FORGET);
        if (OPEN.matcher(c).find()) return new LedgerIntent(Type.OPEN);
        if (SYNC.matcher(c).find()) return new LedgerIntent(Type.SYNC);
        if (SENDER_LIST.matcher(c).find()) return new LedgerIntent(Type.SENDERS);
        if (DOUBLE_ENTRIES.matcher(c).find()) return new LedgerIntent(Type.DOUBLE_ENTRIES);
        if (AUDIT_BOOK.matcher(c).find()) return new LedgerIntent(Type.AUDIT_BOOK);
        if (GAP.matcher(c).find()) return new LedgerIntent(Type.GAP_CHECK);
        if (SENDER_CTX.matcher(c).find()) {
            Matcher ig = SENDER_IGNORE.matcher(c), tr = SENDER_TRUST.matcher(c);
            boolean i1 = ig.find(), t1 = tr.find();
            if (i1 || t1) {
                LedgerIntent si = new LedgerIntent(i1 ? Type.IGNORE_SENDER : Type.TRUST_SENDER);
                si.name = SenderTrust.header((i1 ? ig : tr).group(1));
                if (!si.name.isEmpty()) return si;
            }
        }

        // naming an account: "the account ending 1234 is my salary account"
        for (Pattern p : new Pattern[]{NAME_B, NAME_A, NAME_C}) {
            Matcher m = p.matcher(c);
            if (m.find() && !m.group(2).trim().isEmpty() && m.group(2).trim().split(" ").length <= 4) {
                LedgerIntent i = new LedgerIntent(Type.NAME_ACCOUNT);
                i.selector.last4 = m.group(1);
                Matcher b = BANK_WORD.matcher(c);
                if (b.find()) i.selector.bank = bankName(b.group(1));
                i.name = m.group(2).trim().replaceAll("^(?:my|the|our) ", "");
                return i;
            }
        }

        // switches
        if (AFTER_ON.matcher(c).find()) return new LedgerIntent(STOP_WORD.matcher(c).find() ? Type.AFTER_OFF : Type.AFTER_ON);
        if (STOP_WORD.matcher(c).find() && c.matches(".*\\b(?:telling|tell|saying|say|announcing|announce|reading|read)\\b.*\\bbalance\\b.*")
                && c.matches(".*\\b(?:after|every|each|transaction|transactions|payment|payments)\\b.*")) return new LedgerIntent(Type.AFTER_OFF);
        if (NOTIFY.matcher(c).find() && (STOP_WORD.matcher(c).find() || START_WORD.matcher(c).find())) {
            return new LedgerIntent(STOP_WORD.matcher(c).find() ? Type.NOTIFY_OFF : Type.NOTIFY_ON);
        }

        // "bank transactions" is the SMS feature's import phrase.
        if (c.contains("bank transactions") || c.contains("bank transaction")) return null;
        if (NOT_THESE.matcher(c).find() && !c.contains("transactions") && !BALANCE_WORD.matcher(c).find() && !SALARY.matcher(c).find()) {
            // "credit card", "spend", "bills" ... belong to other features
            if (!WHO_PAID.matcher(c).find() && !SPAM.matcher(c).find() && !PROMO.matcher(c).find()) return null;
        }

        LedgerIntent i;
        if (SALARY.matcher(c).find() && !c.contains("remind")) {
            i = new LedgerIntent(Type.SALARY);
        } else if (WHO_PAID.matcher(c).find()) {
            i = new LedgerIntent(Type.WHO_PAID);
        } else if (SPAM.matcher(c).find() && (ASKING.matcher(c).find() || Period.find(c) != null)) {
            i = new LedgerIntent(Type.SPAM);
        } else if (PROMO.matcher(c).find() && (ASKING.matcher(c).find() || Period.find(c) != null)) {
            i = new LedgerIntent(Type.PROMO);
        } else if (SORT.matcher(c).find()) {
            i = new LedgerIntent(Type.SORT);
        } else if (isBalance(c)) {
            i = new LedgerIntent(Type.BALANCE);
        } else if (!NOT_THESE.matcher(c).find() && (TOTALS_BOTH.matcher(c).find() || totalOnly(c))) {
            i = new LedgerIntent(Type.TOTALS);
        } else if (LAST_TXN.matcher(c).find() && !c.matches(".*\\b(?:import|expenses? from|add my)\\b.*")) {
            i = new LedgerIntent(Type.LAST);
            Matcher m = LAST_TXN.matcher(c);
            if (m.find() && m.group(1) != null) i.count = number(m.group(1));
            else {
                Matcher n = Pattern.compile("\\blast (\\d+|one|two|three|four|five|six|seven|eight|nine|ten)\\b").matcher(c);
                if (n.find()) i.count = number(n.group(1));
            }
            i.count = Math.max(1, Math.min(10, i.count));
        } else if (!NOT_THESE.matcher(c).find() && (ASKING.matcher(c).find() || MONEY_CAME.matcher(c).find())
                && (MONEY_CAME.matcher(c).find() || CREDIT_WORD.matcher(c).find() && !DEBIT_WORD.matcher(c).find() && money(c))) {
            i = new LedgerIntent(Type.CREDITED);
        } else if (!NOT_THESE.matcher(c).find() && ASKING.matcher(c).find() && (MONEY_WENT.matcher(c).find() || DEBIT_WORD.matcher(c).find() && !CREDIT_WORD.matcher(c).find())) {
            i = new LedgerIntent(Type.DEBITED);
        } else {
            return null;
        }
        fill(i, c, orig);
        return i;
    }

    /** "any credits", "what was credited": needs a money word or the credit verb itself, so "received a call" never counts. */
    private static boolean money(String c) {
        return c.matches(".*\\b(?:credited|credits?|deposit|deposited|money|amount|payment|payments|cash|salary|rupees|rs)\\b.*") || c.matches(".*\\bcame (?:in|into)\\b.*");
    }

    private static boolean totalOnly(String c) {
        boolean credit = Pattern.compile("\\b(?:credited|credits)\\b").matcher(c).find();
        boolean debit = Pattern.compile("\\b(?:debited|debits)\\b").matcher(c).find();
        return (credit || debit) && TOTAL_WORD.matcher(c).find() && c.matches(".*\\btotal\\b.*");
    }

    static boolean isBalance(String c) {
        if (c.matches("^(?:what is|what's|whats|what are|define|meaning of) (?:a|an|the meaning of) .*") || c.contains("meaning of")) return false;
        if (HOW_MUCH_HAVE.matcher(c).find()) return !NOT_BANK_BALANCE.matcher(c).find() || c.contains("wallet");
        if (!BALANCE_WORD.matcher(c).find()) return false;
        if (NOT_BANK_BALANCE.matcher(c).find() && !c.contains("wallet")) return false;
        return BALANCE_ASK.matcher(c).find();
    }

    private static void fill(LedgerIntent i, String c, String orig) {
        Period p = Period.find(c);
        i.periodNamed = p != null;
        if (p == null) {
            switch (i.type) {
                case TOTALS: case SALARY: case WHO_PAID: p = Period.of(Period.Kind.THIS_MONTH); break;
                case SORT: p = new Period(Period.Kind.LAST_DAYS, 7); break;
                case SPAM: case PROMO: case CREDITED: case DEBITED: p = Period.of(Period.Kind.TODAY); break;
                default: p = Period.of(Period.Kind.ALL); break;
            }
        }
        i.period = p;
        Matcher d = DIGITS.matcher(c);
        if (d.find()) i.selector.last4 = d.group(1);
        Matcher b = BANK_WORD.matcher(c);
        if (b.find()) i.selector.bank = bankName(b.group(1));
        if (i.selector.bank.isEmpty() && i.selector.last4.isEmpty()) {
            Matcher n = NAME_IN.matcher(c);
            while (n.find()) {
                String g = n.group(1).trim();
                if (!GENERIC_NAME.matcher(g).find() && !g.matches("(?:the |my |all )?(?:bank|banks)") && !g.matches("my|the|all|any")) {
                    i.selector.name = g.replaceAll("^(?:my|the|our) ", "");
                    break;
                }
            }
        }
        if (c.matches(".*\\b(?:credit cards?)\\b.*")) i.selector.cardsOnly = true;
    }

    static String bankName(String raw) {
        switch (raw.toLowerCase(Locale.ROOT)) {
            case "hdfc": return "HDFC";
            case "sbi": case "state bank": return "SBI";
            case "icici": return "ICICI";
            case "axis": return "Axis";
            case "kotak": return "Kotak";
            case "iob": case "indian overseas": return "IOB";
            case "canara": return "Canara";
            case "indian bank": return "Indian Bank";
            case "paytm": return "Paytm";
            case "phonepe": return "PhonePe";
            case "pnb": case "punjab national": return "PNB";
            case "bank of baroda": case "baroda": case "bob": return "Bank of Baroda";
            case "union bank": return "Union Bank";
            case "yes bank": return "Yes Bank";
            case "idfc": return "IDFC First";
            case "indusind": return "IndusInd";
            case "federal": return "Federal";
            case "tmb": case "tamilnad mercantile": return "TMB";
            case "city union": return "City Union";
            case "karur vysya": return "Karur Vysya";
            case "south indian": return "South Indian Bank";
            case "idbi": return "IDBI";
            case "bandhan": return "Bandhan";
            case "rbl": return "RBL";
            case "amex": return "Amex";
            case "onecard": return "OneCard";
            case "au bank": return "AU";
            default: return raw;
        }
    }

    private static int number(String w) {
        switch (w) {
            case "one": return 1;
            case "two": case "couple of": return 2;
            case "three": case "few": return 3;
            case "four": return 4;
            case "five": return 5;
            case "six": return 6;
            case "seven": return 7;
            case "eight": return 8;
            case "nine": return 9;
            case "ten": return 10;
            default:
                try {
                    return Integer.parseInt(w);
                } catch (NumberFormatException e) {
                    return 5;
                }
        }
    }
}
