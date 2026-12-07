package com.example.voiceassistant.features.expenses;

/** One money movement that counts as spending: a debit, or a refund (which takes spending back down). Pure Java. */
public final class Txn {
    /** A payment out of the user's account or card, or money coming back for an earlier purchase. */
    public enum Kind { DEBIT, REFUND }

    public final Kind kind;
    public final double amount;
    /** Who was paid ("Swiggy", "Ravi Kumar", "ATM"), "" when the message doesn't say. */
    public final String merchant;
    /** One of {@link SpendCategories}. */
    public final String category;
    /** "HDFC", "ICICI"... or "" when unknown. */
    public final String bank;
    public final long at;

    public Txn(Kind kind, double amount, String merchant, String category, String bank, long at) {
        this.kind = kind;
        this.amount = amount;
        this.merchant = merchant == null ? "" : merchant;
        this.category = category == null ? SpendCategories.OTHER : category;
        this.bank = bank == null ? "" : bank;
        this.at = at;
    }

    /** The amount as it counts towards spending: refunds are negative. */
    public double signed() {
        return kind == Kind.REFUND ? -amount : amount;
    }

    public boolean isDebit() {
        return kind == Kind.DEBIT;
    }

    @Override
    public String toString() {
        return kind + " " + amount + " " + merchant + " [" + category + "]" + (bank.isEmpty() ? "" : " " + bank);
    }
}
