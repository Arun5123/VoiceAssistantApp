package com.example.voiceassistant.features.shop;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The user's cards and payment apps, as a list with add / remove / find. Pure Java; the store keeps {@link #encode()}. */
public final class CardBook {
    private final List<PayCard> cards = new ArrayList<>();

    public List<PayCard> all() {
        return cards;
    }

    /** Adds the card, replacing one with the same bank, type and last 4. Returns true when it was new. */
    public boolean add(PayCard c) {
        for (int i = 0; i < cards.size(); i++) {
            PayCard e = cards.get(i);
            if (e.bank.equalsIgnoreCase(c.bank) && e.type == c.type && e.last4.equals(c.last4)
                    && (c.last4.length() > 0 || e.name.equalsIgnoreCase(c.name))) {
                cards.set(i, new PayCard(c.bank, c.type, c.network.isEmpty() ? e.network : c.network, c.name.isEmpty() ? e.name : c.name, c.last4));
                return false;
            }
        }
        cards.add(c);
        return true;
    }

    /** Removes every card matching the bank, type (null = any) and last 4 (empty = any); returns what was removed. */
    public List<PayCard> remove(String bank, PayCard.Type type, String last4) {
        List<PayCard> gone = new ArrayList<>();
        for (int i = cards.size() - 1; i >= 0; i--) {
            PayCard c = cards.get(i);
            if (!bank.isEmpty() && !sameBank(c.bank, bank)) continue;
            if (type != null && c.type != type) continue;
            if (!last4.isEmpty() && !c.last4.equals(last4)) continue;
            gone.add(0, cards.remove(i));
        }
        return gone;
    }

    public static boolean sameBank(String a, String b) {
        String x = norm(a), y = norm(b);
        return !x.isEmpty() && x.equals(y);
    }

    /** "State Bank of India", "SBI Card", "sbi" all become "sbi". */
    static String norm(String s) {
        String t = s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", "").trim();
        if (t.startsWith("state bank") || t.startsWith("sbi")) return "sbi";
        if (t.startsWith("hdfc")) return "hdfc";
        if (t.startsWith("icici")) return "icici";
        if (t.startsWith("axis")) return "axis";
        if (t.startsWith("kotak")) return "kotak";
        if (t.startsWith("punjab national") || t.equals("pnb")) return "pnb";
        if (t.startsWith("bank of baroda") || t.equals("bob") || t.equals("baroda")) return "bob";
        if (t.startsWith("yes bank") || t.equals("yes")) return "yes";
        if (t.startsWith("indusind")) return "indusind";
        if (t.startsWith("idfc")) return "idfc";
        if (t.startsWith("amex") || t.startsWith("american express")) return "amex";
        if (t.startsWith("google pay") || t.equals("gpay") || t.equals("g pay")) return "gpay";
        if (t.startsWith("phonepe") || t.startsWith("phone pe")) return "phonepe";
        if (t.startsWith("paytm")) return "paytm";
        if (t.startsWith("cred")) return "cred";
        if (t.startsWith("amazon pay")) return "amazonpay";
        if (t.startsWith("payzapp")) return "payzapp";
        return t.replace(" bank", "").replace(" ", "");
    }

    public String encode() {
        StringBuilder s = new StringBuilder();
        for (PayCard c : cards) s.append(c.encode()).append('\n');
        return s.toString();
    }

    public static CardBook decode(String text) {
        CardBook b = new CardBook();
        if (text == null) return b;
        for (String line : text.split("\n")) {
            PayCard c = PayCard.decode(line);
            if (c != null) b.cards.add(c);
        }
        return b;
    }
}
