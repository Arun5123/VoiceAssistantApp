package com.example.voiceassistant.features.shop;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Relevance, ranking and the one-sentence explanation of the pick. Relevance comes first (a phone case is not the phone,
 * a "Poco M8 Pro" is not a "Poco M8"), then price, rating weighted by how many people rated, and delivery speed.
 * Sponsored rows get no boost. Pure Java.
 */
public final class Ranker {
    private Ranker() {}

    public enum Sort { BEST, PRICE, RATING, FAST }

    public static final class Result {
        public final String query;
        public final boolean food;
        /** Relevant rows in the chosen order. */
        public final List<Offer> rows = new ArrayList<>();
        /** Rows dropped as accessories or unrelated, kept for "why". */
        public final List<Offer> dropped = new ArrayList<>();
        /** True when some row matches every word of the query without being another model. */
        public boolean exactFound;
        /** Rows the app marks as not deliverable / unavailable: never offered for the cart. */
        public final List<Offer> unavailable = new ArrayList<>();
        public Sort sort = Sort.BEST;

        Result(String query, boolean food) {
            this.query = query;
            this.food = food;
        }

        public Offer pick() {
            return rows.isEmpty() ? null : rows.get(0);
        }
    }

    private static final Set<String> STOP = new HashSet<>(Arrays.asList("a", "an", "the", "for", "of", "buy", "purchase", "order", "price", "prices", "cheapest",
            "cheap", "best", "new", "online", "near", "me", "from", "on", "in", "my", "some", "to", "i", "want", "need", "get", "find", "search", "compare",
            "with", "and", "please", "one", "good", "all", "any"));
    /** Category words people say that titles often leave out ("poco m8 phone"): not required to match. */
    private static final Set<String> SOFT = new HashSet<>(Arrays.asList("phone", "phones", "mobile", "mobiles", "smartphone", "smartphones", "laptop", "tv", "television", "watch", "product", "item"));
    private static final Set<String> MODEL_WORDS = new HashSet<>(Arrays.asList("pro", "plus", "ultra", "max", "lite", "mini", "power", "fe", "neo", "prime",
            "edge", "turbo", "gt", "se", "air", "fold", "flip", "note"));
    private static final Set<String> ACCESSORY = new HashSet<>(Arrays.asList("case", "cases", "cover", "covers", "glass", "protector", "charger", "cable", "strap", "skin",
            "tempered", "guard", "stand", "holder", "adapter", "pouch", "sleeve", "film", "bumper", "screen", "earphone", "earphones", "sticker", "lens"));
    private static final Set<String> GROCERY_OTHER = new HashSet<>(Arrays.asList("chocolate", "chips", "biscuit", "biscuits", "cookies", "cake", "shampoo", "soap",
            "wafer", "namkeen", "icecream", "candy", "lays", "kurkure"));

    /** The words that matter in a spoken query, lower-case. */
    public static List<String> words(String query) {
        List<String> out = new ArrayList<>();
        if (query == null) return out;
        for (String w : query.toLowerCase(Locale.ROOT).replace("'", "").split("[^a-z0-9]+")) if (!w.isEmpty() && !STOP.contains(w)) out.add(w);
        return out;
    }

    private static String lastHard(List<String> q) {
        for (int i = q.size() - 1; i >= 0; i--) if (!SOFT.contains(q.get(i))) return q.get(i);
        return q.get(q.size() - 1);
    }

    private static String stem(String w) {
        if (w.length() > 4 && w.endsWith("ies")) return w.substring(0, w.length() - 3) + "y";
        if (w.length() > 3 && w.endsWith("s") && !w.endsWith("ss")) return w.substring(0, w.length() - 1);
        return w;
    }

    private static final String[][] SAME = {
            {"agarbatti", "agarbathi", "agarbathy", "incense", "dhoop", "agarbattis"},
            {"phone", "mobile", "smartphone"},
            {"tv", "television"},
            {"laptop", "notebook"},
            {"earbuds", "buds", "earphones", "airpods"},
            {"curd", "yogurt", "yoghurt", "dahi"},
            {"coriander", "dhania"},
            {"rice", "arisi"},
    };

