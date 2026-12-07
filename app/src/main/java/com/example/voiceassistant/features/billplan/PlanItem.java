package com.example.voiceassistant.features.billplan;

import java.time.LocalDate;

/** One thing to pay in the plan: a bill, a card statement or a recurring auto-debit. Pure Java. */
public final class PlanItem {
    public enum Source { BILL, CARD, RENEWAL }

    /** How to say it: "electricity bill", "HDFC credit card", "Netflix". */
    public final String name;
    public final String nameTa;
    /** 0 when the message doesn't say. */
    public final double amount;
    public final LocalDate due;
    public final boolean paid;
    public final Source source;
    /** Charged by itself (subscription, SIP, EMI mandate): needs balance in the account, not a payment. */
    public final boolean auto;
    /** What paying late costs: 3 interest and a late fee (card, loan), 2 disconnection or a lapsed policy, 1 a small fee, 0 nothing. */
    public final int risk;

    public PlanItem(String name, String nameTa, double amount, LocalDate due, boolean paid, Source source, boolean auto, int risk) {
        this.name = name;
        this.nameTa = nameTa;
        this.amount = amount;
        this.due = due;
        this.paid = paid;
        this.source = source;
        this.auto = auto;
        this.risk = risk;
    }

    String name(boolean ta) {
        return ta ? nameTa : name;
    }

    @Override
    public String toString() {
        return name + " " + amount + " " + due + (paid ? " paid" : "") + (auto ? " auto" : "") + " r" + risk;
    }
}
