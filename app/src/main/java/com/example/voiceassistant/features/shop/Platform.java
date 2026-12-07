package com.example.voiceassistant.features.shop;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The shopping, grocery and food apps Jarvis knows about, how to open a search in each (checked on the phone on
 * 2026-11-14) and whether its results screen can be read. Pure Java.
 */
public enum Platform {
    FLIPKART("Flipkart", "com.flipkart.android", Kind.SHOPPING, "https://www.flipkart.com/search?q=%s", true, 3251100L, "flipkart"),
    /**
     * Amazon India. Installed on 2026-12-01: its search results are inside a WebView and none of the product cards reach the
     * screen tree (fixture am_search.xml shows only the bar, tabs and cart count), so it stays open-only: when it is installed Jarvis says so and opens it, when it is not Jarvis says "Amazon isn't installed". Flip
     * {@code readable} only after a captured screen and a tested parser exist ({@link Parsers}).
     */
    AMAZON("Amazon", "in.amazon.mShop.android.shopping", Kind.SHOPPING, "https://www.amazon.in/s?k=%s", false, 0L, "amazon", "amazon india"),
    SHOPSY("Shopsy", "com.flipkart.shopsy", Kind.SHOPPING, "https://www.shopsy.in/search?q=%s", true, 2291201L, "shopsy"),
    MEESHO("Meesho", "com.meesho.supply", Kind.SHOPPING, "https://www.meesho.com/search?q=%s", true, 877L, "meesho"),
    BLINKIT("Blinkit", "com.grofers.customerapp", Kind.GROCERY, "https://blinkit.com/s/?q=%s", true, 280180411L, "blinkit", "blink it", "blinket"),
    ZOMATO("Zomato", "com.application.zomato", Kind.FOOD, "zomato://search?q=%s", true, 1710019990L, "zomato"),
    SWIGGY("Swiggy", "in.swiggy.android", Kind.FOOD, "swiggy://explore?query=%s", true, 1875L, "swiggy", "swigi"),
    /** Opens on a system location-accuracy dialog and has no search link: open only. */
    DOMINOS("Domino's", "com.Dominos", Kind.FOOD, null, false, 349L, "dominos", "domino's", "domino", "dominoes");

    public enum Kind { SHOPPING, GROCERY, FOOD }

    public final String label;
    public final String pkg;
    public final Kind kind;
    /** Search link with %s for the URL-encoded query, null when the app has no search link. */
    public final String searchUri;
    /** False for apps that can only be opened, not read. */
    public final boolean readable;
    /**
     * The app's versionCode when its screens were last checked against the parsers (read with dumpsys on 2026-11-16; the
     * parsers were verified on screens captured 2026-11-14). 0 = never verified. A different installed version is warned once
     * ("Flipkart has updated since I last checked it ..."), see {@link AppHealth#versionWarning}.
     */
    public final long verifiedVersion;
    private final String[] names;

    /**
     * Whether a REAL product / offer page of this app has been captured and the offer matcher tested on it. False everywhere
     * until such a capture exists: card advice for the other apps is then "estimated".
     */
    public boolean offerPageVerified() {
        // Flipkart: a real product page (POCO M7 5G, 2026-11-16, test resources fk_offer*.xml) is read by OfferTiles and tested.
        return this == FLIPKART;
    }

    Platform(String label, String pkg, Kind kind, String searchUri, boolean readable, long verifiedVersion, String... names) {
        this.label = label;
        this.pkg = pkg;
        this.kind = kind;
        this.searchUri = searchUri;
        this.readable = readable;
        this.verifiedVersion = verifiedVersion;
        this.names = names;
    }

    /** The platform the user named in a sentence, or null. Whole words only. */
    public static Platform named(String sentence) {
        if (sentence == null) return null;
        String s = " " + sentence.toLowerCase(Locale.ROOT).replace("’", "'") + " ";
        for (Platform p : values()) {
            for (String n : p.names) {
                if (!(s.contains(" " + n + " ") || s.contains(" " + n + ",") || s.contains(" " + n + "'s "))) continue;
                if (p == AMAZON && s.contains(" amazon pay")) continue; // a wallet / card, not the shop
                return p;
            }
        }
        return null;
    }

    /** Apps people name that are not on this phone or not in India; the reply is an honest no. */
    public static String missingName(String sentence) {
        if (sentence == null) return null;
        String s = " " + sentence.toLowerCase(Locale.ROOT) + " ";
        String[] gone = {"bigbasket", "big basket", "zepto", "jiomart", "jio mart", "myntra", "shopee", "ajio", "nykaa", "instamart"};
        for (String g : gone) if (s.contains(" " + g + " ")) return g.equals("big basket") ? "bigbasket" : g.equals("jio mart") ? "jiomart" : g;
        return null;
    }

    public static List<Platform> ofKind(Kind... kinds) {
        List<Platform> out = new ArrayList<>();
        for (Platform p : values()) for (Kind k : kinds) if (p.kind == k) out.add(p);
        return out;
    }

    /**
     * The food apps worth trying for a dish. Domino's sells pizza, pasta and sides only: for a burger or a biryani it is not
     * searched, so it is never reported as "couldn't read" (round 5 note).
     */
    public static List<Platform> foodFor(String dish) {
        String d = dish == null ? "" : dish.toLowerCase(Locale.ROOT);
        boolean dominosMenu = d.isEmpty() || d.matches(".*\\b(?:pizzas?|pasta|garlic bread|calzone|dominos?|domino s|dominoes|cheese burst|stuffed bread)\\b.*");
        List<Platform> out = new ArrayList<>();
        for (Platform p : ofKind(Kind.FOOD)) if (p != DOMINOS || dominosMenu) out.add(p);
        return out;
    }

    /** The search link for {@code query} (URL-encoded), or null when there is none. */
    public String searchLink(String query) {
        if (searchUri == null) return null;
        try {
            return String.format(searchUri, java.net.URLEncoder.encode(query, "UTF-8").replace("+", "%20"));
        } catch (java.io.UnsupportedEncodingException e) {
            return null;
        }
    }

    /** Whether the search link takes the typed query ("zomato://search" ignores it: Jarvis types it in the search box). */
    public boolean linkTakesQuery() {
        return this != ZOMATO;
    }

    /** Whether the results list can be read from the screen. */
    public boolean canRead() {
        return readable;
    }
}