    private static boolean same(String a, String b) {
        if (a.equals(b)) return true;
        for (String[] g : SAME) {
            boolean ha = false, hb = false;
            for (String x : g) {
                if (x.equals(a)) ha = true;
                if (x.equals(b)) hb = true;
            }
            if (ha && hb) return true;
        }
        return false;
    }

    /** Whether {@code word} (a query word) appears in the title tokens, allowing "m 8" for "m8" and plurals. */
    private static boolean present(String word, List<String> titleTokens) {
        String w = stem(word);
        for (int i = 0; i < titleTokens.size(); i++) {
            String t = stem(titleTokens.get(i));
            if (same(w, t)) return true;
            if (i + 1 < titleTokens.size() && (t + titleTokens.get(i + 1)).equals(w)) return true;
            if (w.length() >= 5 && t.length() >= 5 && (t.startsWith(w) || w.startsWith(t))) return true;
        }
        return false;
    }

    private static List<String> tokens(String title) {
        List<String> out = new ArrayList<>();
        for (String w : title.toLowerCase(Locale.ROOT).replace("'", "").split("[^a-z0-9]+")) if (!w.isEmpty()) out.add(w);
        return out;
    }

    /** The model word ("pro", "plus") that makes a title another model than the query's, or null. Only for model-number queries. */
    private static String variantWord(List<String> q, List<String> t, Set<String> qset) {
        boolean modelQuery = false;
        for (String w : q) if (w.matches(".*\\d.*")) modelQuery = true;
        if (!modelQuery) return null;
        for (String w : t) {
            if (MODEL_WORDS.contains(w) && !qset.contains(w) && t.indexOf(w) > 0 && present(lastHard(q), t.subList(0, t.indexOf(w)))) return w;
        }
        return null;
    }

    /** Fills {@link Offer#relevance} and {@link Offer#relevanceNote} for a product row. */
    static void score(Offer o, List<String> q, boolean grocery) {
        List<String> t = tokens(o.title + " " + o.size);
        if (q.isEmpty()) {
            o.relevance = 1;
            return;
        }
        int hit = 0, hard = 0;
        for (String w : q) {
            if (SOFT.contains(w)) continue;
            hard++;
            if (present(w, t)) hit++;
        }
        double cov = hard == 0 ? 1 : hit / (double) hard;
        double r = cov;
        o.relation = "";
        Set<String> qset = new HashSet<>();
        for (String w : q) qset.add(stem(w));
        if (cov > 0) {
            for (String w : t) {
                if (ACCESSORY.contains(w) && !qset.contains(stem(w))) {
                    r = Math.min(r, 0.2);
                    o.relevanceNote = "an accessory, not the thing itself";
                    // An accessory that names the very model asked for fits it; one for "M7 Pro" does not fit an "M7".
                    if (cov >= 0.99 && !grocery && variantWord(q, t, qset) == null) o.relation = "compatible";
                    break;
                }
                if (grocery && GROCERY_OTHER.contains(w) && !qset.contains(stem(w))) {
                    r = Math.min(r, 0.3);
                    o.relevanceNote = "a different product";
                    break;
                }
            }
            if (r >= 0.99 && !grocery) {
                String w = variantWord(q, t, qset);
                if (w != null) {
                    r = 0.6;
                    o.relevanceNote = "a different model (" + w + ")";
                }
            }
        }
        o.relevance = r;
        if (o.relation.isEmpty() && !grocery && r >= 0.5 && r < 0.9) o.relation = "similar";
    }

    // ------------------------------------------------------------------ ranking

