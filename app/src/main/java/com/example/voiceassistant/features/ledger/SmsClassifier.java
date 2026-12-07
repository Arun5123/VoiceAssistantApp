package com.example.voiceassistant.features.ledger;

import com.example.voiceassistant.features.billdue.Billers;
import com.example.voiceassistant.features.easy.ScamGuard;
import com.example.voiceassistant.features.expenses.BankSms;
import com.example.voiceassistant.features.expenses.SpendCategories;
import com.example.voiceassistant.features.sms.SmsParser;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads one SMS and says what it is: a money message (credit, debit, ATM, UPI, card spend, refund, EMI,
 * salary, interest), a balance notice, an OTP, a bill or due reminder, a delivery, a promotion, spam or a
 * scam, a personal message, or something else. For money messages it also finds the account (last 4 digits
 * only), the amount, who, and the balance the bank stated.
 *
 * <p>Money is only ever what the message says HAS moved: a failed or declined payment, "will be debited",
 * a payment request, a promotional "pre-approved loan of Rs 5,00,000" and an OTP that mentions an amount
 * are none of those. Pure Java; nothing leaves the phone.
 */
public final class SmsClassifier {
    private SmsClassifier() {}

    private static final int F = Pattern.CASE_INSENSITIVE;

    // ------------------------------------------------------------------ patterns

    private static final String CODE_WORD = "(?:otp|one[- ]time[- ](?:password|pin)|verification code|security code|login code|passcode|"
            + "auth(?:entication)? code|secret code|transaction password|tpin|mpin)";
    private static final Pattern OTP_CODE = Pattern.compile("\\b" + CODE_WORD + "\\b[^.\\n]{0,45}?(?<![\\d.,])\\d{4,8}(?![\\d.,])"
            + "|(?<![\\d.,])\\d{4,8}(?![\\d.,])[^.\\n]{0,30}?\\b(?:is|as)\\s+(?:your|the|an?)\\s+" + CODE_WORD
            + "|\\b(?:use|enter|type)\\s+(?:code\\s+|otp\\s+)?(?<![\\d.,])\\d{4,8}(?![\\d.,])\\s+(?:as|to|for|in)\\b", F);
    private static final Pattern OTP_WORD = Pattern.compile("\\b" + CODE_WORD + "\\b", F);

    private static final Pattern FAILED = Pattern.compile("\\b(declined|failed|failure|unsuccessful|not successful|could not be (?:processed|completed)|"
            + "couldn'?t be (?:processed|completed)|unable to (?:process|complete)|insufficient (?:funds|balance)|rejected|cancell?ed|"
            + "timed out|not processed|did(?: not|n'?t) go through|transaction (?:has )?not (?:been )?(?:completed|processed)|returned unpaid|bounced)\\b", F);
    private static final Pattern FUTURE_STRONG = Pattern.compile("\\b(?:will be|shall be|would be|to be|going to be|scheduled to be)\\s+(?:auto[- ]?)?"
            + "(?:debited|deducted|credited|charged|processed|collected|withdrawn|transferred|paid|refunded|reversed|settled|presented|raised)\\b"
            + "|\\b(?:scheduled|upcoming)\\s+(?:auto[- ]?debit|debit|payment|transaction|emi|mandate)\\b|\\bwill (?:auto[- ]?)?debit\\b|\\bwill (?:be )?deduct", F);
    private static final Pattern REQUEST = Pattern.compile("\\b(?:has requested|have requested|requested (?:money|rs|inr|an amount)|collect request|"
            + "payment request|request(?:ing)? (?:for )?(?:rs|inr|money|payment)|requests? you to pay|money request|pay request|request of rs)\\b", F);
    private static final Pattern MANDATE = Pattern.compile("\\b(?:mandate|autopay|auto[- ]?pay|standing instruction|e-?nach)\\b[^.]{0,50}"
            + "\\b(?:created|set up|setup|registered|activated|approved|pending|failed|revoked|cancell?ed|paused|expires?)\\b", F);

    private static final Pattern REFUND_WORD = Pattern.compile("\\b(?:refund(?:ed)?|reversal|reversed|reverted|credited back|chargeback|charge back)\\b", F);
    private static final Pattern CREDITED_PAST = Pattern.compile("\\b(?:has been|have been|is|was|were|successfully|got)\\s+(?:credited|refunded)\\b"
            + "|\\b(?:credited|refunded|reversed|reverted|returned)\\s+(?:back\\s+)?(?:to|in|into)\\s+(?:your|the|ur|a/?c|account|acctmask|card)\\b|\\bcredited back\\b|\\bcredited with\\b"
            + "|\\b(?:refund|reversal) (?:of\\b.{0,30}?)?(?:has been |is |was )?(?:credited|processed|successful|completed)\\b", F);
    private static final Pattern REFUND_PENDING = Pattern.compile("\\b(?:initiated|in progress|will be|shall be|within \\d|in \\d+\\s*-?\\s*\\d*\\s*(?:working |business )?days|"
            + "(?:2|3|5|7|10)\\s*-\\s*\\d+\\s*(?:working |business )?days|if (?:any )?(?:amount )?(?:is |was |has been )?debited|yet to be|awaiting)\\b", F);

    /** Reminders and statements: money that is owed, not money that moved. */
    private static final Pattern DUE_CTX = Pattern.compile("\\b(?:is due|are due|due on|due by|due date|due for|amount due|amt due|total due|min(?:imum)?\\.? (?:amt\\.? |amount )?due|"
            + "payment due|overdue|over due|outstanding|statement|bill (?:of|for|amount|is|has been) (?:generated|ready|rs|inr)?|to be paid|pay (?:by|before|on or before)|"
            + "premium (?:of|is|due)|installment|instalment|renewal)\\b", F);
    private static final Pattern IGNORE_IF_PAID = Pattern.compile("(?:please |kindly )?(?:ignore|disregard)(?: this| the message| it)?(?: if| in case)(?: you have| you've| u have)?(?: already)? (?:paid|made the payment|settled)[^.]*|"
            + "if (?:you have |you've |u have )?already paid[^.]*|already paid[^.]*", F);

