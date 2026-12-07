package com.example.voiceassistant.features.billdue;

import com.example.voiceassistant.features.sms.SmsInsights;
import com.example.voiceassistant.features.sms.SmsParser;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Finds the bills in the SMS inbox: the latest bill message per biller with its due date, marked
 * paid when a later "payment received" message from the same biller arrived. Pure Java (no Android
 * calls), so the whole decision is unit-tested.
 */
public final class BillScan {
    private BillScan() {}

    /** Days of inbox to read. */
    public static final int DAYS = 35;

    /** "If you have already paid" and the like, inside a reminder. */
    private static final String PAID_CLAUSE = "(?:you\\s+have\\s+|you'?ve\\s+|it\\s+is\\s+|the\\s+(?:bill|amount|payment)\\s+(?:is|has\\s+been)\\s+)?"
            + "(?:already\\s+)?(?:paid|made\\s+(?:the\\s+)?payment|(?:the\\s+)?payment\\s+(?:is\\s+|has\\s+been\\s+)?(?:already\\s+)?(?:made|done|paid))"
            + "(?:\\s+already)?\\b";
    /**
     * Reminder wording that mentions paying without being a receipt: "please ignore if already
     * paid", "payment received after the due date attracts a surcharge", "if not paid by...".
     * It is removed before a message is read as a bill or a receipt.
     */
    private static final Pattern IGNORE_IF_PAID = Pattern.compile(
            "(?i)(?:(?:please|pls|kindly)\\s+)?(?:ignore|disregard)[^.]{0,30}?\\bif\\s+" + PAID_CLAUSE
                    + "|\\bif\\s+" + PAID_CLAUSE + "[^.]{0,25}?(?:(?:please|pls|kindly)\\s+)?(?:ignore|disregard)\\b"
                    + "|\\bif\\s+(?:you\\s+have\\s+|you'?ve\\s+)?already\\s+(?:paid|made the payment)\\b"
                    + "|\\balready\\s+paid\\s*\\?\\s*(?:(?:please|pls|kindly)\\s+)?(?:ignore|disregard)\\b"
                    + "|\\b(?:any\\s+)?(?:payments?\\s+)?(?:received|made|paid)\\s+(?:after|beyond)\\s+(?:the\\s+)?(?:due|last)\\s+date\\b"
                    + "|\\b(?:is\\s+|are\\s+)?not\\s+(?:paid|received)\\b");
    /** Clearly a receipt for a bill. */
    private static final Pattern PAID_STRONG = Pattern.compile(
            "(?i)\\b(payment (?:of .{0,40}?)?(?:has been |is |was )?(?:received|successful|successfully|done|credited|realised|realized)"
                    + "|received (?:your |the )?payment|thank(?:s| you) for (?:the |your |making )?(?:bill )?payment"
                    + "|bill (?:payment )?(?:of .{0,30}?)?(?:is |has been )?paid|successfully paid|has been paid|paid successfully"
                    + "|recharge (?:of .{0,30}?)?(?:is )?successful)\\b");
    /** A payment, but it could be anything paid from the same bank ("Rs 500 spent on your card"). */
    private static final Pattern PAID_WEAK = Pattern.compile("(?i)\\b(paid|debited|auto ?debit(?:ed)?|deducted)\\b");
    /** A notice before the money goes: "EMI will be auto debited on 6 Nov. Maintain sufficient balance." */
    private static final Pattern FUTURE = Pattern.compile("(?i)\\b(?:will|shall|would|to)\\s+be\\s+(?:auto\\s*-?\\s*)?"
            + "(?:debited|deducted|paid|charged|presented)\\b|\\b(?:maintain|keep|ensure)\\s+(?:sufficient|adequate|enough)\\s+"
            + "(?:balance|funds)\\b|\\bscheduled\\s+(?:for|on)\\b");
    /** The user paying someone else from the same bank: "payment of Rs 200 to SWIGGY via UPI is successful". */
    private static final Pattern TRANSFER = Pattern.compile("(?i)\\b(?:upi|vpa|imps|spent|sent|transferred)\\b|@"
            + "|\\bpayment of (?:rs\\.?|inr|₹)\\s*[\\d,.]+\\s+to\\s+(?!your\\b|you\\b)\\w");
    /** A debit that names the card bill: "Rs 12,400 debited ... towards your HDFC credit card bill". */
    private static final Pattern CARD_PAYMENT = Pattern.compile("(?i)\\b(?:towards|for|to)\\s+(?:your\\s+)?(?:[a-z]+\\s+){0,3}?credit\\s*card");