    public static Result rank(String query, List<Offer> offers, Sort sort) {
        boolean anyFood = false;
        for (Offer o : offers) if (o.isFood()) anyFood = true;
        final boolean food = anyFood;
        Result res = new Result(query, food);
        res.sort = sort == null ? Sort.BEST : sort;
        boolean grocery = !offers.isEmpty() && offers.get(0).platform.kind == Platform.Kind.GROCERY;
        List<String> q = words(query);
        List<Offer> keep = new ArrayList<>();
        for (Offer o : offers) {
            if (food) {
                o.relevance = 1;
                keep.add(o);
                continue;
            }
            score(o, q, o.platform.kind == Platform.Kind.GROCERY);
            if (o.unavailable) {
                res.unavailable.add(o);
                continue;
            }
            if (o.relevance >= (o.platform.kind == Platform.Kind.GROCERY ? 0.9 : 0.5)) keep.add(o);
            else res.dropped.add(o);
            if (o.relevance >= 0.9) res.exactFound = true;
        }
        if (food) res.exactFound = !keep.isEmpty();
        // Keep the first screen position as a tie breaker (the app's own ordering).
        final List<Offer> order = new ArrayList<>(keep);
        double minPrice = Double.MAX_VALUE;
        for (Offer o : keep) if (o.hasPrice() && o.relevance >= 0.9) minPrice = Math.min(minPrice, o.price);
        if (minPrice == Double.MAX_VALUE) for (Offer o : keep) if (o.hasPrice()) minPrice = Math.min(minPrice, o.price);
        final double lowest = minPrice;
        Comparator<Offer> cmp;
        switch (res.sort) {
            case PRICE:
                cmp = Comparator.<Offer>comparingInt(o -> o.relevance >= 0.9 ? 0 : 1).thenComparingDouble(o -> o.hasPrice() ? o.price : Double.MAX_VALUE);
                break;
            case RATING:
                cmp = Comparator.<Offer>comparingInt(o -> o.relevance >= 0.9 ? 0 : 1).thenComparingDouble(o -> -bayes(o));
                break;
            case FAST:
                cmp = Comparator.<Offer>comparingInt(o -> o.relevance >= 0.9 ? 0 : 1)
                        .thenComparingDouble(o -> Double.isNaN(o.deliveryHours) ? Double.MAX_VALUE : o.deliveryHours)
                        .thenComparingDouble(o -> o.hasPrice() ? o.price : Double.MAX_VALUE);
                break;
            default:
                cmp = Comparator.<Offer>comparingInt(o -> o.relevance >= 0.9 ? 0 : 1).thenComparingDouble(o -> -total(o, lowest, food));
        }
        keep.sort(cmp.thenComparingInt(order::indexOf));
        res.rows.addAll(keep);
        return res;
    }

    /** Rating pulled toward 3.8 for few ratings: 4.5 from 4 ratings is worth less than 4.3 from 12,000. */
    static double bayes(Offer o) {
        if (Double.isNaN(o.rating)) return 3.4;
        double n = o.ratingCount >= 0 ? o.ratingCount : 15;
        return (o.rating * n + 3.8 * 30) / (n + 30);
    }

    static double deliveryScore(Offer o) {
        if (Double.isNaN(o.deliveryHours)) return 0.3;
        return 1.0 / (1.0 + o.deliveryHours / 72.0);
    }

    static double total(Offer o, double lowest, boolean food) {
        double rating = bayes(o) / 5.0;
        double fast = deliveryScore(o);
        double t;
        if (food) {
            double offer = o.offerText.isEmpty() ? 0 : 1;
            t = 0.6 * rating + 0.3 * fast + 0.1 * offer;
        } else {
            double price = o.hasPrice() && lowest > 0 && lowest < Double.MAX_VALUE ? lowest / o.price : 0.3;
            t = 0.5 * price + 0.35 * rating + 0.15 * fast;
        }
        return t * o.relevance;
    }

    // ------------------------------------------------------------------ the sentence that explains the pick