    private static final Pattern BILL_CUES = Pattern.compile("\\b(?:(?:total|minimum|min|amount|amt|payment)\\.?\\s*(?:amount\\s*|amt\\.?\\s*)?due|due (?:date|on|by)|is due|are due|overdue|"
            + "(?:bill|statement|invoice)\\s+(?:of|for)\\s+(?:rs|inr)|statement (?:is )?(?:generated|ready)|bill (?:is )?generated|bill amount|payable|"
            + "pay (?:by|before|on or before)|premium (?:of|due|is)|installment (?:of|due)|instalment (?:of|due)|renewal (?:is )?due|"
            + "emi (?:of|amount|due)|plan (?:expires|expiring)|validity (?:expires|expiring|ends))\\b", F);
    private static final Pattern BILL_RECEIPT = Pattern.compile("\\b(?:payment|bill payment|recharge) (?:of (?:rs\\.?|inr) ?[\\d,.]+ )?(?:has been |is |was )?(?:received|successful|successfully|done|completed)\\b"
            + "|\\bthank you for (?:your |the )?payment\\b|\\bpayment received\\b|\\brecharge (?:of )?(?:rs|inr)?[\\d ,.]* ?(?:is )?successful\\b", F);

    private static final Pattern HARD_PROMO = Pattern.compile("\\b(?:apply(?: now| here| today)?|click|tap (?:here|on|the link)|visit (?:our|the) (?:website|site|store|branch)|download|install|eligible|pre-?approved|pre-?qualified|"
            + "congratulations|congrats|win|lucky|hurry|limited (?:period|time|offer)|upto|up to|use code|promo ?code|coupon|exclusive|t ?& ?cs?|tnc|"
            + "terms (?:and|&) conditions|terms apply|conditions apply|register now|enrol+|avail (?:the|this|now|offer|your|a|an)|claim|stop sms|opt[- ]?out|unsubscribe|"
            + "call (?:now|us|on|to)|book now|buy now|shop now|order now|recharge now|upgrade|activate|get (?:up ?to )?(?:flat )?(?:rs\\.?|inr|\\d)|flat \\d|\\d+ ?% ?off|bit\\.ly|tinyurl|wa\\.me|"
            + "(?:rs\\.?|inr) ?[\\d,.]+ ?(?:cashback|off)\\b|reply (?:yes|y|stop)|to stop|dnd)\\b", F);
    private static final Pattern LINK = Pattern.compile("https?://\\S+|www\\.\\S+", F);
    private static final Pattern SOFT_PROMO = Pattern.compile("\\b(?:offers?|sale|discounts?|cash ?back|reward points?|rewards?|deals?|emi (?:offer|available)|no cost emi|"
            + "loans?|insurance|invest(?:ment)?|trade|trading|demat|credit card for you|subscribe|save (?:up|rs|\\d)|festive|diwali|pongal|bonanza|combo|membership|plans?|"
            + "recharge|best rates?|lowest|interest rates?|limit (?:increase|enhancement)|new launch)\\b", F);
    private static final Pattern MISTAKE_RETURN = Pattern.compile("\\b(?:by mistake|wrongly|mistakenly)\\b.{0,80}\\b(?:return|send back|refund|transfer back|give back)\\b"
            + "|\\b(?:return|send back|refund)\\b.{0,40}\\b(?:the )?(?:money|amount|rs\\.?|inr)\\b.{0,40}\\bby mistake\\b", F);
    private static final Pattern GAMBLE = Pattern.compile("\\b(?:casino|betting|satta|matka|rummy|teen patti|dating|escort|adult|forex|crypto (?:signals?|trading|tips?)|stock tips?|"
            + "guaranteed returns?|double your money|binary options|intraday tips?|sure shot|jackpot|lottery)\\b", F);