    /** All bills from {@code inbox} (any order), one per biller, newest first. */
    public static List<DueBill> scan(Collection<SmsInsights.Message> inbox, ZoneId zone) {
        List<SmsInsights.Message> messages = new ArrayList<>(inbox);
        messages.sort(Comparator.comparingLong((SmsInsights.Message m) -> m.at).reversed());
        Map<String, DueBill> latest = new LinkedHashMap<>();
        Map<String, DueBill> undated = new LinkedHashMap<>();
        // The first message about each bill: a receipt after it pays the bill even when an
        // "ignore if already paid" reminder came later.
        Map<String, Long> first = new HashMap<>();
        for (SmsInsights.Message m : messages) {
            DueBill b = bill(m, zone);
            if (b == null) continue;
            first.merge(b.key(), b.sentAt, Math::min);
            String group = b.kind;
            if (b.due != null) {
                if (!latest.containsKey(group)) latest.put(group, b);
            } else if (!undated.containsKey(group)) {
                undated.put(group, b);
            }
        }
        for (Map.Entry<String, DueBill> e : undated.entrySet()) {
            if (!latest.containsKey(e.getKey())) latest.put(e.getKey(), e.getValue());
        }
        List<DueBill> out = new ArrayList<>();
        for (DueBill b : latest.values()) {
            long since = b.due == null ? b.sentAt : first.getOrDefault(b.key(), b.sentAt);
            out.add(paidAfter(b, since, messages) ? b.asPaid() : b);
        }
        out.sort(Comparator.comparingLong((DueBill b) -> b.sentAt).reversed());
        return out;
    }

    /** The bill one message announces, or null. */
    static DueBill bill(SmsInsights.Message m, ZoneId zone) {
        if (m.body == null) return null;
        String body = IGNORE_IF_PAID.matcher(m.body).replaceAll(" ");
        SmsParser.Bill b = SmsParser.bill(m.sender, body);
        if (b == null) return null;
        LocalDate sent = Instant.ofEpochMilli(m.at).atZone(zone).toLocalDate();
        LocalDate due = DueDates.parse(b.dueDate, sent);
        if (due == null) due = DueDates.find(body, sent);
        String kind = Billers.ofMessage(body);
        if (kind.isEmpty()) kind = Billers.canonical(b.biller);
        String name = kind;
        if (kind.isEmpty()) {
            kind = Billers.senderCore(m.sender).toLowerCase(Locale.ROOT);
            name = b.biller.isEmpty() ? kind : b.biller;
        }
        if (kind.isEmpty()) return null;
        return new DueBill(kind, name, b.amount, due, m.at, m.sender == null ? "" : m.sender, false);
    }

    /** A message after {@code since} (the first message about the bill) says it was paid. */
    static boolean paidAfter(DueBill b, long since, List<SmsInsights.Message> messages) {
        for (SmsInsights.Message m : messages) {
            if (m.at <= since || m.body == null) continue;
            if (isReceiptFor(b, m)) return true;
        }
        return false;
    }

    static boolean isReceiptFor(DueBill b, SmsInsights.Message m) {
        String body = IGNORE_IF_PAID.matcher(m.body).replaceAll(" ");
        boolean strong = PAID_STRONG.matcher(body).find();
        if (SmsParser.bill(m.sender, body) != null && !strong) return false; // another reminder
        boolean sameSender = !b.sender.isEmpty() && Billers.senderCore(b.sender).equals(Billers.senderCore(m.sender));
        String kind = Billers.ofMessage(body);
        boolean sameKind = !kind.isEmpty() && kind.equals(b.kind);
        // A receipt from the biller's own sender id that names no other bill type counts too,
        // unless it's the user paying someone else from the same bank (UPI, "to SWIGGY").
        if (strong) return sameKind || (sameSender && kind.isEmpty() && !TRANSFER.matcher(body).find());
        if (FUTURE.matcher(body).find()) return false; // "will be auto debited on 6 Nov"
        // "Rs 1,240 debited for TNEB" pays the electricity bill; "Rs 500 spent on card" doesn't pay the card bill.
        return PAID_WEAK.matcher(body).find() && sameKind
                && (!Billers.CARD.equals(b.kind) || CARD_PAYMENT.matcher(body).find());
    }

