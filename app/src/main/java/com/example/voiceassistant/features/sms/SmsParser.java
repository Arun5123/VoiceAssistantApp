package com.example.voiceassistant.features.sms;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the useful part of an SMS: a bank payment or credit, a delivery update, or a bill that is
 * due. Rule-based for Indian bank, shop and biller formats; everything stays on the phone.
 */
public final class SmsParser {
    private SmsParser() {}

    /** A debit (or credit) the bank reported. */
    public static final class Transaction {
        public final double amount;
        public final boolean credit;
        public final String merchant; // "" when the message doesn't say

        Transaction(double amount, boolean credit, String merchant) {
            this.amount = amount;
            this.credit = credit;
            this.merchant = merchant;
        }
    }

    /** "Your Amazon order ... is out for delivery." */
    public static final class Delivery {
        public final String shop;
        public final String item;   // "" when not named
        public final String status; // ordered, shipped, out for delivery, delivered
        public final String orderId;

        Delivery(String shop, String item, String status, String orderId) {
            this.shop = shop;
            this.item = item;
            this.status = status;
            this.orderId = orderId;
        }
    }

    /** "Your electricity bill of Rs 1,240 is due on 05-Nov." */
    public static final class Bill {
        public final String biller;
        public final double amount;  // 0 when not stated
        public final String dueDate; // as written, "" when not stated

        Bill(String biller, double amount, String dueDate) {
            this.biller = biller;
            this.amount = amount;
            this.dueDate = dueDate;
        }
    }

    private static final Pattern AMOUNT = Pattern.compile(
            "(?i)(?:\\b(?:rs|inr)\\.?|₹)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)");
    /** "Avl Bal Rs 12,000", "credit limit Rs ...": amounts that aren't the payment. */
    private static final Pattern NOT_PAYMENT_BEFORE = Pattern.compile("(?i)(bal|balance|limit|avl|available)[^0-9]{0,12}$");
    private static final Pattern DEBIT = Pattern.compile(
            "(?i)\\b(debited|debit|spent|paid|withdrawn|purchase|sent|deducted|dr\\.?)\\b");
    private static final Pattern CREDIT = Pattern.compile("(?i)\\b(credited|received|deposited|refund(ed)?|cr\\.?)\\b");
    /** Not a payment that happened: reminders, requests, failures, OTPs. */
    private static final Pattern NOT_DONE = Pattern.compile(
            "(?i)\\b(otp|one time password|will be debited|is due|due on|due date|request(ed)? (money|for|of|from)|"
                    + "collect request|payment request|money request|requested|"
                    + "failed|declined|unsuccessful|reversed|scheduled|mandate|e-?mandate|autopay set|minimum due)\\b");
    private static final Pattern BANKISH = Pattern.compile("(?i)\\b(a/c|acct|account|card|upi|bank|imps|neft|vpa|txn|ref)\\b");
    private static final Pattern VPA = Pattern.compile("(?i)\\b(?:to|vpa)\\s+(?:vpa\\s+)?([a-z0-9._-]+)@[a-z]+");
    private static final Pattern AT = Pattern.compile(
            "(?i)\\b(?:at|to|towards|for)\\s+([a-z0-9][a-z0-9 &.'*-]{1,30}?)(?=\\s+(?:on|via|ref|upi|using|from|avl|txn)\\b|[.,;(]|$)");
    private static final Pattern INFO = Pattern.compile("(?i)\\binfo[:\\s-]+([a-z0-9][a-z0-9 &.*-]{1,30})");

    /** A completed bank payment or credit, or null. */
    public static Transaction transaction(String sender, String body) {
        if (body == null || isPhoneNumber(sender)) return null;
        if (NOT_DONE.matcher(body).find() || !BANKISH.matcher(body).find()) return null;
        boolean debit = DEBIT.matcher(body).find();
        boolean credit = CREDIT.matcher(body).find();
        if (!debit && !credit) return null;
        double amount = paymentAmount(body);
        if (amount <= 0) return null;
        // "debited ... and credited to Ravi" is still your payment: debit wins when both appear.
        boolean isCredit = credit && !debit;
        return new Transaction(amount, isCredit, isCredit ? "" : merchant(body));
    }