    private static final Pattern DEBIT_V = Pattern.compile("\\b(?:debited|debit(?!\\s*(?:card|limit))|spent|withdrawn|withdrawal|wdl|wdrl|paid|sent|deducted|purchased|purchase|charged|used for|money transfer|fund transfer|funds transfer|"
            + "trf to|transferred to|transfer to|dr|payment of|txn of|transaction of|txn for|transaction (?:number \\d+ )?for)\\b|\\bupi/(?:dr|p2[am])/", F);
    private static final Pattern CREDIT_V = Pattern.compile("\\b(?:credited|credit(?!\\s*(?:card|limit|score|facility|line|alert!? of the))|deposited|received|refunded|added to|"
            + "cr|trf from|transferred from|transfer from|reversed|reverted|disbursed|salary of)\\b|\\bupi/cr/", F);
    /** The amount sits right next to a past-tense money verb: "Rs 500 debited", "debited for Rs 500", "Spent INR 1,200", "Debit alert". */
    private static final Pattern PAST_ADJ = Pattern.compile("(?:\\b(?:rs\\.?:?|inr)\\s*[\\d,]+(?:\\.\\d+)?(?:/-)?\\s*(?:has been\\s+|have been\\s+|was\\s+|is\\s+|were\\s+|got\\s+)?"
            + "(?:successfully\\s+)?(?:debited|credited|spent|withdrawn|deposited|received|paid|sent|deducted|purchased|transferred|charged|refunded|reversed|added|dr\\b|cr\\b))"
            + "|(?:\\b(?:debited|credited|withdrawn|deposited|deducted|charged|refunded|received|spent|paid|sent|added|transferred|purchased|debit|credit)\\s*(?:by|for|with|of|:|-)?\\s*(?:rs\\.?:?|inr)?\\s*[\\d,]+(?:\\.\\d+)?)"
            + "|(?:\\b(?:debited|credited|withdrawn|deposited|deducted|charged|debit|credit)\\b[^\\n]{0,60}?(?:rs\\.?:?|inr)\\s*[\\d,]+)"
            + "|\\b(?:debit|credit) alert\\b", F);
    private static final Pattern CARD_THANKS = Pattern.compile("\\bthank you for (?:your |the )?payment\\b|\\bpayment (?:of .{0,30}?)?(?:has been |is )?(?:received|credited|posted)\\b", F);
    private static final Pattern AMOUNT = Pattern.compile("(?:\\brs\\.?:?|\\binr\\b[.:]?|\\u20B9)\\s*(-?[0-9][0-9,]*(?:\\.[0-9]{1,2})?)", F);
    private static final Pattern NOT_PAYMENT_BEFORE = Pattern.compile("(?:due|min(?:imum)?|outstanding|o/s|limit|lmt|bal|balance)\\W{0,3}(?:\\w+\\W+){0,2}$", F);
    private static final Pattern BARE_AMOUNT = Pattern.compile("\\b(?:debited|credited|withdrawn|spent|sent|paid|refunded|deposited)\\s+(?:by|for|with|of)\\s+([0-9][0-9,]*(?:\\.[0-9]{1,2})?)\\b", F);
    private static final Pattern FOREIGN = Pattern.compile("\\b(?:usd|eur|gbp|aed|sgd|aud|cad|jpy|chf|myr|thb|hkd|sar|qar|kwd|bhd|omr|nzd|zar|cny|idr|lkr|npr)\\s*[0-9][0-9,]*(?:\\.[0-9]+)?", F);

    private static final Pattern BAL_WORD = Pattern.compile("\\bbal(?:ance)?\\b", F);
    private static final Pattern LABEL_BEFORE = Pattern.compile("((?:\\b(?:avl|avail(?:able)?|total|clear|ledger|current|curr|updated|closing|net|new)\\b[.\\s]*)*)$", F);
    private static final Pattern NEG_BEFORE = Pattern.compile("(?:below|less than|lower than|minimum|min\\.?|maintain\\w*|insufficient|low|amb|avg|average|required|shortfall|falls?)\\W*(?:\\w+\\W+){0,2}$", F);
    private static final Pattern BAL_FILL = Pattern.compile("^(?:[\\s.:\\-=,;]|\\b(?:is|are|of|in|for|rs|inr|available|avl|a/c|acct|account|your|wallet|updated|now|as on|as of|on|cr|dr|ist)\\b|ACCTMASK"
            + "|\\d{1,2}[-/ ](?:\\d{1,2}|[a-z]{3,9})[-/ ]\\d{2,4}|\\d{1,2}:\\d{2}(?::\\d{2})?|[ap]m\\b|\\u20B9)*", F);
    private static final Pattern BAL_NUM = Pattern.compile("^(-?[0-9][0-9,]*(?:\\.[0-9]{1,2})?)(?:\\s*(cr|dr)\\b\\.?)?", F);
    private static final Pattern LIMIT_WORD = Pattern.compile("\\b(?:lmt|limit)\\b", F);
    private static final Pattern LIMIT_FILL = Pattern.compile("^(?:[\\s.:\\-=,;]|\\b(?:is|are|of|in|for|rs|inr|available|avl|your|now|as on|as of|on)\\b|ACCTMASK|\\u20B9)*", F);

    private static final Pattern REF = Pattern.compile("(?:\\bupi\\s*(?:ref(?:erence)?|txn|transaction)?\\s*(?:no|id|number)?\\.?|\\bimps\\s*(?:ref|rrn)?\\s*(?:no)?\\.?|\\bref(?:erence)?\\.?\\s*(?:no|number|id)?\\.?|\\brefno\\b|\\brrn\\b|\\butr\\b|"
            + "\\btxn\\s*(?:id|no|number)\\.?|\\btransaction\\s*(?:id|no|number)\\.?|\\bupi/p2[am]/|\\bupi/(?:cr|dr)/|\\bneft\\s*ref(?:erence)?\\s*(?:no)?\\.?)\\s*[:#.\\-/ ]?\\s*([A-Za-z0-9]{6,})", F);
    private static final Pattern CARD_PAYMENT = Pattern.compile("\\b(?:towards|for|to)\\s+(?:your\\s+)?(?:[a-z]+\\s+){0,3}?(?:credit\\s*card|cc)\\b|\\bcredit\\s*card (?:bill )?payment\\b|\\bcc (?:bill )?payment\\b"
            + "|\\bpayment (?:of .{0,30}?)?(?:has been |is )?received\\b.{0,80}\\bcard\\b|\\bcard\\b.{0,80}\\bpayment (?:of .{0,30}?)?(?:has been |is )?received\\b|\\bthank you for (?:your |the )?payment\\b"
            + "|\\bpayment (?:credited|posted)\\b|\\bpayment (?:of .{0,30}?)?(?:has been )?received (?:towards|on|for) your\\b", F);

