package com.example.voiceassistant.features.shop;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns a results screen (a {@link Node} tree) into {@link Offer} rows, one reader per app. Each is tolerant (amounts,
 * ratings and delivery words are looked for inside one card, not at fixed positions) and returns nothing for a screen it
 * does not recognise: a missing row is fine, a wrong price is not. Pure Java; tested on real captured screens.
 *
 * <p>What each app's list shows (checked 2026-11-14): Flipkart and Shopsy put the whole card in one content description
 * ("title, rating, prices, delivery"); Meesho and Blinkit and Swiggy and Zomato use view ids. Prices on Meesho are the
 * prepaid price. Delivery is shown by Flipkart ("Get it by 20th Nov", "Get in 18 mins") and Swiggy (minutes) only.
 */
public final class Parsers {
    private Parsers() {}

    public static List<Offer> parse(Platform p, Node root, long now, TimeZone tz) {
        List<Offer> rows;
        try {
            switch (p) {
                case FLIPKART:
                case SHOPSY:
                    rows = descCards(p, root);
                    break;
                case MEESHO:
                    rows = meesho(root);
                    break;
                case BLINKIT:
                    rows = blinkit(root);
                    break;
                case SWIGGY:
                    rows = swiggy(root);
                    break;
                case ZOMATO:
                    rows = zomato(root);
                    break;
                default:
                    rows = new ArrayList<>();
            }
        } catch (RuntimeException e) {
            rows = new ArrayList<>();
        }
        List<Offer> out = new ArrayList<>();
        for (Offer o : rows) {
            if (o.title.trim().isEmpty()) continue;
            if (!o.isFood() && !o.hasPrice()) continue;
            if (o.hasPrice() && (o.price <= 0 || o.price > 5_000_000)) continue;
            if (!Double.isNaN(o.mrp) && !Double.isNaN(o.price) && o.mrp < o.price) o.mrp = Double.NaN;
            o.deliveryHours = Delivery.hours(o.delivery, now, tz);
            out.add(o);
        }
        return out;
    }

    // ------------------------------------------------------------------ Flipkart and Shopsy: one description per card

