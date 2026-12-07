package com.example.voiceassistant.features.billcards;

import com.example.voiceassistant.features.billdue.Billers;
import com.example.voiceassistant.features.billdue.DueBill;
import com.example.voiceassistant.features.expenses.CardBill;
import com.example.voiceassistant.features.sms.SmsInsights;
import com.example.voiceassistant.features.subscriptions.PaymentSms;
import com.example.voiceassistant.features.subscriptions.Services;
import com.example.voiceassistant.features.subscriptions.Subscription;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Puts every pending bill Jarvis knows into one list: the bills, card statements and auto-debits the billdue / expenses /
 * subscriptions scans already found, the mobile / DTH recharge notices in the SMS inbox, and bill mails or WhatsApp
 * messages saved by the companion. Pure Java: the caller reads the phone and passes the lists in.
 */
public final class BillGather {
    private BillGather() {}

    /** Unpaid bills this many days late still count. */
    public static final int OVERDUE_DAYS = 30;
    /** An auto-debit is listed when it falls within this many days. */
    public static final int AUTODEBIT_DAYS = 7;
    /** A bill message with no due date is dropped after this many days. */
    public static final int UNDATED_DAYS = 20;

    /** One saved mail / chat message, reduced to what the bill reading needs. */
    public static final class Note {
        public final PendingBill.Source source;
        public final String sender;
        public final String text;
        public final long at;

        public Note(PendingBill.Source source, String sender, String text, long at) {
            this.source = source;
            this.sender = sender == null ? "" : sender;
            this.text = text == null ? "" : text;
            this.at = at;
        }
    }

    /** What the phone gave. Null lists count as empty. */
    public static final class Inputs {
        public List<DueBill> bills;
        public List<CardBill> cards;
        public List<Subscription> subs;
        public List<SmsInsights.Message> sms;
        public List<Note> notes;
        /** Keys the owner marked paid in the billcards store. */
        public Collection<String> paidKeys;
        public ZoneId zone = ZoneId.systemDefault();
    }

    public static List<PendingBill> gather(Inputs in, LocalDate today) {
        List<PendingBill> out = new ArrayList<>();
        if (in == null || today == null) return out;
        Set<String> paid = new HashSet<>(in.paidKeys == null ? new ArrayList<String>() : in.paidKeys);
        List<SmsInsights.Message> sms = in.sms == null ? new ArrayList<SmsInsights.Message>() : in.sms;
        List<Note> notes = in.notes == null ? new ArrayList<Note>() : in.notes;

        if (in.bills != null) for (DueBill b : in.bills) add(out, fromBill(b, sms, in.zone), today);
        if (in.cards != null) for (CardBill c : in.cards) if (!c.paid) add(out, fromCard(c), today);
        List<PendingBill> recharges = rechargeNotices(sms, notes, in.zone, today);
        for (PendingBill r : recharges) addMerged(out, r, today);
        for (PendingBill n : noteBills(notes, in.zone, today)) addMerged(out, n, today);
        if (in.subs != null) for (Subscription s : in.subs) {
            PendingBill p = fromSubscription(s, today);
            if (p != null && !duplicateCharge(out, p)) add(out, p, today);
        }

        List<PendingBill> kept = new ArrayList<>();
        for (PendingBill p : out) {
            if (paid.contains(p.paidKey) || paid.contains(p.key())) continue;
            kept.add(p);
        }
        kept.sort(Comparator.comparing((PendingBill p) -> p.due == null ? LocalDate.MAX : p.due)
                .thenComparing((PendingBill p) -> p.type));
        return kept;
    }

    private static void add(List<PendingBill> out, PendingBill p, LocalDate today) {
        if (p == null) return;
        if (p.due != null && p.due.isBefore(today.minusDays(OVERDUE_DAYS))) return;
        if (p.due == null && ChronoUnit.DAYS.between(day(p.seenAt, ZoneId.systemDefault()), today) > UNDATED_DAYS) return;
        out.add(p);
    }

