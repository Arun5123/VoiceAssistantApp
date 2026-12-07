package com.example.voiceassistant.features.shop;

import java.util.List;
import java.util.Locale;

/**
 * How far a results list is read: scroll up to {@link #MAX_SCREENS} screens (about {@link #MAX_ITEMS} items) and stop on
 * repeats, then merge the screens without counting the same card twice. Pure Java.
 */
public final class ScrollRead {
    private ScrollRead() {}

    public static final int MAX_SCREENS = 4;
    /** A list that is still thin after {@link #MAX_SCREENS} screens (Flipkart shows about three cards a screen) gets this many. */
    public static final int MAX_SCREENS_THIN = 6;
    public static final int MAX_ITEMS = 30;
    /** A list with fewer rows than this after the usual screens is "thin". */
    static final int THIN_BELOW = 10;

    /** Apps whose results are read screen by screen. Food apps keep the one-scroll read; Amazon is not readable. */
    public static boolean deep(Platform p) {
        return p == Platform.FLIPKART || p == Platform.SHOPSY || p == Platform.MEESHO || p == Platform.BLINKIT;
    }

    /**
     * Whether to scroll for another screen. {@code screens} = screens read so far, {@code total} = distinct rows so far,
     * {@code added} = rows the last screen added. A screen that added nothing means the end of the list or a repeat: stop,
     * unless nothing at all has been found yet (Shopsy starts with family cards that carry no price).
     */
    public static boolean more(int screens, int total, int added) {
        if (total >= MAX_ITEMS) return false;
        if (screens >= MAX_SCREENS_THIN) return false;
        if (screens >= MAX_SCREENS && total >= THIN_BELOW) return false;
        if (screens >= 2 && added == 0 && total > 0) return false;
        return true;
    }

    /** The same card seen again on the next screen: same title and price (a rating that loaded late does not matter). */
    static String key(Offer o) {
        return o.platform + "|" + o.title.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim() + "|" + o.price;
    }

    /** Adds the rows of {@code screen} that are not in {@code all} yet; returns how many were new. A later copy fills gaps (rating) of the first. */
    public static int merge(List<Offer> all, List<Offer> screen) {
        int added = 0;
        for (Offer o : screen) {
            Offer same = null;
            for (Offer a : all) {
                if (key(a).equals(key(o))) {
                    same = a;
                    break;
                }
            }
            if (same == null) {
                all.add(o);
                added++;
                continue;
            }
            if (Double.isNaN(same.rating) && !Double.isNaN(o.rating)) same.rating = o.rating;
            if (same.ratingCount < 0 && o.ratingCount >= 0) same.ratingCount = o.ratingCount;
            if (same.delivery.isEmpty() && !o.delivery.isEmpty()) {
                same.delivery = o.delivery;
                same.deliveryHours = o.deliveryHours;
            }
            if (same.node == null) same.node = o.node;
        }
        return added;
    }
}
