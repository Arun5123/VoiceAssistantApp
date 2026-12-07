package com.example.voiceassistant.features.shop;

import java.util.regex.Pattern;

/**
 * Reads the product page of a shop app for the add-to-cart step: finds the "Add to cart" button (never Buy now, Place order or
 * Pay), tells when the page says the item cannot be bought, reads the cart count, and decides from two readings of the
 * screen whether the cart really changed. Pure Java on {@link Node} trees; the press itself is {@link ShopScreen#tapSafe}.
 */
public final class CartCheck {
    private CartCheck() {}

    public enum Result {
        /** The cart count went up, or the page now offers "Go to cart" where "Add to cart" was. */
        ADDED,
        /** The button was pressed but nothing on the screen confirms it. */
        PRESSED,
        /** The page says it cannot be delivered or is unavailable: nothing was pressed. */
        UNAVAILABLE,
        /** The app wants a size, colour or other choice first. */
        NEEDS_CHOICE,
        /** No Add to cart button on the page. */
        NO_BUTTON,
        /** The page did not open. */
        NOT_OPENED
    }

    private static final Pattern ADD = Pattern.compile("(?i)^add to (?:cart|bag|basket)$");
    private static final Pattern GO_CART = Pattern.compile("(?i)^(?:go to (?:cart|bag|basket)|view (?:cart|bag|basket)|open (?:cart|bag)|added to (?:cart|bag|basket)|item added(?: to cart)?|added)$");
    private static final Pattern CANT_BUY = Pattern.compile("(?i)^(?:not deliverable|currently unavailable|out of stock|sold out|currently out of stock|not available in your (?:location|area)|notify me)\\b.*");
    private static final Pattern CHOICE = Pattern.compile("(?i)^(?:select (?:a )?(?:size|colou?r|variant|option)s?|choose (?:a )?(?:size|colou?r|variant|option)|please select (?:a )?(?:size|colou?r|variant))\\b.*");

    /** The Add to cart button node (label exactly "Add to cart" / bag / basket; a bare "Add" is never taken on a product page: it can be a warranty or gift add-on), or null. Buy / pay buttons never match. */
    public static Node findAdd(Node root) {
        if (root == null) return null;
        for (Node n : root.all()) {
            String l = n.label().trim();
            if (!l.isEmpty() && ADD.matcher(l).matches() && n.clickableAncestor() != null) return n;
        }
        return null;
    }

    /** True when some label on the page says the item cannot be bought here and now. */
    public static boolean cannotBuy(Node root) {
        if (root == null) return false;
        for (Node n : root.all()) {
            String l = n.label().trim();
            if (l.length() < 60 && CANT_BUY.matcher(l).matches()) return true;
        }
        return false;
    }

    public static boolean needsChoice(Node root) {
        if (root == null) return false;
        for (Node n : root.all()) if (CHOICE.matcher(n.label().trim()).matches()) return true;
        return false;
    }

    /** True when the page shows a "Go to cart" / "Added to cart" button or line. */
    public static boolean offersCart(Node root) {
        if (root == null) return false;
        for (Node n : root.all()) if (GO_CART.matcher(n.label().trim()).matches()) return true;
        return false;
    }

    /** How many items the app's cart badge shows, -1 when the screen shows none. */
    public static int cartCount(Platform p, Node root) {
        if (root == null) return -1;
        for (Node n : root.all()) {
            if (n.id.equals("cart_count") || n.id.endsWith("cart_badge") || n.id.endsWith("cart_count_text")) {
                int v = digits(n.label());
                if (v >= 0) return v;
            }
        }
        if (p == Platform.AMAZON) return -1;
        // Flipkart / Shopsy: a clickable cart icon in the top bar whose description is just the count; Meesho: id cart_count
        for (Node n : root.all()) {
            if (n.top < 260 && n.right > 560 && n.clickable && n.text.isEmpty() && n.desc.matches("\\d{1,3}")) return Integer.parseInt(n.desc);
        }
        for (Node n : root.all()) {
            if (n.top < 260 && n.left > 560 && n.cls.endsWith("TextView") && n.text.matches("\\d{1,3}") && n.clickableAncestor() == null) return Integer.parseInt(n.text);
        }
        return -1;
    }

    private static int digits(String s) {
        String t = s == null ? "" : s.trim();
        return t.matches("\\d{1,3}") ? Integer.parseInt(t) : -1;
    }

    /**
     * Decides after the press. {@code before} is the page when the button was found, {@code after} a reading a moment later.
     * A higher cart count wins; so does a "Go to cart" that was not there before. Unchanged count with the button still
     * there is PRESSED (not confirmed); a choice sheet is NEEDS_CHOICE.
     */
    public static Result verify(Platform p, Node before, Node after) {
        int b = cartCount(p, before), a = cartCount(p, after);
        if (b >= 0 && a > b) return Result.ADDED;
        if (after != null && needsChoice(after) && !needsChoice(before)) return Result.NEEDS_CHOICE;
        if (offersCart(after) && !offersCart(before)) return Result.ADDED;
        return Result.PRESSED;
    }
}
