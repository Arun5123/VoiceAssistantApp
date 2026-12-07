package com.example.voiceassistant.features.subscriptions;

import java.time.LocalDate;
import java.util.Locale;

/** One recurring charge found in the bank messages, with its predicted next renewal. Pure Java. */
public final class Subscription {
    public enum Cadence {
        WEEKLY(7), MONTHLY(30.44), QUARTERLY(91.31), YEARLY(365.25);

        final double days;

        Cadence(double days) {
            this.days = days;
        }
    }

    /** "Netflix", "Gym", or the payee as the bank wrote it ("Ramesh Newspaper"). */
    public final String name;
    public final Services.Kind kind;
    /** The latest charge. */
    public final double amount;
    public final Cadence cadence;
    /** Recharge plans run in days (28, 84): the plan length, else 0 (calendar months / years). */
    public final int planDays;
    public final LocalDate last;
    public final LocalDate next;
    /** How many matching charges were seen. */
    public final int count;
    /** Only one charge seen: the cadence is a guess from the service's usual plan. */
    public final boolean guessed;

    public Subscription(String name, Services.Kind kind, double amount, Cadence cadence, int planDays,
                        LocalDate last, LocalDate next, int count, boolean guessed) {
        this.name = name;
        this.kind = kind;
        this.amount = amount;
        this.cadence = cadence;
        this.planDays = planDays;
        this.last = last;
        this.next = next;
        this.count = count;
        this.guessed = guessed;
    }

    /** About what it costs a month. */
    public double perMonth() {
        double days = planDays > 0 ? planDays : cadence.days;
        return amount * Cadence.MONTHLY.days / days;
    }

    /** SIPs, EMIs and insurance premiums are reported apart from subscriptions. */
    public boolean isSubscriptionLike() {
        return kind == Services.Kind.SUBSCRIPTION || kind == Services.Kind.RECHARGE;
    }

    /** Stable id for "stop tracking" and "alerted already": "netflix". */
    public String key() {
        return key(name);
    }

    public static String key(String name) {
        return name == null ? "" : name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }

    @Override
    public String toString() {
        return name + " " + amount + " " + cadence + (planDays > 0 ? "(" + planDays + "d)" : "") + " last " + last
                + " next " + next + " x" + count + (guessed ? " guessed" : "");
    }
}