    /** Adds {@code p}; when the same bill is already listed, fills in what the listed one lacks instead. */
    private static void addMerged(List<PendingBill> out, PendingBill p, LocalDate today) {
        for (int i = 0; i < out.size(); i++) {
            PendingBill o = out.get(i);
            if (!same(o, p)) continue;
            if ((o.billId.isEmpty() && !p.billId.isEmpty()) || (o.amount <= 0 && p.amount > 0) || (o.biller.isEmpty() && !p.biller.isEmpty())) {
                out.set(i, new PendingBill(o.type, o.biller.isEmpty() ? p.biller : o.biller, o.billId.isEmpty() ? p.billId : o.billId,
                        o.amount > 0 ? o.amount : p.amount, o.due != null ? o.due : p.due, o.source, o.recharge, o.auto, o.seenAt,
                        o.paidStore, o.paidKey));
            }
            return;
        }
        add(out, p, today);
    }

    /** The same bill reported twice: same type and either the same id, or the same amount near the same day, or the same day and biller. */
    static boolean same(PendingBill a, PendingBill b) {
        if (!a.type.equals(b.type) || a.auto != b.auto) return false;
        if (!a.billId.isEmpty() && a.billId.equals(b.billId)) return a.due == null || b.due == null || near(a.due, b.due, 12);
        if (a.due != null && b.due != null && a.amount > 0 && b.amount > 0 && Math.abs(a.amount - b.amount) < 1.5 && near(a.due, b.due, 5)) return true;
        return a.due != null && a.due.equals(b.due) && !a.biller.isEmpty() && a.biller.equalsIgnoreCase(b.biller);
    }

    private static boolean near(LocalDate a, LocalDate b, int days) {
        return Math.abs(ChronoUnit.DAYS.between(a, b)) <= days;
    }

    private static LocalDate day(long millis, ZoneId zone) {
        return Instant.ofEpochMilli(millis).atZone(zone).toLocalDate();
    }

    // ------------------------------------------------------------------------------------------ the sources

    static PendingBill fromBill(DueBill b, List<SmsInsights.Message> sms, ZoneId zone) {
        if (b == null || b.paid) return null;
        String body = bodyOf(b.sender, b.sentAt, sms);
        BillFields.Result f = body == null ? null : BillFields.parse(b.sender, body, day(b.sentAt, zone));
        String type = BillTypes.normalize(b.kind);
        if (BillTypes.OTHER.equals(type) && f != null) type = f.type;
        String biller = f != null && !f.biller.isEmpty() ? f.biller : display(b.name, type);
        String id = f == null ? "" : f.id;
        if (id.isEmpty() && BillTypes.MOBILE.equals(type) && body != null) id = BillFields.mobileNumber(body);
        return new PendingBill(type, biller, id, b.amount, b.due, PendingBill.Source.SMS, false, false, b.sentAt, "billdue", b.key());
    }

    static PendingBill fromCard(CardBill c) {
        String bank = c.bank.isEmpty() ? "" : (c.bank.length() <= 5 ? c.bank.toUpperCase(Locale.ROOT) : cap(c.bank)) + " ";
        String id = c.last4.isEmpty() ? "" : "XXXX" + c.last4;
        return new PendingBill(BillTypes.CARD, bank + "credit card", id, c.total, c.due, PendingBill.Source.CARD_SMS, false, false, c.sentAt,
                "expenses", c.key());
    }

    static PendingBill fromSubscription(Subscription s, LocalDate today) {
        if (s == null || s.next == null || s.next.isBefore(today) || s.next.isAfter(today.plusDays(AUTODEBIT_DAYS))) return null;
        String type = s.kind == Services.Kind.EMI ? BillTypes.LOAN : s.kind == Services.Kind.INSURANCE ? BillTypes.INSURANCE
                : s.kind == Services.Kind.RECHARGE ? BillTypes.MOBILE : BillTypes.OTHER;
        return new PendingBill(type, s.name, "", s.amount, s.next, PendingBill.Source.AUTODEBIT, false, true, 0, "billcards",
                "sub|" + s.key() + "|" + s.next);
    }

