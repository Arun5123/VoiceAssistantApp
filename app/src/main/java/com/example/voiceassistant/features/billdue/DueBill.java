package com.example.voiceassistant.features.billdue;

import java.time.LocalDate;

/** One bill found in the SMS inbox: what it is for, how much, when it's due, and whether it looks paid. */
public final class DueBill {
    /** "electricity", "credit card"... or the sender ("hdfcbk") when the type isn't known. */
    public final String kind;
    /** How to say it: "electricity", "credit card", "Hdfcbk". */
    public final String name;
    public final double amount;   // 0 when the message doesn't say
    public final LocalDate due;   // null when the message has no date
    public final long sentAt;
    public final String sender;
    /** A later SMS says it was paid (or the user told Jarvis so). */
    public final boolean paid;

    public DueBill(String kind, String name, double amount, LocalDate due, long sentAt, String sender, boolean paid) {
        this.kind = kind;
        this.name = name;
        this.amount = amount;
        this.due = due;
        this.sentAt = sentAt;
        this.sender = sender;
        this.paid = paid;
    }

    DueBill asPaid() {
        return new DueBill(kind, name, amount, due, sentAt, sender, true);
    }

    /** Stable id of this bill for "alerted once" and "the user said it's paid": "electricity|2026-11-05". */
    public String key() {
        return kind + "|" + (due == null ? "?" : due.toString());
    }

    @Override
    public String toString() {
        return key() + (amount > 0 ? " Rs" + amount : "") + (paid ? " paid" : "");
    }
}