    /** The first rupee amount that isn't a balance or a limit. */
    static double paymentAmount(String body) {
        Matcher m = AMOUNT.matcher(body);
        while (m.find()) {
            String before = body.substring(Math.max(0, m.start() - 20), m.start());
            if (NOT_PAYMENT_BEFORE.matcher(before).find()) continue;
            try {
                return Double.parseDouble(m.group(1).replace(",", ""));
            } catch (NumberFormatException ignored) {
                // try the next one
            }
        }
        return -1;
    }

    /** Who was paid: a UPI id's name, "at SWIGGY", "Info: AMAZON"; "" when unknown. */
    static String merchant(String body) {
        Matcher m = INFO.matcher(body);
        if (m.find()) return tidy(m.group(1));
        m = VPA.matcher(body);
        if (m.find()) return tidy(m.group(1).replaceAll("[._-]+", " ").replaceAll("\\d+", ""));
        m = AT.matcher(body);
        while (m.find()) {
            String name = tidy(m.group(1));
            // "to your a/c", "to 98XXXX1234": not a payee name.
            if (!name.isEmpty() && !name.matches("(?i)(your|a/c|ac|acct|account|card|you|xx.*|\\*+.*|\\d.*)( .*)?")) return name;
        }
        return "";
    }

    private static final Pattern SHOP = Pattern.compile(
            "(?i)\\b(amazon|flipkart|myntra|meesho|ajio|nykaa|swiggy|zomato|blinkit|zepto|bigbasket|jiomart|delhivery|"
                    + "blue ?dart|ekart|xpressbees|dtdc|india post|shadowfax|ecom express|tata ?cliq|croma|reliance digital)\\b");
    private static final String[][] STATUS = {
            {"(?i)\\bout for delivery\\b", "out for delivery"},
            {"(?i)\\b(not|couldn't|could not|unable to) (be )?deliver(ed)?\\b|\\bdelivery (attempt )?(failed|unsuccessful)\\b",
                    "delivery failed"},
            // "will be delivered" is still on the way.
            {"(?i)(?<!\\bbe )(?<!\\bget )\\b(has been |was |successfully )?delivered\\b", "delivered"},
            {"(?i)\\b(shipped|dispatched|in transit|on the way|has left)\\b", "shipped"},
            {"(?i)\\b(arriving|will be delivered|expected (delivery|by))\\b", "arriving"},
            {"(?i)\\b(order (is )?(placed|confirmed)|thank you for (your )?order)\\b", "ordered"},
    };
    private static final Pattern ITEM = Pattern.compile(
            "(?i)\\b(?:your (?:package|order|shipment|item)s? (?:with|containing|for)|order for|package with)\\s+(.{3,60}?)"
                    + "(?=\\s+(?:has|is|was|will|and|from|worth|of)\\b|[.,(]|$)");
    private static final Pattern ORDER_ID = Pattern.compile("(?i)\\border\\s*(?:id|no\\.?|number|#)?\\s*[:#]?\\s*([A-Z0-9][A-Z0-9-]{5,})");

    /** A delivery update, or null. */
    public static Delivery delivery(String sender, String body) {
        if (body == null) return null;
        // Sender ids are shortened: "VK-FLPKRT", "AZ-AMAZON", "JM-AMZNIN".
        String from = sender == null ? "" : sender.replaceAll("(?i)flpkrt|flpkart", "flipkart").replaceAll("(?i)amzn\\w*", "amazon")
                .replaceAll("(?i)myntr\\w*", "myntra").replaceAll("(?i)swigy|swiggi", "swiggy").replaceAll("^[A-Z]{2}-", " ");
        Matcher shop = SHOP.matcher(body + " " + from);
        if (!shop.find()) return null;
        String status = null;
        for (String[] s : STATUS) {
            if (Pattern.compile(s[0]).matcher(body).find()) {
                status = s[1];
                break;
            }
        }
        if (status == null) return null;
        Matcher item = ITEM.matcher(body);
        return new Delivery(capitalize(shop.group(1).toLowerCase(Locale.ROOT).replace("  ", " ")),
                item.find() ? tidy(item.group(1)) : "", status, orderId(body));
    }