    private static final Pattern ATM = Pattern.compile("\\b(?:atm|nfs|cash wdl|cash wdrl|cash withdrawal|cash at)\\b", F);
    private static final Pattern EMI = Pattern.compile("\\b(?:emi|loan (?:instalment|installment|repayment)|loan a/?c|ach|nach|ecs)\\b", F);
    private static final Pattern EMI_PRIN = Pattern.compile("\\b(?:principal|prin)\\b\\s*[:\\-=]?\\s*(?:rs\\.?|inr|\\u20B9)?\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)", F);
    private static final Pattern EMI_INT = Pattern.compile("\\b(?:interest|int\\.?)\\b\\s*[:\\-=]?\\s*(?:rs\\.?|inr|\\u20B9)?\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)", F);
    private static final Pattern FEE = Pattern.compile("\\b(?:sms|amc|annual|service|maintenance|processing|late payment|non[- ]?maintenance|atm|debit card|folio|gst|igst|cgst|sgst|ecs return|cheque return|cheque book|dp|demat|finance|interest|overlimit)\\s+(?:alerts?\\s+)?(?:charges?|fees?|chgs?)\\b"
            + "|\\b(?:charges|fee|penalty|gst on|min(?:imum)? balance charges|late fee|overlimit fee)\\s*(?:for|on|towards|\\b)\\b|\\bcharges? (?:debited|deducted|levied)\\b|\\b(?:igst|cgst|sgst)\\b", F);
    private static final Pattern BILLPAY = Pattern.compile("\\b(?:bbps|bill ?pay(?:ment)?|bill payment|electricity|tneb|tangedco|bescom|water bill|gas bill|recharge|postpaid|dth|broadband|fastag)\\b", F);
    private static final Pattern SALARY = Pattern.compile("\\b(?:salary|payroll|sal(?= credit|/| for)|salary credit)\\b", F);
    private static final Pattern INTEREST = Pattern.compile("\\b(?:interest|int\\.? ?(?:pd|credited|cr)|int\\.?cr|savings interest|fd interest|quarterly interest)\\b", F);
    private static final Pattern UPI = Pattern.compile("\\bupi\\b|\\bvpa\\b|@[a-z]{2,}", F);
    private static final Pattern TRANSFER = Pattern.compile("\\b(?:neft|imps|rtgs|trf|fund transfer|p2a)\\b", F);

    private static final Pattern EVIDENCE_STRONG_EXTRA = Pattern.compile("@[a-z]{2,}|\\bwallet balance\\b|\\bupdated balance\\b", F);
    private static final Pattern EVIDENCE_WEAK = Pattern.compile("\\b(?:upi|neft|imps|rtgs|atm|nfs|a/?c|acct|account|card|wallet|vpa|txn|bank)\\b", F);
    private static final Pattern DELIVERY_WORDS = Pattern.compile("\\b(?:out for delivery|shipped|dispatched|delivered|awb|tracking (?:id|number|no)|courier|consignment|shipment|parcel|"
            + "your order|order (?:id|no|confirmed|placed)|arriving|delivery (?:attempt|partner|executive|agent|boy)|picked up)\\b", F);

    private static boolean isPhone(String sender) {
        return sender != null && sender.replaceAll("[\\s+()\\-]", "").matches("\\d{10,}");
    }

    // ------------------------------------------------------------------ main