    private static final Pattern PRICE = Pattern.compile("^₹\\s?([0-9][0-9,]*(?:\\.[0-9]+)?)$");
    /** The card's own "can't buy it" prefix, before the title. */
    private static final Pattern UNAVAILABLE = Pattern.compile("(?i)^\\s*(?:not deliverable|currently unavailable|out of stock|sold out|currently out of stock)\\s*,\\s*");
    private static final Pattern RATING_COUNT = Pattern.compile("^\\|\\s*([0-9][0-9,.]*[kKlL]?)\\+?$|^\\(([0-9][0-9,.]*[kKlL]?)\\)$");
    private static final Pattern PERCENT = Pattern.compile("^↓?\\d{1,3}%(?: off)?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern RATING = Pattern.compile("^[0-5](?:\\.\\d)?$");
    private static final Pattern NOISE = Pattern.compile("(?i)^(?:ad|sponsored|bestseller|assured|plus|trusted|top rated|free delivery|get it by|get in|tomorrow|today|/item|"
            + "\\|.*|upto ₹?|off on exchange|\\d+(?:st|nd|rd|th)? [a-z]{3,9}|\\d+ ?mins?|.*warranty.*|.*bank offer.*|.*exchange.*|.*rated \\d stars?|min \\d+ items?|.*\\bemi\\b.*|"
            + "[0-9][0-9,]*|₹|(?:only )?\\d+ left|out of stock|.*delivery.*|.*cashback.*|.*% off.*|.*offer.*)$");
    private static final Pattern GET_BY = Pattern.compile("(?i)get it by[ ,]*([^,]+)");
    private static final Pattern GET_IN = Pattern.compile("(?i)get in[ ,]*(\\d+\\s*mins?)");
    private static final Pattern DELIVERY_WORD = Pattern.compile("(?i)(?:delivery|get it)\\s+(?:by\\s+)?(tomorrow|today)");
    private static final Pattern COUNT = Pattern.compile("(?i)([0-9][0-9,.]*[kKlL]?)\\s+(?:ratings?|reviews?)");
    private static final Pattern OFFER_TOKEN = Pattern.compile("(?i).*(?:bank offer|instant discount|cashback|no cost emi|% off on).*");

    static List<Offer> descCards(Platform p, Node root) {
        List<Offer> out = new ArrayList<>();
        collectCards(p, root, out);
        return out;
    }

    private static void collectCards(Platform p, Node n, List<Offer> out) {
        String d = n.desc;
        if (d.contains("₹") && d.contains(", ") && d.length() > 25 && !n.text.contains("₹")) {
            Offer o = fromDescription(p, d);
            if (o != null) {
                o.node = n.clickableAncestor() != null ? n.clickableAncestor() : n;
                out.add(o);
            }
            return;
        }
        for (Node c : n.children) collectCards(p, c, out);
    }

    /** Parses "title, rating, discount, ₹mrp, ₹price, ... Get it by, 20th Nov"; null when it isn't a priced product card. */
    static Offer fromDescription(Platform p, String desc) {
        boolean unavailable = false;
        Matcher um = UNAVAILABLE.matcher(desc);
        if (um.find()) {
            unavailable = true;
            desc = desc.substring(um.end());
        }
        String[] raw = desc.replace('\u00a0', ' ').replace('\u200b', ' ').split(",\\s");
        List<String> tokens = new ArrayList<>();
        for (String t : raw) tokens.add(t.trim());
        Offer o = new Offer(p);
        o.unavailable = unavailable;
        List<Double> prices = new ArrayList<>();
        for (int i = 0; i < tokens.size(); i++) {
            String t = tokens.get(i);
            Matcher m = PRICE.matcher(t);
            Matcher cm = RATING_COUNT.matcher(t);
            if (cm.matches()) {
                // "| 77.4K+" (Flipkart) and "(3,191)" (Shopsy): how many people rated it
                if (o.ratingCount < 0) o.ratingCount = Money.count(cm.group(1) != null ? cm.group(1) : cm.group(2));
            } else if (m.matches()) {
                prices.add(Double.parseDouble(m.group(1).replace(",", "")));
            } else if (t.equals("₹") && i + 1 < tokens.size() && !Double.isNaN(Money.bare(tokens.get(i + 1)))) {
                o.priceWithOffer = Money.bare(tokens.get(i + 1));
            } else if (t.matches("(?i)^(ad|sponsored)$")) {
                o.sponsored = true;
            } else if (Double.isNaN(o.rating) && RATING.matcher(t).matches() && Double.parseDouble(t) > 0) {
                o.rating = Double.parseDouble(t);
            } else if (OFFER_TOKEN.matcher(t).matches() && o.offerText.isEmpty()) {
                o.offerText = t.replace(" + more", "").trim();
            } else if (t.matches("(?i)^min \\d+ items?$")) {
                return null; // a bulk price, not the price of one
            }
        }
        if (prices.isEmpty()) return null;
        if (prices.size() == 1) {
            o.price = prices.get(0);
        } else {
            double a = prices.get(0), b = prices.get(1);
            o.price = Math.min(a, b);
            o.mrp = Math.max(a, b);
        }
        // The title: the longest run of tokens that are not prices, ratings, badges or delivery words.
        String best = "";
        List<String> run = new ArrayList<>();
        for (int i = 0; i <= tokens.size(); i++) {
            String t = i < tokens.size() ? tokens.get(i) : null;
            boolean title = t != null && !t.isEmpty() && !PRICE.matcher(t).matches() && !PERCENT.matcher(t).matches()
                    && !RATING.matcher(t).matches() && !NOISE.matcher(t).matches() && !RATING_COUNT.matcher(t).matches();
            if (title) {
                run.add(t);
            } else {
                if (!run.isEmpty()) {
                    String joined = String.join(", ", run);
                    if (joined.length() > best.length()) best = joined;
                    run.clear();
                }
            }
        }
        o.title = best;
        String all = String.join(", ", tokens);
        Matcher m = GET_BY.matcher(all);
        if (m.find()) {
            o.delivery = m.group(1).trim();
        } else if ((m = GET_IN.matcher(all)).find()) {
            o.delivery = m.group(1).trim();
        } else if ((m = DELIVERY_WORD.matcher(all)).find()) {
            o.delivery = m.group(1);
        }
        m = COUNT.matcher(all);
        if (m.find()) o.ratingCount = Money.count(m.group(1));
        return o.title.length() < 3 ? null : o;
    }

    // ------------------------------------------------------------------ Meesho: view ids

    static List<Offer> meesho(Node root) {
        List<Offer> out = new ArrayList<>();
        Offer cur = null;
        boolean ad = false;
        for (Node n : root.all()) {
            String id = n.id;
            if (id.equals("ad_tag")) {
                ad = true;
            } else if (id.equals("catalog_name")) {
                cur = new Offer(Platform.MEESHO);
                cur.title = n.label().replace("&amp;", "&");
                cur.sponsored = ad;
                cur.node = n.clickableAncestor() != null ? n.clickableAncestor() : n;
                ad = false;
                out.add(cur);
            } else if (cur != null) {
                String t = n.label();
                if (id.equals("su_prepaid_price")) cur.price = Money.first(t);
                else if (id.startsWith("su_prepaid_price_orig")) cur.mrp = Money.bare(t);
                else if (id.equals("rating")) cur.rating = parseDouble(t);
                else if (id.equals("ratings_count")) cur.ratingCount = Money.count(t);
                else if (id.equals("su_cod_price_text") && !cur.offerText.contains("Pay Later") && t.toLowerCase(Locale.ROOT).contains("pay later")) cur.offerText = "Pay Later available";
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ Blinkit: "X is available for ₹36, 34 g"

    private static final Pattern BLINKIT = Pattern.compile("^(.*) is available for ₹([0-9][0-9,]*(?:\\.[0-9]+)?), (.+)$");

    static List<Offer> blinkit(Node root) {
        List<Offer> out = new ArrayList<>();
        for (Node n : root.all()) {
            Matcher m = BLINKIT.matcher(n.desc);
            if (!m.matches()) continue;
            Offer o = new Offer(Platform.BLINKIT);
            o.title = m.group(1).trim();
            o.price = Double.parseDouble(m.group(2).replace(",", ""));
            o.size = m.group(3).trim();
            o.node = n;
            for (Node c : n.all()) {
                String t = c.label();
                if (c.id.equals("mrp")) o.mrp = Money.first(t);
                else if (c.id.equals("rating_start_view")) o.ratingCount = Money.count(t);
                else if (c.id.equals("price_per_unit")) o.extra = t;
                else if (c.id.equals("bottom_left_overlay") && t.equalsIgnoreCase("ad")) o.sponsored = true;
                else if (c.id.equals("inventory_info")) o.offerText = t;
            }
            out.add(o);
        }
        return out;
    }

    /** The clickable ADD button inside a Blinkit product card, or null. */
    public static Node blinkitAddButton(Offer o) {
        if (o.node == null) return null;
        for (Node c : o.node.all()) if (c.id.equals("tv_title") && c.label().equalsIgnoreCase("ADD") && c.clickable) return c;
        return null;
    }

    // ------------------------------------------------------------------ Swiggy and Zomato: restaurants

    private static final Pattern SWIGGY_RATING = Pattern.compile("^(\\d\\.\\d)\\s*(?:\\(([^)]+)\\))?$");

    static List<Offer> swiggy(Node root) {
        List<Offer> out = new ArrayList<>();
        List<Node> all = root.all();
        Offer cur = null;
        String offerTitle = "", offerDesc = "";
        for (Node n : all) {
            String t = n.label();
            if (n.id.equals("restaurant_item")) {
                if (cur != null) finishSwiggy(cur, offerTitle, offerDesc, out);
                cur = new Offer(Platform.SWIGGY);
                cur.node = n.clickable ? n : n.clickableAncestor() != null ? n.clickableAncestor() : n;
                offerTitle = "";
                offerDesc = "";
            } else if (cur != null) {
                switch (n.id) {
                    case "title": offerTitle = t; break;
                    case "description": offerDesc = t; break;
                    case "overline": if (offerTitle.isEmpty()) offerTitle = t; break;
                    case "ad_icon": if (n.width() > 0) cur.sponsored = true; break;
                    case "list_item_title": cur.title = t; break;
                    case "list_item_subtext1": {
                        Matcher m = SWIGGY_RATING.matcher(t);
                        if (m.matches()) {
                            cur.rating = Double.parseDouble(m.group(1));
                            if (m.group(2) != null) cur.ratingCount = Money.count(m.group(2));
                        }
                        break;
                    }
                    case "list_item_subtext2": if (t.toLowerCase(Locale.ROOT).contains("min")) cur.delivery = t; break;
                    case "list_item_description_1": cur.extra = t; break;
                    case "list_item_desc2_info_text_1": cur.seller = t; break;
                    default:
                }
            }
        }
        if (cur != null) finishSwiggy(cur, offerTitle, offerDesc, out);
        return out;
    }

    /**
     * A Swiggy restaurant's menu page (captured 2026-11-16, BurgerMan): each dish card ("recommended_menu_item", description
     * "X Dish") holds title, price_text "₹308", menu_item_rating "4.4" and menu_item_rating_count "(53)"; the restaurant is
     * restaurant_name. Dishes whose price is not on screen yet are left out. Rows: title = dish, seller = restaurant.
     */
    static List<Offer> swiggyMenu(Node root) {
        List<Offer> out = new ArrayList<>();
        if (root == null) return out;
        String restaurant = "";
        for (Node n : root.all()) if (n.id.equals("restaurant_name") && !n.label().isEmpty()) restaurant = n.label();
        for (Node card : root.all()) {
            if (!card.id.equals("recommended_menu_item") && !card.id.equals("menu_item")) continue;
            Offer o = new Offer(Platform.SWIGGY);
            o.seller = restaurant;
            o.node = card;
            for (Node n : card.all()) {
                String t = n.label().trim();
                switch (n.id) {
                    case "title": o.title = t; break;
                    case "price_text": {
                        Matcher m = PRICE.matcher(t);
                        if (m.matches()) o.price = Double.parseDouble(m.group(1).replace(",", ""));
                        break;
                    }
                    case "menu_item_rating": o.rating = parseDouble(t); break;
                    case "menu_item_rating_count": o.ratingCount = Money.count(t.replaceAll("[()]", "")); break;
                    default:
                }
            }
            if (o.title.isEmpty() && card.desc.endsWith(" Dish")) o.title = card.desc.substring(0, card.desc.length() - 5);
            if (!o.title.isEmpty() && o.hasPrice() && o.price > 0 && o.price < 100_000) out.add(o);
        }
        return out;
    }

    private static void finishSwiggy(Offer o, String offerTitle, String offerDesc, List<Offer> out) {
        o.offerText = (offerTitle + " " + offerDesc).trim();
        out.add(o);
    }

    static List<Offer> zomato(Node root) {
        List<Offer> out = new ArrayList<>();
        Offer cur = null;
        for (Node n : root.all()) {
            String t = n.label();
            if (n.id.equals("title") && !t.isEmpty() && n.cls.endsWith("View")) {
                cur = new Offer(Platform.ZOMATO);
                cur.title = t;
                cur.node = n.clickableAncestor() != null ? n.clickableAncestor() : n;
                out.add(cur);
            } else if (cur != null) {
                if (n.id.equals("ratingText")) cur.rating = parseDouble(t);
                else if (n.id.equals("subtitle")) cur.extra = t;
                else if (n.id.equals("vertical_subtitle")) cur.seller = t.split("\\|")[0].trim();
                else if (t.toLowerCase(Locale.ROOT).matches(".*(?:\\d+% off|flat ₹|items? (?:at|@)|free delivery|upto ₹).*") && cur.offerText.isEmpty()) cur.offerText = t;
                else if (t.toLowerCase(Locale.ROOT).matches("\\d+\\s*-?\\s*\\d*\\s*mins?")) cur.delivery = t;
            }
        }
        return out;
    }

    static double parseDouble(String s) {
        try {
            return Double.parseDouble(s.trim());
        } catch (RuntimeException e) {
            return Double.NaN;
        }
    }
}