    /** An order id has a digit: "Order confirmed" is not order "confirmed". */
    static String orderId(String body) {
        Matcher id = ORDER_ID.matcher(body);
        while (id.find()) {
            if (id.group(1).matches(".*\\d.*")) return id.group(1);
        }
        return "";
    }

    private static final Pattern BILL = Pattern.compile("(?i)\\b(bill|due|payment due|amount due|total due|pay by|recharge)\\b");
    private static final Pattern DUE_DATE = Pattern.compile(
            "(?i)\\b(?:due (?:date|on|by)?|pay by|before|by)\\s*[:-]?\\s*"
                    + "(\\d{1,2}[-/. ](?:\\d{1,2}|[a-z]{3,9})(?:[-/. ]\\d{2,4})?|[a-z]{3,9} \\d{1,2}(?:,? \\d{4})?)");
    private static final Pattern BILLER = Pattern.compile(
            "(?i)\\b(electricity|eb|tneb|tangedco|bescom|water|gas|airtel|jio|vi|vodafone|bsnl|act fibernet|broadband|"
                    + "dth|tata play|credit card|card|loan|emi|insurance|lic|postpaid|mobile)\\b");

    /** A bill that's due (not a payment already made), or null. */
    public static Bill bill(String sender, String body) {
        if (body == null || isPhoneNumber(sender)) return null; // a friend's "pay the bill by 5th" is not a bill
        String text = DUE_TO.matcher(body).replaceAll(" "); // "due to maintenance" is not a due date
        if (!BILL.matcher(text).find() || PAID.matcher(text).find()) return null;
        Matcher due = DUE_DATE.matcher(text);
        boolean hasDue = due.find();
        double amount = paymentAmount(text);
        if (!hasDue && (amount <= 0 || !text.toLowerCase(Locale.ROOT).contains("due"))) return null;
        return new Bill(billerName(sender, text), Math.max(0, amount), hasDue ? due.group(1).trim() : "");
    }

    private static final Pattern DUE_TO = Pattern.compile("(?i)\\bdue to\\b");
    private static final Pattern PAID = Pattern.compile(
            "(?i)\\b(paid|received|successful|successfully|thank you for (the |your )?payment)\\b");

    /** The biller a payment confirmation is for ("Payment of Rs 1,240 received for your electricity bill"), or null. */
    public static String billPaid(String sender, String body) {
        if (body == null || isPhoneNumber(sender)) return null;
        if (!BILL.matcher(body).find() || !PAID.matcher(body).find()) return null;
        return billerName(sender, body);
    }

    private static String billerName(String sender, String body) {
        Matcher biller = BILLER.matcher(body);
        String name = biller.find() ? biller.group(1) : (sender == null ? "" : sender.replaceAll("^[A-Za-z]{2}-", ""));
        return capitalize(name.toLowerCase(Locale.ROOT));
    }

    /** Messages from people have phone numbers as the sender; banks and shops use names ("AX-HDFCBK"). */
    static boolean isPhoneNumber(String sender) {
        return sender != null && sender.replaceAll("[\\s+-]", "").matches("\\d{6,}");
    }

    private static String tidy(String s) {
        return capitalize(s.trim().replaceAll("\\s+", " ").replaceAll("[*.]+$", "").trim());
    }

    private static String capitalize(String s) {
        if (s.isEmpty()) return s;
        StringBuilder out = new StringBuilder();
        for (String w : s.toLowerCase(Locale.ROOT).split(" ")) {
            if (w.isEmpty()) continue;
            if (out.length() > 0) out.append(' ');
            out.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return out.toString();
    }
}