    /** What the message is. Never null; {@code sender} may be an SMS header ("VM-HDFCBK") or a phone number. */
    public static Parsed classify(String sender, String body, long at) {
        Parsed p = new Parsed();
        p.at = at;
        boolean phone = isPhone(sender);
        p.sender = phone ? "" : Banks.header(sender);
        String raw = body == null ? "" : body;
        String idSender = phone ? (sender == null ? "" : sender) : p.sender;
        p.id = hash(idSender + "|" + raw);
        String b = raw.replace("\u20B9", " Rs ").replaceAll("\\s+", " ").trim();
        if (b.isEmpty()) return p;
        String s = b;

        // 1. one-time codes, even when they mention an amount
        if (OTP_CODE.matcher(s).find() || OTP_WORD.matcher(s).find() && !PAST_ADJ.matcher(s).find() && !DUE_CTX.matcher(s).find()) {
            p.kind = Parsed.Kind.OTP;
            return p;
        }

        AccountFinder.Found found = AccountFinder.find(sender, s);
        Balances bal = balances(found.masked);
        // "credit card" and "debit card" are things, not verbs; "ignore if already paid" is not a payment.
        String core = IGNORE_IF_PAID.matcher(bal.core.replaceAll("(?i)\\b(credit|debit)\\s*card", "$1card")
                .replaceAll("(?i)\\b(credit|debit)\\s*limit", "$1limit")).replaceAll(" ");
        boolean hardPromoText = HARD_PROMO.matcher(core).find();
        boolean hardPromo = hardPromoText || LINK.matcher(core).find();
        boolean bankHeader = !Banks.fromHeader(sender).isEmpty();
        Matcher refM = REF.matcher(core);
        String ref = "";
        while (refM.find()) {
            String r = refM.group(1);
            if (r.replaceAll("\\D", "").length() >= 6) {
                ref = r;
                break;
            }
        }
        boolean strong = found.hasDigits || bal.has || !ref.isEmpty() || EVIDENCE_STRONG_EXTRA.matcher(core).find();
        boolean weak = bankHeader || EVIDENCE_WEAK.matcher(core).find();
        boolean pastAdj = PAST_ADJ.matcher(core).find();
        double amount = paymentAmount(core);
        boolean foreignOnly = amount <= 0 && FOREIGN.matcher(core).find();
        Parsed.Dir dir = direction(core);
        boolean refundish = REFUND_WORD.matcher(core).find();
        boolean creditedPast = CREDITED_PAST.matcher(core).find() && !REFUND_PENDING.matcher(core).find();
        boolean future = FUTURE_STRONG.matcher(core).find();
        boolean failed = FAILED.matcher(core).find();
        boolean moneyish = (strong || weak && !hardPromo) && !phone;
        if (MISTAKE_RETURN.matcher(b).find()) {
            p.kind = Parsed.Kind.SPAM;
            return finish(p, found, bal, amount, raw);
        }
        if (dir == Parsed.Dir.DEBIT && found.account.isCard() && CARD_THANKS.matcher(core).find()) dir = Parsed.Dir.CREDIT;

        // A refund that is only promised ("initiated", "in 5-7 days") has not moved any money yet.
        if (!phone && refundish && !creditedPast && !failed && !hardPromo && (amount > 0 || REFUND_PENDING.matcher(core).find())
                && Pattern.compile("\\brefund\\b", F).matcher(core).find() && REFUND_PENDING.matcher(core).find()) {
            p.kind = Parsed.Kind.OTHER;
            p.status = Parsed.Status.FUTURE;
            p.note = "refund pending";
            return finish(p, found, bal, amount, raw);
        }

        if (moneyish) {
            // A refund or reversal that says it HAS been credited is money in, even when a failure is mentioned.
            if (refundish && creditedPast && !future && (amount > 0 || foreignOnly)) {
                return money(p, found, bal, core, Parsed.Dir.CREDIT, Parsed.Sub.REFUND, amount, foreignOnly, ref);
            }
            if (failed) {
                p.kind = Parsed.Kind.OTHER;
                p.status = Parsed.Status.FAILED;
                p.note = "failed";
                return finish(p, found, bal, amount, raw);
            }
            if (refundish && !creditedPast) {
                p.kind = Parsed.Kind.OTHER;
                p.status = REFUND_PENDING.matcher(core).find() ? Parsed.Status.FUTURE : Parsed.Status.REVERSED;
                p.note = p.status == Parsed.Status.FUTURE ? "refund pending" : "reversed";
                return finish(p, found, bal, amount, raw);
            }
            if (future) {
                p.status = Parsed.Status.FUTURE;
                p.kind = BILL_CUES.matcher(core).find() || EMI.matcher(core).find() || DUE_CTX.matcher(core).find() ? Parsed.Kind.BILL : Parsed.Kind.OTHER;
                p.note = p.kind == Parsed.Kind.BILL ? billNote(core) : "will be debited";
                p.amount = Math.max(amount, 0);
                return finish(p, found, bal, amount, raw);
            }
            if (REQUEST.matcher(core).find()) {
                p.kind = Parsed.Kind.OTHER;
                p.status = Parsed.Status.REQUEST;
                p.note = "payment request";
                p.amount = Math.max(amount, 0);
                return finish(p, found, bal, amount, raw);
            }
            if (MANDATE.matcher(core).find() && !pastAdj) {
                p.kind = Parsed.Kind.OTHER;
                p.status = Parsed.Status.FUTURE;
                p.note = "mandate";
                return finish(p, found, bal, amount, raw);
            }
        }

        boolean dueOnly = DUE_CTX.matcher(core).find() && !pastAdj;
        boolean looksTxn = moneyish && dir != Parsed.Dir.NONE && (amount > 0 || foreignOnly) && !dueOnly
                && (strong || !hardPromo && weak && (pastAdj || found.hasDigits));
        if (looksTxn && !strong && hardPromo) looksTxn = false;
        if (looksTxn) {
            Parsed.Sub sub = subtype(core, found.account, dir, refundish);
            return money(p, found, bal, core, dir, sub, amount, foreignOnly, ref);
        }

        // 2. balance notices (no money moved)
        boolean limitOnly = !Double.isNaN(bal.limit);
        if (!phone && (bal.has || limitOnly) && !hardPromo && (strong || weak) && dir == Parsed.Dir.NONE) {
            p.kind = Parsed.Kind.BALANCE;
            p.account = found.account;
            p.balance = bal.value;
            p.limit = bal.limit;
            return p;
        }
        if (!phone && failed && (strong || weak && bankHeader)) {
            p.kind = Parsed.Kind.OTHER;
            p.status = Parsed.Status.FAILED;
            p.note = "failed";
            return finish(p, found, bal, amount, raw);
        }

        // 3. bills, receipts, deliveries
        ScamGuard.Verdict v = ScamGuard.assess(b);
        List<ScamGuard.Reason> reasons = v.reasons;
        boolean scamReason = false, loanOnly = reasons.contains(ScamGuard.Reason.LOAN);
        boolean kyc = reasons.contains(ScamGuard.Reason.KYC);
        boolean link = reasons.contains(ScamGuard.Reason.LINK) || reasons.contains(ScamGuard.Reason.SHORT_LINK);
        for (ScamGuard.Reason r : reasons) {
            if (r == ScamGuard.Reason.ASKS_SECRET || r == ScamGuard.Reason.LOTTERY || r == ScamGuard.Reason.AUTHORITY || r == ScamGuard.Reason.JOB
                    || r == ScamGuard.Reason.REMOTE || r == ScamGuard.Reason.COLLECT || r == ScamGuard.Reason.ELECTRICITY || r == ScamGuard.Reason.MISTAKE_REFUND
                    || r == ScamGuard.Reason.PARCEL) scamReason = true;
            if (r != ScamGuard.Reason.LOAN && r != ScamGuard.Reason.LINK && r != ScamGuard.Reason.SHORT_LINK && r != ScamGuard.Reason.URGENT) loanOnly = false;
        }
        boolean gamble = GAMBLE.matcher(b).find();
        // A person's number does not send bank alerts: a "credited to your a/c" text from one is bait.
        boolean phoneBankText = phone && dir != Parsed.Dir.NONE && (amount > 0 || foreignOnly) && (found.hasDigits || bal.has);
        boolean genuineKycNotice = kyc && !scamReason && !link && bankHeader;
        if (scamReason || gamble || phoneBankText || MISTAKE_RETURN.matcher(b).find() || kyc && !genuineKycNotice) {
            p.kind = Parsed.Kind.SPAM;
            return finish(p, found, bal, amount, raw);
        }
        if (genuineKycNotice) {
            p.kind = Parsed.Kind.OTHER;
            p.note = "kyc notice";
            return finish(p, found, bal, amount, raw);
        }
        boolean promoStrong = Pattern.compile("\\b(?:offers?|cash ?back|win|apply now|pre-?approved|eligible|congratulations|free|lucky|get up ?to|% ?off)\\b", F).matcher(core).find();
        if (!phone && BILL_CUES.matcher(core).find() && !promoStrong) {
            p.kind = Parsed.Kind.BILL;
            p.amount = Math.max(amount, firstAmount(core));
            p.note = billNote(core);
            return finish(p, found, bal, amount, raw);
        }
        if (!phone && BILL_RECEIPT.matcher(core).find() && !hardPromoText) {
            p.kind = Parsed.Kind.BILL;
            p.status = Parsed.Status.DONE;
            p.amount = Math.max(amount, firstAmount(core));
            p.note = "paid: " + billNote(core);
            return finish(p, found, bal, amount, raw);
        }
        if (!phone && !hardPromoText && (SmsParser.delivery(sender, b) != null || DELIVERY_WORDS.matcher(core).find() && !promoStrong)) {
            p.kind = Parsed.Kind.DELIVERY;
            return finish(p, found, bal, amount, raw);
        }

        // 4. promotion, spam, personal, other
        char cat = Banks.category(sender);
        boolean promo = hardPromoText || SOFT_PROMO.matcher(core).find() || cat == 'P';
        if (promo) {
            // Unsolicited marketing from a person's number, or from an unknown header with a loan pitch, is spam.
            p.kind = phone || loanOnly && !bankHeader ? Parsed.Kind.SPAM : Parsed.Kind.PROMOTION;
            return finish(p, found, bal, amount, raw);
        }
        if (phone) {
            p.kind = Parsed.Kind.PERSONAL;
            return p;
        }
        p.kind = Parsed.Kind.OTHER;
        return finish(p, found, bal, amount, raw);
    }