    /** An auto-debit that is the same charge as a bill already listed (billplan's rule). */
    private static boolean duplicateCharge(List<PendingBill> out, PendingBill s) {
        for (PendingBill o : out) {
            if (o.due == null || s.due == null || o.amount <= 0 || s.amount <= 0) continue;
            if (Math.abs(o.amount - s.amount) < 1.5 && near(o.due, s.due, 5)) return true;
        }
        return false;
    }

    /** The newest recharge notice per number / biller that no later recharge receipt answers. */
    static List<PendingBill> rechargeNotices(List<SmsInsights.Message> sms, List<Note> notes, ZoneId zone, LocalDate today) {
        List<SmsInsights.Message> all = new ArrayList<>(sms);
        for (Note n : notes) all.add(new SmsInsights.Message(n.sender, n.text, n.at));
        all.sort(Comparator.comparingLong((SmsInsights.Message m) -> m.at).reversed());
        List<PendingBill> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (SmsInsights.Message m : all) {
            if (m.body == null) continue;
            BillFields.Result r = BillFields.recharge(m.sender, m.body, day(m.at, zone));
            if (r == null) continue;
            String core = Billers.senderCore(m.sender);
            String slot = r.type + "|" + (r.id.isEmpty() ? core : r.id);
            if (!seen.add(slot)) continue; // an older notice of the same number
            if (receiptAfter(m, core, r.type, all)) continue;
            if (r.due.isBefore(today.minusDays(OVERDUE_DAYS))) continue;
            String biller = r.biller.isEmpty() ? display(core.toLowerCase(Locale.ROOT), r.type) : r.biller;
            out.add(new PendingBill(r.type, biller, r.id, r.amount, r.due, source(m, notes), true, false, m.at, "billcards",
                    "recharge|" + slot + "|" + r.due));
        }
        return out;
    }

    private static PendingBill.Source source(SmsInsights.Message m, List<Note> notes) {
        for (Note n : notes) if (n.at == m.at && n.text.equals(m.body)) return n.source;
        return PendingBill.Source.SMS;
    }

    private static boolean receiptAfter(SmsInsights.Message notice, String core, String type, List<SmsInsights.Message> all) {
        for (SmsInsights.Message m : all) {
            if (m.at <= notice.at || m.body == null) continue;
            if (!BillFields.isRechargeReceipt(m.body)) continue;
            if (Billers.senderCore(m.sender).equals(core)) return true;
            String t = BillFields.type(m.sender, m.body);
            if (t.equals(type) && BillFields.biller(m.sender, m.body).equals(BillFields.biller(notice.sender, notice.body))) return true;
        }
        return false;
    }

    /** Bills in saved mails and chats, newest message first per bill; a later receipt from the same sender cancels it. */
    static List<PendingBill> noteBills(List<Note> notes, ZoneId zone, LocalDate today) {
        List<Note> sorted = new ArrayList<>(notes);
        sorted.sort(Comparator.comparingLong((Note n) -> n.at).reversed());
        List<PendingBill> out = new ArrayList<>();
        for (Note n : sorted) {
            BillFields.Result f = BillFields.parse(n.sender, n.text, day(n.at, zone));
            if (f == null || BillFields.recharge(n.sender, n.text, day(n.at, zone)) != null) continue;
            if (receiptFor(n, f, sorted)) continue;
            String biller = f.biller.isEmpty() ? senderName(n.sender) : f.biller;
            PendingBill p = new PendingBill(f.type, biller, f.id, f.amount, f.due, n.source, false, false, n.at, "billcards",
                    "note|" + f.type + "|" + biller.toLowerCase(Locale.ROOT) + "|" + f.id + "|" + f.due);
            boolean dup = false;
            for (PendingBill o : out) if (same(o, p)) dup = true;
            if (!dup) out.add(p);
        }
        return out;
    }

    private static boolean receiptFor(Note bill, BillFields.Result f, List<Note> all) {
        for (Note n : all) {
            if (n.at <= bill.at || !n.sender.equals(bill.sender)) continue;
            if (BillFields.type(n.sender, n.text).equals(f.type) && BillFields.isReceipt(n.text)) return true;
        }
        return false;
    }