    /** Unpaid bills due on {@code from}..{@code to} (inclusive), soonest first. */
    public static List<DueBill> unpaidBetween(List<DueBill> bills, LocalDate from, LocalDate to) {
        List<DueBill> out = new ArrayList<>();
        for (DueBill b : bills) {
            if (!b.paid && b.due != null && !b.due.isBefore(from) && !b.due.isAfter(to)) out.add(b);
        }
        out.sort(Comparator.comparing((DueBill b) -> b.due));
        return out;
    }

    /** Paid bills due on {@code from}..{@code to}, soonest first. */
    public static List<DueBill> paidBetween(List<DueBill> bills, LocalDate from, LocalDate to) {
        List<DueBill> out = new ArrayList<>();
        for (DueBill b : bills) {
            if (b.paid && b.due != null && !b.due.isBefore(from) && !b.due.isAfter(to)) out.add(b);
        }
        out.sort(Comparator.comparing((DueBill b) -> b.due));
        return out;
    }

    /** The evening alert: unpaid bills due today or tomorrow that weren't alerted or marked paid yet. */
    public static List<DueBill> toAlert(List<DueBill> bills, LocalDate today, Collection<String> done) {
        List<DueBill> out = new ArrayList<>();
        for (DueBill b : unpaidBetween(bills, today, today.plusDays(1))) {
            if (!done.contains(b.key())) out.add(b);
        }
        return out;
    }

    /** The bill a question asks about ("credit card", "mobile", "hdfc"), or null. */
    public static DueBill find(List<DueBill> bills, String asked) {
        if (asked == null || asked.isEmpty()) return null;
        for (DueBill b : bills) {
            if (b.kind.equals(asked)) return b;
        }
        String a = asked.toLowerCase(Locale.ROOT);
        for (DueBill b : bills) {
            if (b.name.toLowerCase(Locale.ROOT).contains(a) || b.sender.toLowerCase(Locale.ROOT).contains(a.replace(" ", ""))) return b;
        }
        return null;
    }

    /** Applies the user's "I've paid it" answers (keys from {@link DueBill#key()}). */
    public static List<DueBill> withUserPaid(List<DueBill> bills, Collection<String> paidKeys) {
        List<DueBill> out = new ArrayList<>();
        for (DueBill b : bills) out.add(!b.paid && paidKeys.contains(b.key()) ? b.asPaid() : b);
        return out;
    }

    /**
     * The bills of a reminder alarm: the ones already booked for that day ("k1;k2;") plus
     * {@code bills}, each once. One alarm per day, so a second "remind me" for the same morning
     * adds to the first instead of replacing it.
     */
    public static String mergeKeys(String booked, List<DueBill> bills) {
        java.util.LinkedHashSet<String> keys = new java.util.LinkedHashSet<>();
        if (booked != null) {
            for (String k : booked.split(";")) if (!k.isEmpty()) keys.add(k);
        }
        for (DueBill b : bills) keys.add(b.key());
        StringBuilder sb = new StringBuilder();
        for (String k : keys) sb.append(k).append(';');
        return sb.toString();
    }

    /** 0..255, different for every day in any 256-day stretch: the reminder alarm slot of {@code day}. */
    public static int reminderSlot(LocalDate day) {
        return (int) Math.floorMod(day.toEpochDay(), 256L);
    }

    /** Keys ("kind|2026-11-05") still worth remembering: due dates in the last 40 days or later. */
    public static List<String> prune(Collection<String> keys, LocalDate today) {
        List<String> out = new ArrayList<>();
        for (String k : keys) {
            int bar = k.lastIndexOf('|');
            try {
                if (bar > 0 && !LocalDate.parse(k.substring(bar + 1)).isBefore(today.minusDays(40))) out.add(k);
            } catch (RuntimeException ignored) {
                // "?" or garbage: drop it
            }
        }
        return out;
    }
}