    // ------------------------------------------------------------------ building the answer

    private static Parsed money(Parsed p, AccountFinder.Found found, Balances bal, String core, Parsed.Dir dir, Parsed.Sub sub,
                                double amount, boolean foreignOnly, String ref) {
        p.kind = Parsed.Kind.TRANSACTION;
        p.dir = dir;
        p.sub = sub;
        p.status = Parsed.Status.DONE;
        p.unknownAmount = foreignOnly;
        p.amount = foreignOnly ? 0 : amount;
        Account acct = found.account;
        // A card whose message never says credit or debit but states a balance (not a limit) is a debit card.
        if (acct.type == Account.Type.CARD && bal.has && Double.isNaN(bal.limit)) acct = new Account(Account.Type.DEBIT_CARD, acct.bank, acct.last4);
        p.account = acct;
        p.balance = acct.type == Account.Type.CREDIT_CARD || acct.type == Account.Type.CARD ? Double.NaN : bal.value;
        p.limit = bal.limit;
        p.refHash = ref.isEmpty() ? "" : hash("ref|" + ref.toUpperCase(Locale.ROOT));
        if (dir == Parsed.Dir.DEBIT) {
            if (sub == Parsed.Sub.ATM) {
                p.party = "ATM";
                p.category = SpendCategories.CASH;
            } else if (sub == Parsed.Sub.CARD_PAYMENT || sub == Parsed.Sub.EMI || sub == Parsed.Sub.FEE || sub == Parsed.Sub.BILL_PAY) {
                p.party = "";
                p.category = sub == Parsed.Sub.FEE ? SpendCategories.FEES : SpendCategories.BILLS;
                if (sub == Parsed.Sub.EMI && !foreignOnly) {
                    Matcher ep = EMI_PRIN.matcher(core), ei = EMI_INT.matcher(core);
                    double pr = ep.find() ? number(ep.group(1)) : 0;
                    double in = ei.find() ? number(ei.group(1)) : 0;
                    if (pr > 0 && in >= 0 && pr + in <= amount + 1.0) {
                        p.emiPrincipal = pr;
                        p.emiInterest = in;
                    }
                }
            } else {
                BankSms.Payee py = BankSms.payee(core);
                p.party = py.name.replaceAll("(?i)\\s+(?:sms|cust|if not|not you|call|dial|block)\\b.*$", "").trim();
                p.category = BankSms.category(py, core);
            }
        } else {
            p.party = creditParty(core, sub);
        }
        p.snippet = "";
        return p;
    }

    /** Extra fields of a non-money message (balance, account, a short masked text). */
    private static Parsed finish(Parsed p, AccountFinder.Found found, Balances bal, double amount, String raw) {
        if (p.kind == Parsed.Kind.OTHER && p.status != Parsed.Status.DONE || p.kind == Parsed.Kind.BILL || p.kind == Parsed.Kind.OTHER) {
            if (p.account == null && found.hasDigits) p.account = found.account;
        }
        if (p.kind != Parsed.Kind.OTP && p.kind != Parsed.Kind.PERSONAL && p.kind != Parsed.Kind.TRANSACTION) {
            p.snippet = sanitize(raw, 140);
        }
        if (p.kind == Parsed.Kind.OTHER && p.status != Parsed.Status.DONE && amount > 0) p.amount = amount;
        return p;
    }

    private static String billNote(String core) {
        String biller = Billers.canonical(core);
        return biller.isEmpty() ? "bill" : biller;
    }

    // ------------------------------------------------------------------ pieces