    private static String bodyOf(String sender, long at, List<SmsInsights.Message> sms) {
        for (SmsInsights.Message m : sms) if (m.at == at && m.body != null && eq(m.sender, sender)) return m.body;
        return null;
    }

    private static boolean eq(String a, String b) {
        return (a == null ? "" : a).equals(b == null ? "" : b);
    }

    private static String display(String name, String type) {
        if (name == null || name.isEmpty()) return "";
        if (name.equalsIgnoreCase(type)) return "";
        return name.length() <= 5 ? name.toUpperCase(Locale.ROOT) : cap(name);
    }

    private static String senderName(String sender) {
        if (sender == null) return "";
        String core = sender.replaceAll("(?i)<[^>]*>|@.*$", "").trim();
        if (core.matches("[+\\d\\s-]{6,}")) return "";
        return core.length() > 30 ? core.substring(0, 30) : core;
    }

    /** A pending bill matched against a later bank/UPI payment SMS ("looks paid", waiting for owner confirmation). */
    public static final class PaymentMatch {
        public final PendingBill bill;
        public final PaymentSms.Payment payment;

        public PaymentMatch(PendingBill bill, PaymentSms.Payment payment) {
            this.bill = bill;
            this.payment = payment;
        }
    }

    /**
     * Matches unpaid pending bills to later payment SMS by biller/card + amount tolerance (does NOT auto-mark paid;
     * callers offer "looks paid" and keep mark-paid owner-confirmed).
     */
    public static List<PaymentMatch> looksPaidMatches(List<PendingBill> bills, List<PaymentSms.Payment> payments, ZoneId zone) {
        List<PaymentMatch> out = new ArrayList<>();
        if (bills == null || payments == null || payments.isEmpty()) return out;
        ZoneId z = zone == null ? ZoneId.systemDefault() : zone;
        for (PendingBill b : bills) {
            if (b == null || b.auto || b.amount <= 0) continue;
            double tol = Math.max(5.0, b.amount * 0.02);
            PaymentSms.Payment best = null;
            for (PaymentSms.Payment p : payments) {
                if (p == null || Math.abs(p.amount - b.amount) > tol) continue;
                if (b.seenAt > 0 && p.at < b.seenAt) continue;
                LocalDate payDay = day(p.at, z);
                if (b.due != null && (payDay.isAfter(b.due.plusDays(7)) || payDay.isBefore(b.due.minusDays(30)))) continue;
                if (!matchesBillPayment(b, p)) continue;
                if (best == null || p.at > best.at) best = p;
            }
            if (best != null) out.add(new PaymentMatch(b, best));
        }
        return out;
    }

    private static boolean matchesBillPayment(PendingBill b, PaymentSms.Payment p) {
        String hay = p.haystack().toLowerCase(Locale.ROOT);
        String biller = b.biller.toLowerCase(Locale.ROOT).trim();
        if (!b.billId.isEmpty()) {
            String digits = b.billId.replaceAll("\\D", "");
            if (digits.length() >= 4 && hay.contains(digits.substring(digits.length() - 4))) return true;
        }
        if (BillTypes.CARD.equals(b.type)) {
            if (!(hay.contains("credit card") || hay.contains("card") || hay.contains("cc"))) return false;
            String bank = biller.replace("credit card", "").trim();
            return bank.isEmpty() || hay.contains(bank);
        }
        if (!biller.isEmpty() && hay.contains(biller)) return true;
        String typeCanon = Billers.canonical(b.type);
        if (!typeCanon.isEmpty() && !typeCanon.equals("bill") && hay.contains(typeCanon.toLowerCase(Locale.ROOT))) return true;
        String msgCanon = Billers.canonical(hay);
        return !msgCanon.isEmpty() && (!biller.isEmpty() && Billers.canonical(biller).equals(msgCanon) || msgCanon.equalsIgnoreCase(b.type));
    }

    private static String cap(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
