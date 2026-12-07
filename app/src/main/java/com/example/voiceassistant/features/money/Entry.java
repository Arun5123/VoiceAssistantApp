package com.example.voiceassistant.features.money;

/** One recorded expense or income. Pure Java; stored as JSON by {@link MoneyStore}. */
public final class Entry {
    public final long id;
    public final double amount;
    public final boolean income;
    public final String category;
    /** What it was for ("lunch") or where income came from ("from ravi"); may be empty. */
    public final String note;
    public final long at;

    public Entry(long id, double amount, boolean income, String category, String note, long at) {
        this.id = id;
        this.amount = amount;
        this.income = income;
        this.category = category == null ? Categories.OTHER : category;
        this.note = note == null ? "" : note;
        this.at = at;
    }
}
