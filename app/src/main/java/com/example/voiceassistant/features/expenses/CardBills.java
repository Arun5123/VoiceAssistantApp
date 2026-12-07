package com.example.voiceassistant.features.expenses;

import com.example.voiceassistant.features.billdue.Billers;
import com.example.voiceassistant.features.billdue.DueDates;
import com.example.voiceassistant.features.sms.SmsInsights;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Credit card bills from statement and due-reminder SMS: bank, card's last 4 digits, total due,
 * minimum due and due date; a later "payment received" message (or the user's "mark it paid")
 * settles it. Also decides which bills to bring up 3 days and 1 day before the due date. Pure Java;
 * due dates are read with billdue's {@link DueDates}.
 */
public final class CardBills {
    private CardBills() {}

    /** Days of inbox to read for card bills. */
    public static final int DAYS = 45;

    private static final int F = Pattern.CASE_INSENSITIVE;
    private static final Pattern CARD = Pattern.compile("\\b(credit\\s*card|cc|card)\\b", F);
    private static final Pattern DEBIT_CARD = Pattern.compile("\\bdebit\\s+card\\b", F);
    private static final Pattern BILLISH = Pattern.compile("\\b(total\\s+(?:amount|amt\\.?)?\\s*due|amount\\s+due|amt\\.?\\s+due|"
            + "min(?:imum)?\\.?\\s+(?:amount|amt\\.?)?\\s*due|statement|payment\\s+due|is\\s+due|due\\s+(?:date|on|by)|"
            + "total\\s+outstanding|pay\\s+by)\\b", F);
    private static final Pattern OTP = Pattern.compile("\\b(otp|one time password)\\b", F);
    private static final Pattern RECEIPT = Pattern.compile("\\b(payment\\s+(?:of\\s+.{0,30}?)?(?:has\\s+been\\s+|is\\s+|was\\s+)?"
            + "(?:received|successful|credited|realised|realized|processed)|received\\s+(?:your\\s+|a\\s+)?payment|"
            + "thank(?:s|\\s+you)\\s+for\\s+(?:your\\s+|the\\s+|making\\s+)?(?:the\\s+)?payment|"
            + "(?:debited|paid|transferred)\\b.{0,60}\\b(?:towards|to|for)\\s+(?:your\\s+)?(?:[a-z]+\\s+){0,3}?credit\\s*card)\\b", F);
    /** "Please ignore if already paid", "if not paid by", "payment received after the due date": not receipts. */
    private static final Pattern IGNORE_IF_PAID = Pattern.compile("(?:(?:please|pls|kindly)\\s+)?(?:ignore|disregard)[^.]{0,30}?"
            + "\\bif\\s+(?:you\\s+have\\s+)?(?:already\\s+)?(?:paid|made\\s+the\\s+payment)\\b|\\bif\\s+(?:already\\s+)?paid[^.]{0,20}?"
            + "(?:ignore|disregard)\\b|\\bif\\s+not\\s+paid\\b|\\bpayments?\\s+(?:received|made)\\s+after\\s+(?:the\\s+)?due\\s+date\\b"
            + "|\\bnot\\s+(?:paid|received)\\b", F);

    private static final Pattern LAST4 = Pattern.compile("(?:x+|\\*+|ending(?:\\s+(?:with|in))?\\s*|no\\.?\\s*)\\s*(\\d{4})(?!\\d)", F);
    private static final String MONEY = "(?:rs\\.?|inr|₹)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)";
    private static final Pattern TOTAL = Pattern.compile("(?:total\\s+(?:amount|amt\\.?)?\\s*due|(?<!min\\.?\\s{0,3})(?<!minimum\\s{0,3})"
            + "(?:amount|amt\\.?)\\s+due|total\\s+due|total\\s+outstanding|outstanding(?:\\s+amount)?|payment\\s+of|bill\\s+of|"
            + "statement\\s+(?:amount|balance)|bill\\s+amount)\\s*(?:is|of|:|-|=)?\\s*" + MONEY, F);
    private static final Pattern MINIMUM = Pattern.compile("min(?:imum)?\\.?\\s*(?:amount|amt\\.?)?\\s*due\\s*(?:is|of|:|-|=)?\\s*" + MONEY, F);
    private static final Pattern ANY_MONEY = Pattern.compile(MONEY, F);
    private static final Pattern NOT_TOTAL_BEFORE = Pattern.compile("(min|minimum|bal|balance|limit|avl|available|lmt)[^0-9]{0,16}$", F);

    /** The card bill one message announces, or null. */
    public static CardBill parse(String sender, String body, long sentAt, ZoneId zone) {
        if (body == null || BankSms.isPhoneNumber(sender)) return null;
        String b = IGNORE_IF_PAID.matcher(body.replace('₹', '₹')).replaceAll(" ");
        if (OTP.matcher(b).find() || !CARD.matcher(b).find() || DEBIT_CARD.matcher(b).find()) return null;
        if (!BILLISH.matcher(b).find() || RECEIPT.matcher(b).find()) return null;
        // A card bill names a credit card, or a card number with its amounts due.
        boolean credit = Pattern.compile("\\bcredit\\s*card|\\bcc\\b|\\bsbi\\s*card|\\bonecard\\b|\\bamex\\b", F).matcher(b).find();
        Matcher last4 = LAST4.matcher(b);
        boolean hasLast4 = last4.find();
        if (!credit && !hasLast4) return null;
        double total = money(TOTAL, b);
        double minimum = money(MINIMUM, b);
        if (total <= 0) total = firstAmount(b);
        if (total <= 0 && minimum <= 0) return null;
        LocalDate sent = Instant.ofEpochMilli(sentAt).atZone(zone).toLocalDate();
        LocalDate due = DueDates.find(b, sent);
        String bank = BankSms.bank(sender, b);
        if (bank.isEmpty()) bank = Billers.senderCore(sender);
        return new CardBill(bank, hasLast4 ? last4.group(1) : "", Math.max(0, total), Math.max(0, minimum), due, sentAt, false);
    }

    private static double money(Pattern p, String b) {
        Matcher m = p.matcher(b);
        while (m.find()) {
            // "Minimum Amount Due" also contains "Amount Due".
            String before = b.substring(Math.max(0, m.start() - 10), m.start()).toLowerCase(Locale.ROOT);
            if (p == TOTAL && before.matches(".*\\bmin(imum)?\\.?\\s*$")) continue;
            double v = number(m.group(1));
            if (v > 0) return v;
        }
        return -1;
    }

    private static double firstAmount(String b) {
        Matcher m = ANY_MONEY.matcher(b);
        while (m.find()) {
            if (NOT_TOTAL_BEFORE.matcher(b.substring(Math.max(0, m.start() - 24), m.start())).find()) continue;
            double v = number(m.group(1));
            if (v > 0) return v;
        }
        return -1;
    }

    private static double number(String s) {
        try {
            return Double.parseDouble(s.replace(",", "").replaceAll("\\.$", ""));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** True when {@code body} (sent after the bill) says this card's bill was paid. */
    static boolean isPaymentFor(CardBill bill, String sender, String body) {
        if (body == null) return false;
        String b = IGNORE_IF_PAID.matcher(body).replaceAll(" ");
        if (!RECEIPT.matcher(b).find() || !CARD.matcher(b).find()) return false;
        // "debited from A/c XX1234 towards Credit Card XX4321": any of the numbers may be the card.
        Matcher last4 = LAST4.matcher(b);
        boolean numbered = false;
        while (last4.find()) {
            numbered = true;
            if (last4.group(1).equals(bill.last4)) return true;
        }
        if (numbered && !bill.last4.isEmpty()) return false;
        if (bill.bank.isEmpty()) return false;
        String bankWord = "\\b" + Pattern.quote(bill.bank) + "\\b";
        return Pattern.compile(bankWord, F).matcher(b).find()
                || Billers.senderCore(sender).toLowerCase(Locale.ROOT).contains(bill.bank.toLowerCase(Locale.ROOT));
    }

    /** The latest bill of each card in {@code inbox} (any order), paid when a later receipt arrived; newest first. */
    public static List<CardBill> scan(Collection<SmsInsights.Message> inbox, ZoneId zone) {
        List<SmsInsights.Message> messages = new ArrayList<>(inbox);
        messages.sort(Comparator.comparingLong((SmsInsights.Message m) -> m.at).reversed());
        Map<String, CardBill> latest = new LinkedHashMap<>();
        for (SmsInsights.Message m : messages) {
            CardBill b = parse(m.sender, m.body, m.at, zone);
            if (b == null) continue;
            String card = sameCard(latest, b);
            CardBill have = latest.get(card);
            if (have == null) {
                latest.put(card, b);
            } else if (have.due == null && b.due != null) {
                latest.put(card, merge(b, have));
            } else if (have.due != null && have.due.equals(b.due) || b.due == null) {
                // An older message about the same bill fills in what the newer reminder left out.
                latest.put(card, merge(have, b));
            }
        }
        List<CardBill> out = new ArrayList<>();
        for (CardBill b : latest.values()) {
            boolean paid = false;
            for (SmsInsights.Message m : messages) {
                if (m.at > b.sentAt && isPaymentFor(b, m.sender, m.body)) {
                    paid = true;
                    break;
                }
            }
            out.add(paid ? b.asPaid() : b);
        }
        out.sort(Comparator.comparingLong((CardBill b) -> b.sentAt).reversed());
        return out;
    }

    /** The key in {@code latest} of the card {@code b} is from: same bank, and same last 4 when both say. */
    private static String sameCard(Map<String, CardBill> latest, CardBill b) {
        for (Map.Entry<String, CardBill> e : latest.entrySet()) {
            CardBill o = e.getValue();
            if (!o.bank.equalsIgnoreCase(b.bank)) continue;
            if (o.last4.isEmpty() || b.last4.isEmpty() || o.last4.equals(b.last4)) return e.getKey();
        }
        return b.card();
    }

    /** {@code main} with the gaps (last 4, amounts, date) filled from {@code other}. */
    private static CardBill merge(CardBill main, CardBill other) {
        return new CardBill(main.bank, main.last4.isEmpty() ? other.last4 : main.last4,
                main.total > 0 ? main.total : other.total, main.minimum > 0 ? main.minimum : other.minimum,
                main.due != null ? main.due : other.due, main.sentAt, main.paid);
    }

    /** Applies the user's "mark it paid" (keys from {@link CardBill#key()}). */
    public static List<CardBill> withUserPaid(List<CardBill> bills, Collection<String> paidKeys) {
        List<CardBill> out = new ArrayList<>();
        for (CardBill b : bills) out.add(!b.paid && paidKeys.contains(b.key()) ? b.asPaid() : b);
        return out;
    }

    /** Unpaid bills due today or later (or overdue up to a week), soonest first. */
    public static List<CardBill> unpaid(List<CardBill> bills, LocalDate today) {
        List<CardBill> out = new ArrayList<>();
        for (CardBill b : bills) {
            if (!b.paid && b.due != null && !b.due.isBefore(today.minusDays(7))) out.add(b);
        }
        out.sort(Comparator.comparing((CardBill b) -> b.due));
        return out;
    }

    /** One reminder to give today. */
    public static final class Reminder {
        public final CardBill bill;
        /** 3 or 1: the "three days before" or the "one day before" reminder. */
        public final int stage;

        Reminder(CardBill bill, int stage) {
            this.bill = bill;
            this.stage = stage;
        }

        /** "hdfc|4321|2026-11-13#3": remembered so each reminder is given once. */
        public String key() {
            return bill.key() + "#" + stage;
        }
    }

    /**
     * Reminders due today: 2-3 days before the due date the "3 days" one, 0-1 days before the
     * "1 day" one (a day late when the phone was off), each once ({@code done} holds given keys).
     */
    public static List<Reminder> reminders(List<CardBill> bills, LocalDate today, Collection<String> done) {
        List<Reminder> out = new ArrayList<>();
        for (CardBill b : bills) {
            if (b.paid || b.due == null) continue;
            long days = ChronoUnit.DAYS.between(today, b.due);
            int stage = days >= 2 && days <= 3 ? 3 : days >= 0 && days <= 1 ? 1 : 0;
            if (stage == 0) continue;
            Reminder r = new Reminder(b, stage);
            if (!done.contains(r.key())) out.add(r);
        }
        out.sort(Comparator.comparing((Reminder r) -> r.bill.due));
        return out;
    }

    /** The bill a question names ("hdfc", "4321"), or the soonest unpaid one when none is named. */
    public static CardBill pick(List<CardBill> bills, String named, LocalDate today) {
        if (named != null && !named.isEmpty()) {
            for (CardBill b : bills) {
                if (b.bank.equalsIgnoreCase(named) || b.last4.equals(named)) return b;
            }
            return null;
        }
        List<CardBill> open = unpaid(bills, today);
        if (!open.isEmpty()) return open.get(0);
        return bills.isEmpty() ? null : bills.get(0);
    }

    /** Keys ("bank|1234|2026-11-13" or with "#3") still worth keeping: due in the last 60 days or later. */
    public static List<String> prune(Collection<String> keys, LocalDate today) {
        List<String> out = new ArrayList<>();
        for (String k : keys) {
            String base = k.contains("#") ? k.substring(0, k.indexOf('#')) : k;
            int bar = base.lastIndexOf('|');
            try {
                if (bar > 0 && !LocalDate.parse(base.substring(bar + 1)).isBefore(today.minusDays(60))) out.add(k);
            } catch (RuntimeException ignored) {
                // "?" or garbage: drop it
            }
        }
        return out;
    }
}
