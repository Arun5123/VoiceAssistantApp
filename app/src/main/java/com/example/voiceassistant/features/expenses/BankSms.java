package com.example.voiceassistant.features.expenses;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads one bank SMS as spending: a debit (UPI, card, ATM, NEFT/IMPS, auto-debit) or a refund.
 * Everything else gives null: OTPs, balance alerts, salary and other credits, failed or declined
 * payments, payment requests, due reminders and card statements, and the payment of a credit
 * card bill itself (the card's own purchases are already counted one by one).
 * Formats of HDFC, ICICI, SBI, Axis, Kotak and UPI apps. Pure Java, nothing leaves the phone.
 */
public final class BankSms {
    private BankSms() {}

    private static final int F = Pattern.CASE_INSENSITIVE;

    private static final Pattern OTP = Pattern.compile("\\b(otp|one time password|verification code|"
            + "do not share|never share|valid for \\d+ ?min)", F);
    /** Not money that moved: failures, requests, reminders, statements, notices of later debits. */
    private static final Pattern NOT_DONE = Pattern.compile("\\b(declined|failed|failure|unsuccessful|could not be|"
            + "insufficient|will be (?:auto[ -]?)?(?:debited|deducted|credited|charged|processed)|to be debited|"
            + "is due|are due|due on|due date|due by|amount due|amt due|min(?:imum)? due|total due|statement|"
            + "has requested|requested money|collect request|payment request|request of|mandate|autopay (?:set|registered)|"
            + "scheduled|standing instruction|si (?:set|registered)|pre-?approved|apply now|"
            + "limit (?:increased|enhanced)|cheque book|kyc)\\b", F);
    private static final Pattern BANKISH = Pattern.compile("\\b(a/?c|acct|account|card|upi|bank|imps|neft|rtgs|vpa|"
            + "txn|ref(?:no)?|atm|wallet|debit card|credit card)\\b|@[a-z]+", F);
    private static final Pattern DEBIT = Pattern.compile("\\b(debited|debit|spent|paid|withdrawn|withdrawal|"
            + "cash wdl|purchase|purchased|sent|deducted|dr|charged|used for|transaction of|txn of|trf to|transferred to)\\b", F);
    private static final Pattern CREDIT = Pattern.compile("\\b(credited|received|deposited|cr|added to your)\\b", F);
    private static final Pattern REFUND = Pattern.compile("\\b(refund|refunded|reversal|reversed|credited back|"
            + "cashback|chargeback|reverted)\\b", F);
    /** The user paying the card bill from the bank, or the card saying the bill payment arrived. */
    private static final Pattern CARD_BILL_PAYMENT = Pattern.compile("\\b(?:towards|for|to)\\s+(?:your\\s+)?"
            + "(?:[a-z]+\\s+){0,3}?(?:credit\\s*card|cc)\\b|\\bcredit card (?:bill )?payment\\b"
            + "|\\bcc (?:bill )?payment\\b|\\bpayment (?:of .{0,30}?)?(?:has been |is )?received\\b.{0,60}\\bcard\\b"
            + "|\\bcard\\b.{0,60}\\bpayment (?:of .{0,30}?)?(?:has been |is )?received\\b|\\bthank you for (?:your |the )?payment\\b", F);

    private static final Pattern AMOUNT = Pattern.compile("(?:rs\\.?|inr|₹)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)", F);
    private static final Pattern NOT_PAYMENT_BEFORE = Pattern.compile("(bal|balance|limit|avl|available|lmt)[^0-9]{0,14}$", F);
    /** SBI writes "debited by 120.0" with no currency. */
    private static final Pattern BARE_AMOUNT = Pattern.compile("\\b(?:debited|credited|withdrawn|spent|sent|paid|"
            + "refunded)\\s+(?:by|for|with|of)?\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)\\b", F);

    private static final Pattern CASH = Pattern.compile("\\b(atm|withdrawn|withdrawal|cash wdl|nfs|cash withdrawal)\\b", F);
    private static final Pattern TRANSFER = Pattern.compile("\\b(neft|imps|rtgs|trf to|transferred to|fund transfer|p2a)\\b", F);

    // Payee patterns, most reliable first.
    private static final Pattern AXIS_UPI = Pattern.compile("\\bupi/(p2[am])/\\d+/([^/.\\n]{2,40})", F);
    private static final Pattern ICICI_CREDITED = Pattern.compile("[;,.]\\s*([a-z][a-z0-9 &.'*-]{1,40}?)\\s+credited\\b", F);
    private static final Pattern VPA = Pattern.compile("\\b(?:to|vpa|trf to)\\s+(?:vpa\\s+)?([a-z0-9._-]+)@[a-z]+", F);
    private static final Pattern AXIS_CARD = Pattern.compile("\\bIST\\s+(.+?)\\s+avl\\b", F);
    private static final Pattern INFO = Pattern.compile("\\binfo[:\\s-]+(?:upi/|ach/|nach/)?([a-z][a-z0-9 &.*-]{1,30})", F);
    private static final Pattern AT_TO = Pattern.compile("\\b(?:at|to|towards|trf to|transferred to|for)\\s+"
            + "([a-z0-9][a-z0-9 &.'*-]{1,35}?)(?=\\s+(?:on|via|ref|refno|upi|using|from|avl|txn|with|thru|through|by|is|has)\\b|[.,;(\\n]|\\s*$)", F);
    private static final Pattern ON_MERCHANT = Pattern.compile("\\bon\\s+(?:ind\\*)?([a-z][a-z0-9*&'. -]{2,30}?)"
            + "(?=\\.\\s|\\.$|\\s+avl\\b|\\s+on\\b|\\s*$)", F);
    private static final Pattern NOT_A_NAME = Pattern.compile("^(your|you|a/?c|ac|acct|account|card|bank|rs|inr|xx|x\\d|\\d|"
            + "\\*|date|ref|upi|vpa|beneficiary|the|it|this|mobile|linked|dispute|details|fraud|report|queries|assistance|"
            + "support|help|block|blocking|unauthorized|unauthorised|[a-z]+ bank)\\b"
            + "|\\b(bank card|credit card|debit card|a/c|account|bank$)", F);
    private static final Pattern DISCLAIMER_TAIL = Pattern.compile(
            "(?i)(?:\\b(?:trxn?\\.?|txn)\\s*)?(?:\\bif\\s+)?\\bnot\\s+(?:done\\s+by\\s+you|you)\\b.*$"
                    + "|\\b(?:to|for)\\s+(?:report\\s+)?(?:dispute|details|fraud|assistance|queries)\\b.*$"
                    + "|\\bsms\\s+block\\b.*$");
    private static final Pattern FEE_OR_INTEREST = Pattern.compile(
            "\\b(?:late\\s+(?:payment\\s+)?(?:fee|charges?)|finance\\s+charges?|interest\\s+(?:charges?|debited|levied)|"
                    + "(?:annual|renewal|processing|overlimit|maintenance)\\s+(?:fee|charges?)|gst|igst|cgst|sgst)\\b", F);
    private static final Pattern REFUND_FROM = Pattern.compile("\\b(?:refund|cashback|reversal)\\s+(?:of\\s+.{0,25}?\\s+)?"
            + "(?:from|by|for your|for)\\s+([a-z][a-z0-9 &.'-]{1,30}?)(?=\\s+(?:order|has|is|on|to|of)\\b|[.,;(]|\\s*$)", F);

    private static final Pattern BANK = Pattern.compile("\\b(hdfc|icici|sbi|state bank|axis|kotak|yes bank|indusind|"
            + "idfc|rbl|au small|hsbc|citi|amex|american express|bank of baroda|bob|pnb|canara|indian bank|iob|"
            + "union bank|federal|onecard|one card|paytm|airtel payments|jupiter|fi money|tmb|tamilnad mercantile)\\b", F);

    /** The spending in one SMS, or null when it isn't any. {@code at} is when it arrived. */
    public static Txn parse(String sender, String body, long at) {
        if (body == null || body.trim().isEmpty() || isPhoneNumber(sender)) return null;
        String b = body.replace('\u20B9', '₹');
        if (OTP.matcher(b).find() || !BANKISH.matcher(b).find()) return null;
        boolean reversedCredit = Pattern.compile("\\b(?:has been |have been |is |was )?(?:reversed|reverted)\\s+(?:back\\s+)?(?:to|in|into)\\b", F)
                .matcher(b).find();
        boolean refund = REFUND.matcher(b).find() && (CREDIT.matcher(b).find() || reversedCredit
                || b.toLowerCase(Locale.ROOT).contains("refund") || b.toLowerCase(Locale.ROOT).contains("cashback"));
        if (NOT_DONE.matcher(b).find()) return null;
        if (!refund && !FEE_OR_INTEREST.matcher(b).find() && CARD_BILL_PAYMENT.matcher(b).find()) return null;
        boolean debit = DEBIT.matcher(b).find();
        if (!refund && !debit) return null;
        if (refund && Pattern.compile("\\b(initiated|will be|within \\d|in \\d+-?\\d* (working |business )?days)\\b", F)
                .matcher(b).find() && !Pattern.compile("\\b(credited|processed|reversed)\\b", F).matcher(b).find()) return null;
        double amount = amount(b);
        if (amount <= 0) return null;
        String bank = bank(sender, b);
        if (refund) {
            String merchant = refundMerchant(b);
            String cat = SpendCategories.ofMerchant(merchant);
            return new Txn(Txn.Kind.REFUND, amount, merchant, cat.isEmpty() ? SpendCategories.OTHER : cat, bank, at);
        }
        if (CASH.matcher(b).find() && !Pattern.compile("\\b(upi|pos|purchase|spent)\\b", F).matcher(b).find()) {
            return new Txn(Txn.Kind.DEBIT, amount, "ATM", SpendCategories.CASH, bank, at);
        }
        Payee p = payee(b);
        return new Txn(Txn.Kind.DEBIT, amount, p.name, category(p, b), bank, at);
    }

    /** Who was paid, and whether the message itself says it went to a person. */
    public static final class Payee {
        public final String name;
        public final boolean person;

        Payee(String name, boolean person) {
            this.name = name;
            this.person = person;
        }
    }

    public static Payee payee(String b) {
        Matcher m = AXIS_UPI.matcher(b);
        if (m.find()) return new Payee(tidy(m.group(2)), m.group(1).equalsIgnoreCase("p2a"));
        m = VPA.matcher(b);
        if (m.find()) {
            String user = m.group(1);
            // 9876543210@ybl: a phone number, so a person.
            if (user.replaceAll("\\D", "").length() >= 8) return new Payee("", true);
            String name = tidy(user.replaceAll("[._-]+", " ").replaceAll("\\d+", " "));
            return new Payee(name, false);
        }
        m = ICICI_CREDITED.matcher(b);
        if (m.find() && usable(m.group(1))) return new Payee(tidy(m.group(1)), false);
        m = INFO.matcher(b);
        if (m.find() && usable(m.group(1))) return new Payee(tidy(m.group(1)), false);
        m = AXIS_CARD.matcher(b);
        if (m.find() && usable(m.group(1))) return new Payee(tidy(m.group(1)), false);
        String clean = DISCLAIMER_TAIL.matcher(b).replaceAll("").trim();
        m = AT_TO.matcher(clean);
        while (m.find()) {
            if (usable(m.group(1))) return new Payee(tidy(m.group(1)), false);
        }
        m = ON_MERCHANT.matcher(clean);
        while (m.find()) {
            if (usable(m.group(1))) return new Payee(tidy(m.group(1)), false);
        }
        return new Payee("", false);
    }

    private static boolean usable(String name) {
        String n = name.trim();
        return n.length() >= 2 && !NOT_A_NAME.matcher(n).find() && !n.matches("(?i).*\\d{4,}.*");
    }

    public static String category(Payee p, String body) {
        String byName = SpendCategories.ofMerchant(p.name);
        if (!byName.isEmpty()) return byName;
        if (p.person || TRANSFER.matcher(body).find()) return SpendCategories.TRANSFERS;
        if (Pattern.compile("\\bupi\\b|@", F).matcher(body).find() && SpendCategories.looksLikePerson(p.name)) {
            return SpendCategories.TRANSFERS;
        }
        // "towards loan EMI", "ACH debit for LIC premium" name no payee but say what it was.
        if (Pattern.compile("\\b(emi|loan|ach|nach|insurance|premium|bill ?pay|bbps)\\b", F).matcher(body).find()) {
            return SpendCategories.BILLS;
        }
        if (FEE_OR_INTEREST.matcher(body).find()) return SpendCategories.FEES;
        return SpendCategories.OTHER;
    }

    private static String refundMerchant(String b) {
        Matcher m = REFUND_FROM.matcher(b);
        if (m.find() && usable(m.group(1))) return tidy(m.group(1));
        String shop = SpendCategories.ofMerchant(b);
        if (!shop.isEmpty()) {
            Matcher k = Pattern.compile("\\b(amazon|flipkart|myntra|ajio|swiggy|zomato|uber|ola|irctc|bigbasket|blinkit|"
                    + "zepto|makemytrip|redbus|nykaa|meesho)\\b", F).matcher(b);
            if (k.find()) return tidy(k.group(1));
        }
        return "";
    }

    /** The first rupee amount that isn't a balance or a limit; SBI's bare "debited by 120.0" otherwise. */
    static double amount(String body) {
        Matcher m = AMOUNT.matcher(body);
        while (m.find()) {
            String before = body.substring(Math.max(0, m.start() - 22), m.start());
            if (NOT_PAYMENT_BEFORE.matcher(before).find()) continue;
            double v = number(m.group(1));
            if (v > 0) return v;
        }
        m = BARE_AMOUNT.matcher(body);
        if (m.find()) return number(m.group(1));
        return -1;
    }

    private static double number(String s) {
        try {
            return Double.parseDouble(s.replace(",", "").replaceAll("\\.$", ""));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** "HDFC", "SBI"... from the message or the sender id ("AX-HDFCBK"), "" when unknown. */
    public static String bank(String sender, String body) {
        Matcher m = BANK.matcher(body == null ? "" : body);
        if (m.find()) return bankName(m.group(1));
        String s = sender == null ? "" : sender.toUpperCase(Locale.ROOT);
        if (s.contains("HDFC")) return "HDFC";
        if (s.contains("ICICI")) return "ICICI";
        if (s.contains("SBI") || s.contains("SBMSMS") || s.contains("CBSSBI")) return "SBI";
        if (s.contains("AXIS")) return "Axis";
        if (s.contains("KOTAK") || s.contains("KOTAKB")) return "Kotak";
        if (s.contains("TMBANK") || s.contains("TMBBNK")) return "TMB";
        return "";
    }

    static String bankName(String raw) {
        String r = raw.toLowerCase(Locale.ROOT);
        switch (r) {
            case "hdfc": return "HDFC";
            case "icici": return "ICICI";
            case "sbi": case "state bank": return "SBI";
            case "axis": return "Axis";
            case "kotak": return "Kotak";
            case "yes bank": return "Yes Bank";
            case "indusind": return "IndusInd";
            case "idfc": return "IDFC";
            case "rbl": return "RBL";
            case "au small": return "AU";
            case "hsbc": return "HSBC";
            case "citi": return "Citi";
            case "amex": case "american express": return "Amex";
            case "bank of baroda": case "bob": return "Bank of Baroda";
            case "pnb": return "PNB";
            case "iob": return "IOB";
            case "tmb": case "tamilnad mercantile": return "TMB";
            case "onecard": case "one card": return "OneCard";
            default: return Character.toUpperCase(r.charAt(0)) + r.substring(1);
        }
    }

    /** Messages from people have phone numbers as the sender; banks use names ("AX-HDFCBK"). */
    public static boolean isPhoneNumber(String sender) {
        return sender != null && sender.replaceAll("[\\s+-]", "").matches("\\d{6,}");
    }

    public static String tidy(String s) {
        String t = s.replace('*', ' ').replace('_', ' ').trim().replaceAll("\\s+", " ")
                .replaceAll("(?i)^(ind|mps|pos|ecom|upi)\\s+", "")
                .replaceAll("(?i)\\s+(pvt|private)?\\s*(ltd|limited)$", "")
                .replaceAll("[.\\-]+$", "").trim();
        if (t.isEmpty()) return t;
        StringBuilder out = new StringBuilder();
        for (String w : t.toLowerCase(Locale.ROOT).split(" ")) {
            if (w.isEmpty()) continue;
            if (out.length() > 0) out.append(' ');
            out.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return out.toString();
    }
}