    public static String explain(Result r, boolean tamil) {
        Offer p = r.pick();
        if (p == null) return tamil ? "படிக்கக்கூடிய முடிவு எதுவும் கிடைக்கவில்லை." : "I couldn't read any matching result.";
        StringBuilder s = new StringBuilder();
        if (!r.food && !r.exactFound) {
            s.append(tamil ? "சரியான மாடல் கிடைக்கவில்லை; நெருக்கமானது: " : "I did not find that exact one; the closest is ");
        }
        s.append(describe(p, tamil, true));
        if (!r.food && p.relevance < 0.9 && !p.relevanceNote.isEmpty()) s.append(tamil ? " (வேறு மாடல்)" : " (" + p.relevanceNote + ")");
        s.append('.');
        // The cheaper alternative on another platform.
        Offer cheaper = null;
        for (Offer o : r.rows) {
            if (o == p || !o.hasPrice() || !p.hasPrice() || o.relevance < 0.9 || o.platform == p.platform) continue;
            if (o.price < p.price * 0.99 && (cheaper == null || o.price < cheaper.price)) cheaper = o;
        }
        if (cheaper != null) {
            double diff = p.price - cheaper.price;
            String when = cheaper.delivery.isEmpty() ? (tamil ? "டெலிவரி நேரம் தெரியவில்லை" : "its delivery time isn't shown") : Delivery.say(cheaper.delivery, tamil);
            s.append(tamil ? " " + cheaper.platform.label + " " + Money.say(diff) + " மலிவு, ஆனால் " + when + "."
                    : " " + cheaper.platform.label + " is " + Money.say(diff) + " cheaper, but " + (cheaper.delivery.isEmpty() ? when : "it arrives " + when) + ".");
        }
        return s.toString();
    }

    /** "Flipkart: 26,999 rupees, 4.3 stars from 12,000 ratings, delivery by 20th Nov". */
    public static String describe(Offer o, boolean tamil, boolean withTitle) {
        StringBuilder s = new StringBuilder();
        if (o.isFood()) {
            s.append(o.title).append(tamil ? " (" + o.platform.label + ")" : " on " + o.platform.label);
            if (!Double.isNaN(o.rating)) s.append(", ").append(stars(o.rating, o.ratingCount, tamil));
            if (!o.delivery.isEmpty()) s.append(", ").append(Delivery.say(o.delivery, tamil));
            if (!o.offerText.isEmpty()) s.append(", ").append(o.offerText);
            return s.toString();
        }
        s.append(o.platform.label).append(": ");
        if (withTitle) s.append(shortTitle(o.title)).append(", ");
        s.append(o.hasPrice() ? Money.say(o.price) : (tamil ? "விலை தெரியவில்லை" : "no price shown"));
        if (!Double.isNaN(o.rating)) s.append(", ").append(stars(o.rating, o.ratingCount, tamil));
        s.append(", ").append(Delivery.say(o.delivery, tamil));
        return s.toString();
    }

    static String stars(double rating, long count, boolean tamil) {
        String r = String.format(Locale.US, "%.1f", rating);
        String c = count > 0 ? (tamil ? " (" + Money.num(count) + " மதிப்பீடுகள்)" : " from " + Money.num(count) + " ratings") : "";
        return r + (tamil ? " நட்சத்திரம்" : " stars") + c;
    }

    /** The first words of a long product title: enough to recognise it when spoken. */
    public static String shortTitle(String title) {
        String t = title.replaceAll("\\s+", " ").trim();
        int cut = t.indexOf(" - ");
        if (cut > 8) t = t.substring(0, cut);
        if (t.length() > 70) {
            int sp = t.lastIndexOf(' ', 70);
            t = t.substring(0, sp > 20 ? sp : 70);
        }
        return t;
    }

    /** All platforms that produced at least one relevant row, in order of appearance. */
    public static Set<Platform> platformsOf(Result r) {
        Set<Platform> out = new LinkedHashSet<>();
        for (Offer o : r.rows) out.add(o.platform);
        return out;
    }
}
