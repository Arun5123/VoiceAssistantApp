package com.example.voiceassistant.features.subscriptions;

import com.example.voiceassistant.features.billdue.Billers;
import com.example.voiceassistant.features.expenses.BankSms;
import com.example.voiceassistant.features.expenses.Txn;
import com.example.voiceassistant.features.ledger.Parsed;
import com.example.voiceassistant.features.ledger.SameTxn;
import com.example.voiceassistant.features.ledger.SmsClassifier;
import com.example.voiceassistant.features.sms.SmsInsights;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Money that left the user's account, read from one bank, card, UPI or biller SMS. Builds on the
 * expense reader {@link BankSms} and adds what it leaves out on purpose: AutoPay / e-mandate debits
 * ("Rs 649 debited towards NETFLIX via e-mandate", "UPI AutoPay of Rs 119 for Spotify executed"),
 * credit card bill payments and biller receipts ("Payment of Rs 1,240 received for TNEB service no
 * ..."). Mandate set-ups, pre-debit notices, reminders, failures and OTPs are not payments. Pure Java.
 */
public final class PaymentSms {
    private PaymentSms() {}

    private static final int F = Pattern.CASE_INSENSITIVE;

    /** One payment out. */
    public static final class Payment {
        public final double amount;
        /** Who was paid as the bank wrote it ("Netflix", "Tangedco"), "" when not stated. */
        public final String payee;
        /** The message, lower-case, for keyword searches. */
        public final String text;
        public final String bank;
        public final String sender;
        public final long at;

        public Payment(double amount, String payee, String text, String bank, String sender, long at) {
            this.amount = amount;
            this.payee = payee == null ? "" : payee;
            this.text = text == null ? "" : text.toLowerCase(Locale.ROOT);
            this.bank = bank == null ? "" : bank;
            this.sender = sender == null ? "" : sender;
            this.at = at;
        }

        /** The payee and the message, for keyword matching. */
        public String haystack() {
            return payee.toLowerCase(Locale.ROOT) + " | " + text;
        }

        @Override
        public String toString() {
            return amount + " " + payee + " @" + at;
        }
    }

    private static final Pattern OTP = Pattern.compile("\\b(otp|one time password|verification code)\\b", F);
    /** Setting up, changing or cancelling a mandate moves no money. */
    private static final Pattern MANDATE_SETUP = Pattern.compile("\\b(?:mandate|auto ?pay|standing instruction|e-?nach)\\b"
            + "[^.]{0,60}?\\b(?:created|registered|set ?up|activated|approved|revoked|cancell?ed|paused|modified|updated|"
            + "request|requested|pending)\\b|\\b(?:create|set ?up|register|approve|revoke|cancel)\\w*\\s+(?:a |the |your )?"
            + "(?:upi[- ]?)?(?:e-?)?(?:mandate|auto ?pay)\\b", F);
    /** A notice before the money goes, or money that never went. */
    private static final Pattern NOT_YET = Pattern.compile("\\b(?:will be|shall be|to be|would be)\\s+(?:auto[ -]?)?"
            + "(?:debited|deducted|charged|paid|presented|processed|executed)\\b|\\bpre-?debit\\b|\\bupcoming\\b|\\breminder\\b"
            + "|\\b(?:declined|failed|failure|unsuccessful|could not|insufficient|reversed|rejected)\\b"
            + "|\\b(?:is|are) due\\b|\\bdue (?:on|by)\\b|\\bpay (?:now|before|by)\\b|\\bscheduled (?:for|on)\\b", F);
    /** A receipt says when the next bill is due; that isn't a reminder. */
    private static final Pattern NEXT_DUE = Pattern.compile("\\bnext\\s+(?:bill\\s+)?(?:due|billing|renewal)\\s*(?:date|on)?[^.]*", F);
    private static final Pattern MANDATE_WORDS = Pattern.compile("\\b(?:upi[- ]?)?(?:e-?)?mandate\\b|\\b(?:upi[- ]?)?auto ?pay\\b"
            + "|\\be-?nach\\b|\\bstanding instruction\\b", F);
    /** Clearly done: a debit, a receipt, a successful recharge or AutoPay. */
    private static final Pattern DONE = Pattern.compile("\\b(?:debited|deducted|paid|spent|charged"
            + "|payment (?:of .{0,40}?)?(?:has been |is |was )?(?:received|successful|successfully|done|processed|executed|credited)"
            + "|received (?:your |the )?payment|thank(?:s| you) for (?:the |your |making )?(?:bill )?payment"
            + "|successfully (?:paid|executed|processed|debited|completed)|(?:executed|processed|completed) successfully"
            + "|recharge (?:of .{0,50}?)?(?:is |was |has been )?(?:successful|done)|(?:txn|transaction) (?:is |was )?successful)\\b", F);
    /** Money coming in, not going out. */
    private static final Pattern INCOMING = Pattern.compile("\\bcredited to (?:your )?(?:a/?c|acct|account)\\b|\\breceived from\\b"
            + "|\\breceived (?:rs\\.?|inr|₹)\\s*[\\d,.]+\\s+from\\b", F);
    private static final Pattern AMOUNT = Pattern.compile("(?:rs\\.?|inr|₹)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)", F);
    private static final Pattern NOT_PAYMENT_BEFORE = Pattern.compile("(bal|balance|limit|avl|available|lmt|due|outstanding)[^0-9]{0,14}$", F);

    /** The payment in one SMS, or null when it isn't one. {@code at} is when it arrived. */
    public static Payment parse(String sender, String body, long at) {
        if (body == null || body.trim().isEmpty() || isPhoneNumber(sender)) return null;
        String b = body.replace('₹', '₹');
        if (OTP.matcher(b).find() || MANDATE_SETUP.matcher(b).find()) return null;
        String receipt = NEXT_DUE.matcher(b).replaceAll(" ");
        if (NOT_YET.matcher(receipt).find()) return null;
        // The expense reader skips mandate wording (it mostly means a set-up); here it's a debit that happened.
        String plain = MANDATE_WORDS.matcher(receipt).replaceAll("upi");
        Txn t = BankSms.parse(sender, plain, at);
        if (t != null) return t.isDebit() ? new Payment(t.amount, t.merchant, b, t.bank, sender, at) : null;
        // Card bill payments and biller receipts.
        if (!DONE.matcher(receipt).find() || INCOMING.matcher(receipt).find()) return null;
        double amount = amount(receipt);
        if (amount <= 0) return null;
        return new Payment(amount, Services.nameIn(b), b, BankSms.bank(sender, b), sender, at);
    }

    /** Payments in the messages (any order), each transaction once, oldest first. */
    public static List<Payment> fromMessages(Collection<SmsInsights.Message> messages) {
        List<Payment> out = new ArrayList<>();
        List<Parsed> keptParsed = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (SmsInsights.Message m : messages) {
            if (m == null || m.body == null) continue;
            Parsed cp = SmsClassifier.classify(m.sender, m.body, m.at);
            if (!seen.add(cp.id)) continue;
            Payment p = parse(m.sender, m.body, m.at);
            if (p == null) continue;
            boolean dup = false;
            for (int i = 0; i < out.size(); i++) {
                Payment prev = out.get(i);
                Parsed prevCp = keptParsed.get(i);
                if (SameTxn.sameAlert(m.sender, cp.account, p.amount, false, p.payee, cp.refHash, p.at,
                        prev.sender, prevCp.account, prev.amount, false, prev.payee, prevCp.refHash, prev.at)) {
                    dup = true;
                    break;
                }
            }
            if (!dup) {
                keptParsed.add(cp);
                out.add(p);
            }
        }
        out.sort(Comparator.comparingLong(p -> p.at));
        return out;
    }

    static double amount(String body) {
        Matcher m = AMOUNT.matcher(body);
        while (m.find()) {
            String before = body.substring(Math.max(0, m.start() - 22), m.start());
            if (NOT_PAYMENT_BEFORE.matcher(before).find()) continue;
            try {
                double v = Double.parseDouble(m.group(1).replace(",", "").replaceAll("\\.$", ""));
                if (v > 0) return v;
            } catch (NumberFormatException ignored) {
                // next one
            }
        }
        return -1;
    }

    static boolean isPhoneNumber(String sender) {
        return sender != null && sender.replaceAll("[\\s+-]", "").matches("\\d{6,}");
    }
}
