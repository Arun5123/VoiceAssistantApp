package com.example.voiceassistant.features.expenses;

import java.time.LocalDate;

/** A credit card bill from a statement or due-reminder SMS. Pure Java. */
public final class CardBill {
    /** "HDFC", "ICICI"... or the sender id when the bank isn't named. */
    public final String bank;
    /** "4321", or "" when the message doesn't say. */
    public final String last4;
    /** Total amount due; 0 when not stated. */
    public final double total;
    /** Minimum amount due; 0 when not stated. */
    public final double minimum;
    /** Null when the message has no date. */
    public final LocalDate due;
    public final long sentAt;
    /** A later SMS says it was paid, or the user said so. */
    public final boolean paid;

    public CardBill(String bank, String last4, double total, double minimum, LocalDate due, long sentAt, boolean paid) {
        this.bank = bank == null ? "" : bank;
        this.last4 = last4 == null ? "" : last4;
        this.total = total;
        this.minimum = minimum;
        this.due = due;
        this.sentAt = sentAt;
        this.paid = paid;
    }

    CardBill asPaid() {
        return new CardBill(bank, last4, total, minimum, due, sentAt, true);
    }

    /** Which card: "hdfc|4321". */
    public String card() {
        return bank.toLowerCase(java.util.Locale.ROOT) + "|" + last4;
    }

    /** Stable id of this month's bill: "hdfc|4321|2026-11-13". */
    public String key() {
        return card() + "|" + (due == null ? "?" : due.toString());
    }

    @Override
    public String toString() {
        return key() + " total " + total + " min " + minimum + (paid ? " paid" : "");
    }
}
