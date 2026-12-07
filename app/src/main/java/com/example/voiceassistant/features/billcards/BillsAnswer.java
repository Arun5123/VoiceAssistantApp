package com.example.voiceassistant.features.billcards;

import com.example.voiceassistant.features.billdue.Billers;
import com.example.voiceassistant.features.billdue.DueBill;
import com.example.voiceassistant.features.money.Rupees;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The one spoken answer to every general bills question (bills merge, batch 17): "any pending bills", "any bills due", "my bills",
 * "what bills are due this week", "what do I need to pay this week", "bill due dates". It combines what billdue (bill SMS and their
 * due dates), expenses (card statements), subscriptions (auto-debits), recharge notices and the companion's saved bill mails found,
 * says how many, the total, the next {@link BillCardText#SPOKEN_MAX} with their dates and which bills look paid already. The pop-up
 * cards show all of them. Money and bill names are never spoken on a locked phone. Pure Java.
 */
public final class BillsAnswer {
    private BillsAnswer() {}

    /** Paid bills this many days back are mentioned when the question has no time. */
    static final int PAID_BACK_DAYS = 7;
    /** And this many ahead. */
    static final int PAID_AHEAD_DAYS = 31;

    /** The bills this question is about: those due in its period (plus overdue ones when the period starts today), any for ALL. */
    public static List<PendingBill> select(List<PendingBill> all, BillCardsIntent intent, LocalDate today) {
        List<PendingBill> out = new ArrayList<>();
        if (all == null) return out;
        LocalDate[] range = intent.range(today);
        for (PendingBill b : all) {
            if (intent.type == BillCardsIntent.Type.RECHARGE && !b.recharge) continue;
            if (!intent.only.isEmpty() && !intent.only.equals(b.type)) continue;
            if (range != null) {
                if (b.due == null) continue;
                boolean inside = !b.due.isBefore(range[0]) && !b.due.isAfter(range[1]);
                boolean overdue = b.due.isBefore(today) && !range[0].isAfter(today);
                if (!inside && !overdue) continue;
            }
            out.add(b);
        }
        return out;
    }

    /** "this week", "today or tomorrow"...; "" for ALL. */
    static String periodText(BillCardsIntent intent, boolean ta) {
        switch (intent.period) {
            case SOON: return ta ? "இன்றோ நாளையோ" : "today or tomorrow";
            case WEEK: return ta ? "இந்த வாரம்" : "this week";
            case NEXT_WEEK: return ta ? "அடுத்த வாரம்" : "next week";
            case TWO_WEEKS: return ta ? "அடுத்த இரண்டு வாரங்களில்" : "in the next two weeks";
            case MONTH: return ta ? "இந்த மாதம்" : "this month";
            case NEXT_MONTH: return ta ? "அடுத்த மாதம்" : "next month";
            case DAYS: return ta ? "அடுத்த " + intent.days + " நாட்களில்" : "in the next " + intent.days + " days";
            default: return "";
        }
    }

    /**
     * The spoken answer. {@code shown} is {@link #select}'s result, {@code all} every pending bill (for "the next one is..." when the
     * period has none), {@code paid} the bill SMS that look paid (may be null).
     */
    public static String compose(List<PendingBill> shown, List<PendingBill> all, List<DueBill> paid, BillCardsIntent intent,
                                 LocalDate today, boolean locked, boolean ta) {
        return compose(shown, all, paid, null, intent, today, locked, ta);
    }

    /** Overload that also mentions payment SMS matching an unpaid bill ("looks paid", waiting for confirmation). */
    public static String compose(List<PendingBill> shown, List<PendingBill> all, List<DueBill> paid,
                                 List<BillGather.PaymentMatch> looksPaid, BillCardsIntent intent,
                                 LocalDate today, boolean locked, boolean ta) {
        String when = periodText(intent, ta);
        boolean timed = !when.isEmpty();
        String paidNote = locked ? "" : paidNote(paid, intent, today, ta) + looksPaidNote(looksPaid, ta);
        if (shown == null || shown.isEmpty()) {
            String none = !timed
                    ? BillCardText.t(ta, "நிலுவையில் உள்ள பில் எதுவும் இல்லை.", "I don't see any pending bills.")
                    : BillCardText.t(ta, when + " கட்ட வேண்டிய பில் எதுவும் இல்லை.", "I don't see any bills due " + when + ".");
            PendingBill next = timed ? nextAfter(all, intent, today) : null;
            if (next != null) {
                none += locked
                        ? BillCardText.t(ta, " அடுத்த பில் " + BillCardText.dueText(next.due, true) + " அன்று.",
                        " The next one is due on " + BillCardText.dueText(next.due, false) + ".")
                        : BillCardText.t(ta, " அடுத்தது: " + BillCardText.spokenLine(next, today, false, true) + ".",
                        " The next one is " + BillCardText.spokenLine(next, today, false, false) + ".");
            }
            return none + paidNote;
        }
        int n = shown.size();
        String head;
        if (!timed) {
            head = BillCardText.t(ta, n + " பில் நிலுவையில் உள்ளது", n == 1 ? "You have 1 pending bill" : "You have " + n + " pending bills");
        } else {
            head = BillCardText.t(ta, when + " " + n + " பில் கட்ட வேண்டும்", "You have " + n + (n == 1 ? " bill" : " bills") + " due " + when);
        }
        if (locked) {
            return head + ". " + BillCardText.t(ta, "தொகையை பார்க்க போனை அன்லாக் செய்யுங்கள்.", "Unlock your phone to see the details.");
        }
        StringBuilder sb = new StringBuilder(head);
        double total = 0;
        int known = 0;
        for (PendingBill b : shown) {
            if (b.amount > 0) {
                total += b.amount;
                known++;
            }
        }
        if (n > 1 && known > 0) {
            String sum = Rupees.speak(total, ta);
            sb.append(known == n ? BillCardText.t(ta, ", மொத்தம் " + sum, ", " + sum + " in all")
                    : BillCardText.t(ta, ", குறைந்தது " + sum, ", at least " + sum + " in all"));
        }
        sb.append(". ");
        int spoken = Math.min(n, BillCardText.SPOKEN_MAX);
        for (int i = 0; i < spoken; i++) {
            String line = BillCardText.spokenLine(shown.get(i), today, false, ta);
            sb.append(i == 0 ? capitalize(line) : line).append(i < spoken - 1 ? "; " : ".");
        }
        if (n > spoken) {
            sb.append(' ').append(BillCardText.t(ta, "மீதி " + (n - spoken) + " கார்டுகளில் உள்ளன.", (n - spoken) + " more on the cards."));
        }
        return sb.toString() + paidNote;
    }

    /** The first bill due after the asked period (for "none this week; the next one is ..."). */
    static PendingBill nextAfter(List<PendingBill> all, BillCardsIntent intent, LocalDate today) {
        LocalDate[] range = intent.range(today);
        if (all == null || range == null) return null;
        for (PendingBill b : all) { // sorted by due date
            if (intent.type == BillCardsIntent.Type.RECHARGE && !b.recharge) continue;
            if (!intent.only.isEmpty() && !intent.only.equals(b.type)) continue;
            if (b.due != null && b.due.isAfter(range[1])) return b;
        }
        return null;
    }

    /** " Your electricity bill looks paid already." for bill SMS in the asked period that a payment SMS (or the owner) settled. */
    static String paidNote(List<DueBill> paid, BillCardsIntent intent, LocalDate today, boolean ta) {
        if (paid == null || paid.isEmpty() || intent.type == BillCardsIntent.Type.RECHARGE) return "";
        LocalDate[] range = intent.range(today);
        LocalDate from = range == null ? today.minusDays(PAID_BACK_DAYS) : range[0];
        LocalDate to = range == null ? today.plusDays(PAID_AHEAD_DAYS) : range[1];
        Set<String> names = new LinkedHashSet<>();
        for (DueBill b : paid) {
            if (b == null || !b.paid || b.due == null || b.due.isBefore(from) || b.due.isAfter(to)) continue;
            if (!intent.only.isEmpty() && !intent.only.equals(BillTypes.normalize(b.kind))) continue;
            String name = b.name == null ? "" : b.name.trim();
            if (name.isEmpty()) continue;
            names.add(ta ? Billers.tamilName(b.kind) : name);
            if (names.size() == 2) break;
        }
        if (names.isEmpty()) return "";
        List<String> list = new ArrayList<>(names);
        return ta ? " " + String.join(", ", list) + " பில் ஏற்கனவே கட்டப்பட்டது."
                : " Your " + String.join(" and ", list) + (list.size() == 1 ? " bill looks" : " bills look") + " paid already.";
    }

    static String looksPaidNote(List<BillGather.PaymentMatch> matches, boolean ta) {
        if (matches == null || matches.isEmpty()) return "";
        BillGather.PaymentMatch m = matches.get(0);
        String who = BillCardText.title(m.bill, ta);
        String amt = Rupees.speak(m.payment.amount, ta);
        return ta ? " " + who + " கட்டப்பட்டதாகத் தெரிகிறது (" + amt + " செலுத்திய SMS உள்ளது)."
                : " Your " + who + " bill looks paid (" + amt + " payment SMS found).";
    }

    private static String capitalize(String s) {
        return s == null || s.isEmpty() ? "" : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
