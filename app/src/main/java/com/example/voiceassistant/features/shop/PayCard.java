package com.example.voiceassistant.features.shop;

import java.util.Locale;

/**
 * A way to pay that the user has told Jarvis about. Only bank, type, network, card name and the last 4 digits are kept:
 * never a full number, expiry or CVV. Pure Java.
 */
public final class PayCard {
    public enum Type { CREDIT, DEBIT, UPI, WALLET }

    public final String bank;
    public final Type type;
    public final String network;
    public final String name;
    public final String last4;

    public PayCard(String bank, Type type, String network, String name, String last4) {
        this.bank = clean(bank);
        this.type = type == null ? Type.CREDIT : type;
        this.network = clean(network);
        this.name = clean(name);
        String d = last4 == null ? "" : last4.replaceAll("\\D", "");
        this.last4 = d.length() > 4 ? d.substring(d.length() - 4) : d;
    }

    private static String clean(String s) {
        return s == null ? "" : s.replaceAll("[|\n]", " ").trim();
    }

    public boolean isCard() {
        return type == Type.CREDIT || type == Type.DEBIT;
    }

    public String key() {
        return (bank + "|" + type + "|" + last4 + "|" + name).toLowerCase(Locale.ROOT);
    }

    /** "HDFC Millennia credit card ending 1 2 3 4" (digits spaced for speech when {@code spoken}). */
    public String label(boolean spoken, boolean tamil) {
        StringBuilder s = new StringBuilder(bank);
        if (!name.isEmpty()) s.append(' ').append(name);
        switch (type) {
            case CREDIT: s.append(tamil ? " கிரெடிட் கார்டு" : " credit card"); break;
            case DEBIT: s.append(tamil ? " டெபிட் கார்டு" : " debit card"); break;
            case UPI: s.append(" UPI"); break;
            default: s.append(tamil ? " வாலட்" : " wallet");
        }
        if (!last4.isEmpty()) {
            String d = last4;
            if (spoken) d = String.join(" ", d.split(""));
            s.append(tamil ? " முடிவு " : " ending ").append(d);
        }
        return s.toString().trim();
    }

    /** One line for the store; the fields never contain "|". */
    public String encode() {
        return bank + "|" + type + "|" + network + "|" + name + "|" + last4;
    }

    public static PayCard decode(String line) {
        if (line == null) return null;
        String[] p = line.split("\\|", -1);
        if (p.length != 5) return null;
        try {
            return new PayCard(p[0], Type.valueOf(p[1]), p[2], p[3], p[4]);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
