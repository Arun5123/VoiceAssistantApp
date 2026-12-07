package com.example.voiceassistant.features.shop;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The one numbered list shown and spoken after a compare: the ranked rows of every app, the same product across apps put
 * together with the cheapest first, then a few similar items and a few compatible accessories, each labelled as such.
 * The number a row carries is the number the user says ("add number 2 to the cart"). Pure Java.
 */
public final class Compare {
    private Compare() {}

    public static final int MAX_MAIN = 10;
    public static final int MAX_SIMILAR = 4;
    public static final int MAX_COMPATIBLE = 3;

    public static final class Row {
        public final int number;
        public final Offer offer;
        /** "" for the item asked for, "similar" or "compatible". */
        public final String label;
        /** True when the row is the same product as the row above it, in another app. */
        public final boolean sameAsAbove;

        Row(int number, Offer offer, String label, boolean sameAsAbove) {
            this.number = number;
            this.offer = offer;
            this.label = label;
            this.sameAsAbove = sameAsAbove;
        }

        /** The price that counts: after the bank offer when the row states one, else the price. */
        public double effective() {
            return Double.isNaN(offer.priceWithOffer) ? offer.price : Math.min(offer.price, offer.priceWithOffer);
        }
    }

    private static final Set<String> NOISE = new HashSet<>(java.util.Arrays.asList("ram", "with", "the", "and", "for", "of", "in", "by"));

    static Set<String> tokens(String title) {
        Set<String> out = new HashSet<>();
        String t = title.toLowerCase(Locale.ROOT).replace("'", "");
        t = t.replaceAll("\\s-\\s+locked with [a-z ]*prepaid", " ");
        for (String w : t.split("[^a-z0-9]+")) if (!w.isEmpty() && !NOISE.contains(w)) out.add(w);
        return out;
    }

    /** Same product in two different apps: one title's words are all inside the other's (and it has at least four of them). */
    public static boolean sameProduct(Offer a, Offer b) {
        if (a.platform == b.platform || a.isFood() || b.isFood()) return false;
        Set<String> x = tokens(a.title), y = tokens(b.title);
        Set<String> small = x.size() <= y.size() ? x : y, big = small == x ? y : x;
        return small.size() >= 4 && big.containsAll(small);
    }

    private static double effective(Offer o) {
        if (!o.hasPrice()) return Double.MAX_VALUE;
        return Double.isNaN(o.priceWithOffer) ? o.price : Math.min(o.price, o.priceWithOffer);
    }

    /** Builds the numbered list from a ranked result (rows already in the user's chosen order, unavailable rows already out). */
    public static List<Row> build(Ranker.Result r) {
        List<Row> out = new ArrayList<>();
        if (r == null) return out;
        List<Offer> exact = new ArrayList<>(), similar = new ArrayList<>();
        for (Offer o : r.rows) {
            if (r.food || o.relevance >= 0.9) exact.add(o);
            else similar.add(o);
        }
        // groups in rank order; a row joins the first earlier group it is the same product as (from another app)
        List<List<Offer>> groups = new ArrayList<>();
        for (Offer o : exact) {
            List<Offer> home = null;
            for (List<Offer> g : groups) {
                boolean taken = false;
                for (Offer m : g) if (m.platform == o.platform) taken = true;
                if (!taken && sameProduct(g.get(0), o)) {
                    home = g;
                    break;
                }
            }
            if (home == null) {
                home = new ArrayList<>();
                groups.add(home);
            }
            home.add(o);
        }
        int n = 0;
        for (List<Offer> g : groups) {
            if (n >= MAX_MAIN) break;
            List<Offer> sorted = new ArrayList<>(g);
            Collections.sort(sorted, (p, q) -> Double.compare(effective(p), effective(q)));
            for (int k = 0; k < sorted.size() && n < MAX_MAIN; k++) out.add(new Row(++n, sorted.get(k), "", k > 0));
        }
        int s = 0;
        for (Offer o : similar) {
            if (s++ >= MAX_SIMILAR) break;
            out.add(new Row(++n, o, "similar", false));
        }
        List<Offer> compat = new ArrayList<>();
        for (Offer o : r.dropped) if ("compatible".equals(o.relation) && !o.unavailable) compat.add(o);
        Collections.sort(compat, (p, q) -> Double.compare(effective(p), effective(q)));
        int c = 0;
        for (Offer o : compat) {
            if (c++ >= MAX_COMPATIBLE) break;
            out.add(new Row(++n, o, "compatible", false));
        }
        return out;
    }

    /** One short spoken line: "Number 2, Shopsy, POCO M7 5G, 12,999 rupees". */
    public static String sayRow(Row r, boolean ta) {
        Offer o = r.offer;
        String price = o.hasPrice() ? Money.say(o.price) : (ta ? "விலை தெரியவில்லை" : "no price shown");
        String tag = r.label.isEmpty() ? "" : (ta ? (r.label.equals("similar") ? " (ஒத்தது)" : " (பொருந்தும் துணைப்பொருள்)") : " (" + r.label + ")");
        return (ta ? "எண் " : "Number ") + r.number + ", " + o.platform.label + ", " + Ranker.shortTitle(o.title) + ", " + price + tag;
    }
}