    /** Credit or debit by whichever verb comes first (ICICI: "debited for Rs 500; ZOMATO credited" is a debit). */
    static Parsed.Dir direction(String core) {
        // Card statements and messages "from" a person: "transferred from" must not read as "transfer to" etc.
        Matcher d = DEBIT_V.matcher(core);
        Matcher c = CREDIT_V.matcher(core);
        int di = -1, ci = -1;
        while (d.find()) {
            String w = d.group().toLowerCase(Locale.ROOT);
            // "payment of Rs X received" / "transaction of Rs X credited" is money in, "dr" must stand alone as an abbreviation.
            if (w.startsWith("payment of") || w.startsWith("txn of") || w.startsWith("transaction of") || w.startsWith("txn for") || w.startsWith("transaction")) {
                String after = core.substring(d.end(), Math.min(core.length(), d.end() + 200)).toLowerCase(Locale.ROOT);
                if (after.contains("received") || after.contains("credited")) continue;
            }
            di = d.start();
            break;
        }
        while (c.find()) {
            String w = c.group().toLowerCase(Locale.ROOT);
            if (w.equals("cr") || w.equals("added to")) {
                // "Cr" after a number is a balance mark; "added to" needs a wallet or account after it.
                if (w.equals("added to") && !core.substring(c.end(), Math.min(core.length(), c.end() + 40)).toLowerCase(Locale.ROOT)
                        .matches(".*\\b(?:wallet|a/?c|account|acctmask|balance|card)\\b.*")) continue;
                if (w.equals("cr") && !core.substring(Math.max(0, c.start() - 4), c.start()).trim().isEmpty()
                        && core.substring(Math.max(0, c.start() - 12), c.start()).matches(".*[0-9]\\s*$")) continue;
            }
            ci = c.start();
            break;
        }
        if (di < 0 && ci < 0) return Parsed.Dir.NONE;
        if (di < 0) return Parsed.Dir.CREDIT;
        if (ci < 0) return Parsed.Dir.DEBIT;
        return di < ci ? Parsed.Dir.DEBIT : Parsed.Dir.CREDIT;
    }

    private static Parsed.Sub subtype(String core, Account account, Parsed.Dir dir, boolean refundish) {
        String low = core.toLowerCase(Locale.ROOT);
        if (dir == Parsed.Dir.CREDIT) {
            if (refundish) return Parsed.Sub.REFUND;
            if (CARD_PAYMENT.matcher(core).find() && account.isCard()) return Parsed.Sub.CARD_PAYMENT;
            if (SALARY.matcher(core).find()) return Parsed.Sub.SALARY;
            if (INTEREST.matcher(core).find()) return Parsed.Sub.INTEREST;
            if (Pattern.compile("\\b(?:cash deposit|cdm|deposited (?:at|in) (?:cdm|branch)|cash dep)\\b", F).matcher(core).find()) return Parsed.Sub.DEPOSIT;
            if (account.type == Account.Type.WALLET) return Parsed.Sub.WALLET;
            if (UPI.matcher(core).find()) return Parsed.Sub.UPI;
            if (TRANSFER.matcher(core).find()) return Parsed.Sub.TRANSFER;
            return Parsed.Sub.NONE;
        }
        boolean fee = FEE.matcher(core).find();
        if (ATM.matcher(core).find() && !Pattern.compile("\\b(?:upi|pos|purchase|spent)\\b", F).matcher(core).find()) return Parsed.Sub.ATM;
        if (fee) return Parsed.Sub.FEE;
        if (CARD_PAYMENT.matcher(core).find() && !account.isCard()) return Parsed.Sub.CARD_PAYMENT;
        if (EMI.matcher(core).find()) return Parsed.Sub.EMI;
        if (BILLPAY.matcher(core).find() && !account.isCard() && !UPI.matcher(core).find()) return Parsed.Sub.BILL_PAY;
        if (account.type == Account.Type.WALLET) return Parsed.Sub.WALLET;
        if (account.isCard()) return Parsed.Sub.CARD_SPEND;
        if (UPI.matcher(core).find()) return Parsed.Sub.UPI;
        if (TRANSFER.matcher(core).find()) return Parsed.Sub.TRANSFER;
        return Parsed.Sub.NONE;
    }

    /** The first rupee figure that is the payment: not a balance, limit or amount due. SBI's bare "debited by 120.0" last. */
    static double paymentAmount(String core) {
        Matcher m = AMOUNT.matcher(core);
        while (m.find()) {
            String before = core.substring(Math.max(0, m.start() - 24), m.start());
            if (NOT_PAYMENT_BEFORE.matcher(before).find()) continue;
            double v = number(m.group(1));
            if (v > 0) return v;
        }
        m = BARE_AMOUNT.matcher(core);
        if (m.find()) return number(m.group(1));
        return -1;
    }

    private static double firstAmount(String text) {
        Matcher m = AMOUNT.matcher(text);
        while (m.find()) {
            double v = number(m.group(1));
            if (v > 0) return v;
        }
        return 0;
    }

