package com.example.voiceassistant.features.ledger;

import java.util.Locale;

/**
 * Which account or card a message is about: bank (or wallet) plus the LAST 4 digits only, never more.
 * Pure Java.
 */
public final class Account {
    /** CARD: a card whose message never says credit or debit; it is never applied to a bank account. */
    public enum Type { BANK, CREDIT_CARD, DEBIT_CARD, CARD, WALLET }

    public final Type type;
    /** "HDFC", "SBI", "Paytm"... or "" when the message names no bank. */
    public final String bank;
    /** The last 4 digits (3 when the bank prints only 3), "" when the message prints none. */
    public final String last4;

    public Account(Type type, String bank, String last4) {
        this.type = type == null ? Type.BANK : type;
        this.bank = bank == null ? "" : bank;
        this.last4 = tail(last4);
    }

    /** Keeps only the last 4 digits of whatever is given. */
    static String tail(String digits) {
        if (digits == null) return "";
        String d = digits.replaceAll("\\D", "");
        return d.length() > 4 ? d.substring(d.length() - 4) : d;
    }

    public String key() {
        return type.name() + "|" + bank + "|" + last4;
    }

    public static Account fromKey(String key) {
        if (key == null) return null;
        String[] p = key.split("\\|", -1);
        if (p.length != 3) return null;
        try {
            return new Account(Type.valueOf(p[0]), p[1], p[2]);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public boolean isCard() {
        return type == Type.CREDIT_CARD || type == Type.DEBIT_CARD || type == Type.CARD;
    }

    /** True for accounts whose balance is real money the user holds (bank account, debit card, wallet). */
    public boolean holdsMoney() {
        return type == Type.BANK || type == Type.DEBIT_CARD || type == Type.WALLET;
    }

    /** "HDFC 1234", "HDFC credit card 1234", "Paytm wallet", "bank account". Spoken and shown. */
    public String label() {
        String b = bank.isEmpty() ? "" : bank + " ";
        switch (type) {
            case WALLET:
                return (bank.isEmpty() ? "wallet" : bank + " wallet");
            case CREDIT_CARD:
                return b + "credit card" + (last4.isEmpty() ? "" : " " + last4);
            case DEBIT_CARD:
                return b + "debit card" + (last4.isEmpty() ? "" : " " + last4);
            case CARD:
                return b + "card" + (last4.isEmpty() ? "" : " " + last4);
            default:
                if (bank.isEmpty() && last4.isEmpty()) return "bank account";
                return (b + last4).trim() + (last4.isEmpty() ? " account" : "");
        }
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Account && ((Account) o).key().equals(key());
    }

    @Override
    public int hashCode() {
        return key().hashCode();
    }

    @Override
    public String toString() {
        return label().toLowerCase(Locale.ROOT);
    }
}
