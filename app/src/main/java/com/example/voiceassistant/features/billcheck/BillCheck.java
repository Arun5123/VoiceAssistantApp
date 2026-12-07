package com.example.voiceassistant.features.billcheck;

import com.example.voiceassistant.features.money.Rupees;
import com.example.voiceassistant.features.subscriptions.Dates;
import com.example.voiceassistant.features.subscriptions.PaymentSms;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Answers "did I pay the EB bill?" from the payments in the SMS: yes with the date and amount, or
 * "I couldn't find a payment this month. The last one was 1,240 rupees on 4 October", plus the
 * new bill's due date when a bill SMS says so. The billing period is the calendar month; for a
 * bill paid every two months (Tamil Nadu's EB bill) the last two months; for insurance the year.
 * When a bill SMS exists, a payment after it is what counts. Pure Java.
 */
public final class BillCheck {
    private BillCheck() {}

    /** The latest bill from a bill / statement SMS, when there is one. */
    public static final class Due {
        public final double amount;
        /** Null when the message gave no date. */
        public final LocalDate due;
        public final long sentAt;
        /** A receipt SMS after it says it's paid (or the user said so). */
        public final boolean paid;

        public Due(double amount, LocalDate due, long sentAt, boolean paid) {
            this.amount = amount;
            this.due = due;
            this.sentAt = sentAt;
            this.paid = paid;
        }
    }

    /** What to say, and whether to ask who the rent goes to. */
    public static final class Answer {
        public final String text;
        public final boolean askPayee;
        public final boolean paid;

        Answer(String text, boolean askPayee, boolean paid) {
            this.text = text;
            this.askPayee = askPayee;
            this.paid = paid;
        }
    }

    /** Months of SMS read for "the last one was...". */
    public static final int HISTORY_DAYS = 130;

    /** Payments for this bill, newest first; {@code payee} (rent to a person) counts as well. */
    public static List<PaymentSms.Payment> matching(String kind, Collection<PaymentSms.Payment> payments, String payee) {
        List<PaymentSms.Payment> out = new ArrayList<>();
        String who = payee == null ? "" : payee.trim().toLowerCase(Locale.ROOT);
        for (PaymentSms.Payment p : payments) {
            if (BillKinds.pays(kind, p.haystack()) || (!who.isEmpty() && toPayee(p, who))) out.add(p);
        }
        out.sort(Comparator.comparingLong((PaymentSms.Payment p) -> p.at).reversed());
        return out;
    }

    /** "Kumar" matches a payment to "KUMAR S" or "kumar.s@okaxis". */
    static boolean toPayee(PaymentSms.Payment p, String who) {
        String name = p.payee.toLowerCase(Locale.ROOT);
        for (String w : who.split("\\s+")) {
            if (w.length() < 3) continue;
            if (name.matches(".*\\b" + java.util.regex.Pattern.quote(w) + "\\b.*")) return true;
            if (p.text.matches("(?s).*\\b(?:to|trf to|vpa)\\s+" + java.util.regex.Pattern.quote(w) + "[a-z0-9._ -]{0,20}.*")) return true;
        }
        return false;
    }

    /** The first day of the period a payment must fall in. */
    static LocalDate periodStart(String kind, List<LocalDate> paidDays, LocalDate today) {
        if (BillKinds.INSURANCE.equals(kind)) return today.minusYears(1).plusDays(1);
        if (bimonthly(paidDays)) return today.minusMonths(2).plusDays(1);
        return today.withDayOfMonth(1);
    }

    /** Paid every two months: the last two payments were 45 to 75 days apart. */
    static boolean bimonthly(List<LocalDate> newestFirst) {
        if (newestFirst.size() < 2) return false;
        long gap = ChronoUnit.DAYS.between(newestFirst.get(1), newestFirst.get(0));
        return gap >= 45 && gap <= 75;
    }

    public static Answer answer(String kind, Collection<PaymentSms.Payment> payments, String payee, Due due,
                                LocalDate today, ZoneId zone, boolean ta) {
        List<PaymentSms.Payment> found = matching(kind, payments, payee);
        List<LocalDate> days = new ArrayList<>();
        for (PaymentSms.Payment p : found) days.add(day(p, zone));
        String label = BillKinds.label(kind, ta);
        LocalDate start = periodStart(kind, days, today);
        List<PaymentSms.Payment> inPeriod = new ArrayList<>();
        if (due != null && !due.paid) {
            // A bill SMS came: only a payment after it pays it.
            for (PaymentSms.Payment p : found) if (p.at >= due.sentAt) inPeriod.add(p);
        } else {
            for (int i = 0; i < found.size(); i++) if (!days.get(i).isBefore(start)) inPeriod.add(found.get(i));
        }
        if (!inPeriod.isEmpty()) {
            return new Answer(yes(label, inPeriod, today, zone, ta), false, true);
        }
        if (due != null && due.paid) {
            return new Answer(ta ? "ஆம், " + label + " கட்டியதாக பில் அனுப்பியவரிடமிருந்து மெசேஜ் வந்துள்ளது."
                    : "Yes, your " + label + " looks paid: there's a payment confirmation from the biller.", false, true);
        }
        StringBuilder sb = new StringBuilder();
        String period = periodWords(kind, days, ta);
        if (!found.isEmpty()) {
            PaymentSms.Payment last = found.get(0);
            sb.append(ta ? period + " " + label + " கட்டியதாக மெசேஜ் இல்லை. கடைசியாக " + Dates.day(day(last, zone), today, true)
                    + " அன்று " + money(last.amount, true) + " கட்டினீர்கள்."
                    : "I couldn't find " + (label.matches("(?i)[aeiou].*") ? "an " : "a ") + label + " payment " + period + ". The last one was " + money(last.amount, false)
                    + " on " + Dates.day(day(last, zone), today, false) + ".");
        } else {
            sb.append(ta ? "கடந்த நான்கு மாத மெசேஜ்களில் " + label + " கட்டியதாக எதுவும் இல்லை."
                    : "I couldn't find any " + label + " payment in your messages from the last four months.");
        }
        sb.append(dueLine(label, due, today, ta));
        boolean askPayee = BillKinds.RENT.equals(kind) && found.isEmpty() && (payee == null || payee.trim().isEmpty());
        if (found.isEmpty() && !askPayee) {
            sb.append(ta ? " பணமாகவோ SMS அனுப்பாத ஆப் மூலமோ கட்டியிருந்தால் எனக்குத் தெரியாது."
                    : " If you paid in cash or through an app that doesn't send an SMS, I wouldn't see it.");
        }
        return new Answer(sb.toString(), askPayee, false);
    }

    private static String yes(String label, List<PaymentSms.Payment> paid, LocalDate today, ZoneId zone, boolean ta) {
        List<String> parts = new ArrayList<>();
        // Oldest first reads naturally: "1,240 on 4 November and 300 on 6 November".
        for (int i = Math.min(paid.size(), 3) - 1; i >= 0; i--) {
            PaymentSms.Payment p = paid.get(i);
            parts.add(ta ? Dates.day(day(p, zone), today, true) + " அன்று " + money(p.amount, true)
                    : money(p.amount, false) + " on " + Dates.day(day(p, zone), today, false));
        }
        String joined = parts.size() == 1 ? parts.get(0)
                : String.join(", ", parts.subList(0, parts.size() - 1)) + (ta ? " மற்றும் " : " and ") + parts.get(parts.size() - 1);
        return ta ? "ஆம், " + label + " கட்டிவிட்டீர்கள்: " + joined + "."
                : "Yes, you paid your " + label + ": " + joined + ".";
    }

    private static String dueLine(String label, Due due, LocalDate today, boolean ta) {
        if (due == null || due.paid) return "";
        String amount = due.amount > 0 ? money(due.amount, ta) : "";
        if (due.due == null) {
            return ta ? " புதிய பில் " + amount + " வந்துள்ளது." : " A new bill" + (amount.isEmpty() ? "" : " of " + amount) + " has come in.";
        }
        if (due.due.isBefore(today)) {
            return ta ? " புதிய பில் " + amount + " " + Dates.day(due.due, today, true) + " அன்றே கட்ட வேண்டியது; உடனே கட்டுங்கள்."
                    : " The new bill" + (amount.isEmpty() ? "" : " of " + amount) + " was due on " + Dates.day(due.due, today, false)
                    + ", so it's worth paying it now.";
        }
        return ta ? " புதிய பில் " + amount + " " + Dates.when(due.due, today, true) + " கட்ட வேண்டும்."
                : " The new bill" + (amount.isEmpty() ? "" : " of " + amount) + " is due " + Dates.when(due.due, today, false) + ".";
    }

    private static String periodWords(String kind, List<LocalDate> days, boolean ta) {
        if (BillKinds.INSURANCE.equals(kind)) return ta ? "இந்த வருடம்" : "in the last year";
        if (bimonthly(days)) return ta ? "கடந்த இரண்டு மாதங்களில்" : "in the last two months";
        return ta ? "இந்த மாதம்" : "this month";
    }

    static LocalDate day(PaymentSms.Payment p, ZoneId zone) {
        return Instant.ofEpochMilli(p.at).atZone(zone).toLocalDate();
    }

    static String money(double amount, boolean ta) {
        return Rupees.speak(amount, ta);
    }
}