    private static double number(String s) {
        try {
            return Double.parseDouble(s.replace(",", "").replaceAll("\\.$", ""));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** Balance and available-limit statements, found and cut out of the text. */
    static final class Balances {
        boolean has;
        double value = Double.NaN;
        double limit = Double.NaN;
        String core;
    }

    static Balances balances(String text) {
        Balances r = new Balances();
        String t = text;
        // balance
        List<int[]> cuts = new ArrayList<>();
        Matcher w = BAL_WORD.matcher(t);
        while (w.find()) {
            String prefix = t.substring(Math.max(0, w.start() - 40), w.start());
            Matcher lb = LABEL_BEFORE.matcher(prefix);
            int labelStart = w.start();
            if (lb.find()) labelStart = w.start() - lb.group(1).length();
            String beforeLabel = t.substring(Math.max(0, labelStart - 30), labelStart);
            if (NEG_BEFORE.matcher(beforeLabel).find()) continue;
            String window = t.substring(w.end(), Math.min(t.length(), w.end() + 70));
            Matcher fill = BAL_FILL.matcher(window);
            fill.find();
            String rest = window.substring(fill.end());
            Matcher num = BAL_NUM.matcher(rest);
            if (!num.find()) continue;
            double v = number(num.group(1));
            if (Double.isNaN(v) || v == -1 && !num.group(1).startsWith("-")) continue;
            if (num.group(2) != null && num.group(2).equalsIgnoreCase("dr")) v = -Math.abs(v);
            if (!r.has) {
                r.has = true;
                r.value = v;
            }
            cuts.add(new int[]{labelStart, w.end() + fill.end() + num.end()});
        }
        // available credit limit
        Matcher lw = LIMIT_WORD.matcher(t);
        while (lw.find()) {
            String window = t.substring(lw.end(), Math.min(t.length(), lw.end() + 50));
            Matcher fill = LIMIT_FILL.matcher(window);
            fill.find();
            Matcher num = BAL_NUM.matcher(window.substring(fill.end()));
            if (!num.find()) continue;
            String before = t.substring(Math.max(0, lw.start() - 20), lw.start()).toLowerCase(Locale.ROOT);
            if (Double.isNaN(r.limit) && (before.contains("avl") || before.contains("avail"))) r.limit = number(num.group(1));
            cuts.add(new int[]{Math.max(0, lw.start() - (before.contains("avail") ? 10 : before.contains("avl") ? 4 : 0)), lw.end() + fill.end() + num.end()});
        }
        cuts.sort((a, b) -> Integer.compare(b[0], a[0]));
        StringBuilder sb = new StringBuilder(t);
        int lastStart = Integer.MAX_VALUE;
        for (int[] c : cuts) {
            int end = Math.min(c[1], lastStart);
            if (c[0] < end) {
                sb.replace(c[0], end, " ");
                lastStart = c[0];
            }
        }
        r.core = sb.toString();
        return r;
    }

    /** Who paid the user: "UPI/P2A/123/RAVI KUMAR", "from VPA ravi@oksbi", "by NEFT from ACME LTD", "from Ravi". */
    static String creditParty(String core, Parsed.Sub sub) {
        if (sub == Parsed.Sub.SALARY || sub == Parsed.Sub.INTEREST) {
            Matcher n = Pattern.compile("(?i)\\b(?:neft|imps|rtgs)[ -]*cr[-/ ][a-z0-9]+[-/ ]([^-/]{2,40})").matcher(core);
            if (sub == Parsed.Sub.SALARY && n.find()) return BankSms.tidy(n.group(1));
            return "";
        }
        Matcher m = Pattern.compile("(?i)\\bupi/(?:p2[am]|cr)/\\d+/([^/.\\n]{2,40})").matcher(core);
        if (m.find()) return BankSms.tidy(m.group(1));
        m = Pattern.compile("(?i)\\b(?:neft|imps|rtgs)[ -]*cr[-/ ][a-z0-9]+[-/ ]([^-/]{2,40})").matcher(core);
        if (m.find()) return BankSms.tidy(m.group(1));
        m = Pattern.compile("(?i)\\b(?:from|by)\\s+(?:vpa\\s+)?([a-z0-9._-]+)@[a-z]+").matcher(core);
        if (m.find()) {
            String user = m.group(1);
            if (user.replaceAll("\\D", "").length() >= 8) return "";
            return BankSms.tidy(user.replaceAll("[._-]+", " ").replaceAll("\\d+", " "));
        }
        m = Pattern.compile("(?i)\\b(?:transfer|neft|imps|rtgs)\\s+from\\s+([a-z][a-z .&'-]{1,40}?)(?=\\s+(?:ref|on|via|to|in|,|\\.|-)|[.,;(]|$)").matcher(core);
        if (m.find()) return BankSms.tidy(m.group(1));
        m = Pattern.compile("(?i)\\b(?:received|credited|deposited)\\b(?:[^.;]|(?<=\\d)\\.(?=\\d)){0,60}?\\b(?:from|by)\\s+([a-z][a-z .&'-]{1,40}?)(?=\\s+(?:ref|on|via|to|in|has|is|with|using|at|info|upi|avl|bal|,|\\.|-)|[.,;(]|$)").matcher(core);
        while (m.find()) {
            String n = m.group(1).trim();
            if (!n.matches("(?i)(?:your|you|a/?c|account|acctmask|card|bank|mobile|the|neft|imps|rtgs|upi|vpa|cash).*")) return BankSms.tidy(n);
        }
        m = Pattern.compile("(?i)\\b([a-z][a-z0-9 &.'-]{2,30}?)\\s+(?:credited|paid you|sent you)\\b").matcher(core);
        if (m.find() && m.group(1).trim().split(" ").length <= 4 && !m.group(1).toLowerCase(Locale.ROOT).matches(".*\\b(?:a/?c|account|acctmask|card|rs|inr|your|bank|has been|is)\\b.*")) {
            return BankSms.tidy(m.group(1));
        }
        return "";
    }

    // ------------------------------------------------------------------ text safety and ids

    /** The message for the Spam/Promotions tabs: long digit runs (phone, account and card numbers) are cut to their last 4. */
    public static String sanitize(String text, int max) {
        if (text == null) return "";
        String t = text.replaceAll("\\s+", " ").trim();
        Matcher m = Pattern.compile("\\d[\\d ]{5,}\\d|\\d{7,}").matcher(t);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String digits = m.group().replaceAll("\\D", "");
            // Keep amounts like 1,50,000 (they have commas, so no run) and short numbers; mask the long runs.
            String rep = digits.length() >= 7 ? "XXXX" + digits.substring(digits.length() - 4) : m.group();
            m.appendReplacement(sb, Matcher.quoteReplacement(rep));
        }
        m.appendTail(sb);
        String out = sb.toString();
        return out.length() <= max ? out : out.substring(0, max - 1) + "…";
    }

    /** A 64-bit FNV-1a of the text as 16 hex digits. */
    public static String hash(String text) {
        long h = 0xcbf29ce484222325L;
        for (int i = 0; i < text.length(); i++) {
            h ^= text.charAt(i);
            h *= 0x100000001b3L;
        }
        return String.format(Locale.ROOT, "%016x", h);
    }
}
