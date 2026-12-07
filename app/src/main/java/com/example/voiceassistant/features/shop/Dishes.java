package com.example.voiceassistant.features.shop;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Dish rows read from a restaurant's menu page ({@link Parsers#swiggyMenu}): the ones that match the request, and the spoken line. Pure Java. */
public final class Dishes {
    private Dishes() {}

    /** Dishes whose name shares a word with the query ("burger" matches "Classic Chicken Burger"); all of them when none match. */
    public static List<Offer> matching(List<Offer> dishes, String query) {
        List<Offer> out = new ArrayList<>();
        String[] words = (query == null ? "" : query.toLowerCase(Locale.ROOT)).split("\\s+");
        for (Offer o : dishes) {
            String t = " " + o.title.toLowerCase(Locale.ROOT) + " ";
            for (String w : words) {
                String stem = w.endsWith("s") && w.length() > 4 ? w.substring(0, w.length() - 1) : w;
                if (stem.length() >= 3 && (t.contains(" " + stem + " ") || t.contains(" " + stem + "s "))) {
                    out.add(o);
                    break;
                }
            }
        }
        return out;
    }

    /** "BurgerMan: Hyper Crunchy Chicken Burger ₹308, 4.4 stars; Classic Chicken Burger ₹158, 4 stars." (at most 3), or "". */
    public static String say(List<Offer> dishes, boolean ta) {
        if (dishes.isEmpty()) return "";
        StringBuilder b = new StringBuilder();
        String r = dishes.get(0).seller;
        if (!r.isEmpty()) b.append(r).append(": ");
        for (int k = 0; k < Math.min(3, dishes.size()); k++) {
            Offer o = dishes.get(k);
            if (k > 0) b.append("; ");
            b.append(o.title).append(' ').append(Money.num(o.price));
            if (!Double.isNaN(o.rating)) {
                String stars = o.rating == Math.floor(o.rating) ? String.valueOf((int) o.rating) : String.valueOf(o.rating);
                b.append(", ").append(stars).append(ta ? " நட்சத்திரம்" : " stars");
            }
        }
        return b.append('.').toString();
    }
}
