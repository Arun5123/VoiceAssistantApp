package com.example.voiceassistant.features.shop;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Flipkart's product page shows each bank and EMI offer as a two-part tile (captured 2026-11-16, POCO M7 5G page): the upper
 * part names the amount and the bank ("Best value for you, ₹750 off, Punjab National"; "₹3,945/m, (3 months), ICICI Bank"),
 * the lower part sits under it in the same column and names the card ("Credit Card", "Credit Card • ₹1,000 off",
 * "Credit Card • Cashback", "Debit Card"). Read line by line, the lower part alone looks like "₹1,000 off on any credit card",
 * which is wrong: this joins the two into one offer line ("₹1,000 off on ICICI Bank Credit Card EMI (3 months)") for
 * {@link BankOffer#parse}. The amounts are what Flipkart worked out for this price. Pure Java.
 */
public final class OfferTiles {
    private OfferTiles() {}

    private static final Pattern CARD_PART = Pattern.compile("(?i)^(credit|debit) card(?:\\s*•\\s*(.+))?$");
    private static final Pattern OFF = Pattern.compile("₹\\s?([0-9][0-9,]*)\\s*(off|cashback)", Pattern.CASE_INSENSITIVE);
    private static final Pattern EMI = Pattern.compile("₹\\s?[0-9][0-9,]*/m,?\\s*\\((\\d+) months?\\)", Pattern.CASE_INSENSITIVE);

    /** Offer lines joined from the page's tiles, in screen order. */
    public static List<String> lines(Node root) {
        List<String> out = new ArrayList<>();
        if (root == null) return out;
        List<Node> all = root.all();
        for (Node card : all) {
            Matcher cm = CARD_PART.matcher(card.label().trim());
            if (!cm.matches() || !card.clickable) continue;
            Node head = headAbove(all, card);
            if (head == null) continue;
            String h = head.label();
            String bank = bankOf(h);
            if (bank.isEmpty()) continue;
            String type = cap(cm.group(1)) + " Card";
            String tail = cm.group(2) == null ? "" : cm.group(2).trim();
            Matcher emi = EMI.matcher(h);
            Matcher off = OFF.matcher(tail);
            Matcher headOff = OFF.matcher(h);
            String line;
            if (emi.find()) {
                if (!off.find()) continue; // EMI without a discount saves nothing
                line = "₹" + off.group(1) + " off on " + bank + " " + type + " EMI (" + emi.group(1) + " months)";
            } else if (headOff.find()) {
                String kind = tail.toLowerCase(Locale.ROOT).contains("cashback") ? "cashback" : "off";
                line = "₹" + headOff.group(1) + " " + kind + " on " + bank + " " + type;
            } else {
                continue;
            }
            if (!out.contains(line)) out.add(line);
        }
        return out;
    }

    /** The clickable tile directly above {@code card} in the same column (its upper part). */
    private static Node headAbove(List<Node> all, Node card) {
        Node best = null;
        for (Node n : all) {
            if (n == card || !n.clickable || n.label().isEmpty()) continue;
            if (Math.abs(n.left - card.left) > 6 || n.top >= card.top || n.bottom < card.top - 4 || card.top - n.top > 220) continue;
            if (best == null || n.top > best.top) best = n;
        }
        return best;
    }

    /** The bank at the end of the upper part ("..., Punjab National" / "..., Apply, Flipkart Axis"), "" when none. */
    static String bankOf(String head) {
        String[] parts = head.split(",");
        String last = parts[parts.length - 1].trim();
        if (last.isEmpty() || last.matches("(?i).*(?:₹|emi|pay later|know more|apply).*") || last.matches("(?i)^flipkart$")) return "";
        return last;
    }

    private static String cap(String s) {
        return s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1).toLowerCase(Locale.ROOT);
    }
}
