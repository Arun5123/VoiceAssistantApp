package com.example.voiceassistant.features.shop;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What a shopping, food or card sentence asks. Input is the normalised English command (lower-case, punctuation stripped).
 * Every phrase is anchored and needs a shopping word, a shopping app or a food word, so lists ("add milk to my shopping
 * list"), the day plan's price notes ("what did I pay for rice"), stock and gold prices and web questions pass by. Pure Java.
 */
public final class ShopIntent {
    public enum Type {
        /** Compare a product across the shopping apps. */
        COMPARE,
        /** Search and help order from one named app. */
        ORDER,
        /** Dish search across the food apps (or the one named). */
        FOOD,
        /** Offers running on a food or shopping app. */
        APP_OFFERS,
        /** Price (and optionally buy) the shopping list on the grocery app. */
        GROCERY,
        CARD_ADD, CARD_LIST, CARD_REMOVE, CARD_SEED, WHICH_CARD,
        /** Follow-ups that only make sense right after a scan. */
        SORT, ANOTHER, OPEN_PICK, ADD_TO_CART, ADD_NUMBER, OPEN_CART, SHOW_LIST,
        /** "I'm hungry": offers a food search, runs it only after a yes. */
        HUNGRY,
        /** Batch 15 (D6): "turn on add to cart", "turn off add to cart", "is add to cart on". */
        CART_ON, CART_OFF, CART_STATUS,
        /** Debug builds only: "capture the shop screen" saves the shop app's screen tree (redacted) for a parser fixture. */
        CAPTURE
    }

    public final Type type;
    public String query = "";
    public Platform platform;
    /** The row number for ADD_NUMBER ("add number 2 to the cart"). */
    public int number;
    public Ranker.Sort sort = Ranker.Sort.BEST;
    /** Missing app named ("amazon"): the answer is an honest no. */
    public String missing;
    public boolean buyList;
    public PayCard card;
    /** Card text with a full number or a CVV / PIN / OTP: refused, nothing is kept. */
    public boolean sensitive;
    /** For CARD_REMOVE: what to remove. */
    public String removeBank = "";
    public PayCard.Type removeType;

    ShopIntent(Type type) {
        this.type = type;
    }

    private static final int CI = Pattern.CASE_INSENSITIVE;
    private static final String APPS = "(flipkart|shopsy|meesho|blinkit|blink it|zomato|swiggy|dominos|domino s|dominoes|domino)";
    private static final String SHOP_APPS = "(flipkart|shopsy|meesho|blinkit|blink it|amazon)";
    private static final String ANY_APP = "(flipkart|shopsy|meesho|blinkit|blink it|zomato|swiggy|dominos|domino s|dominoes|domino|amazon|bigbasket|big basket|zepto|jiomart|jio mart|myntra|shopee|ajio|nykaa)";
    private static final String DISH = "(burgers?|pizzas?|biryanis?|dosas?|idlis?|noodles|fried rice|shawarmas?|sandwich(?:es)?|pasta|parottas?|momos|thali|meals|chicken(?: rice| biryani| burger| roll)?|"
            + "mutton biryani|veg biryani|ice cream|cakes?|rolls?|fries|paneer(?: tikka| butter masala)?|chaat|pav bhaji|tandoori(?: chicken)?|kebabs?|puffs?|samosas?|wraps?|brownies?|milkshakes?|coffee|filter coffee|desserts?)";
    private static final Pattern BLOCK = Pattern.compile("(?i).*\\b(gold|silver|flights?|trains?|tickets?|hotels?|petrol|diesel|shares?|stocks?|bitcoin|crypto|insurance|loan|rent|recharge|cab|taxi|bus|mutual funds?|weather|news|something|anything|everything|nothing|it|that|this|them|these|those)\\b.*");
    private static final Pattern BAD_QUERY = Pattern.compile("(?i)^(?:my|the|a|an|some|one|your)?\\s*(?:shopping|grocery|groceries|to ?do|todo)(?: list)?$");

    private static final Pattern CAPTURE_PHRASE = Pattern.compile("^capture (?:the |this )?(?:shop|shopping|offer|offers|product) (?:screen|page)(?: tree)?$|^capture (?:the )?screen tree$");

    private static Pattern p(String re) {
        return Pattern.compile(re, CI);
    }

    /** The add-to-cart switch (D6). "add to cart" alone stays the follow-up ADD_TO_CART. */
    private static final String CART_FEATURE = "(?:the )?(?:add to (?:the )?cart|adding to (?:the )?cart|cart adding|shop add to cart|shopping cart adding)(?: feature| option)?";
    private static final Pattern CART_ON_P = Pattern.compile("^(?:turn on|switch on|enable|allow|start) " + CART_FEATURE + "$|^" + CART_FEATURE + " on$");
    private static final Pattern CART_OFF_P = Pattern.compile("^(?:turn off|switch off|disable|stop|block) " + CART_FEATURE + "$|^" + CART_FEATURE + " off$");
    private static final Pattern CART_STATUS_P = Pattern.compile("^(?:is|are you) " + CART_FEATURE + " (?:on|off|enabled|allowed|switched on|turned on)$");

    public static ShopIntent parse(String raw) {
        if (raw == null) return null;
        String c = raw.toLowerCase(Locale.ROOT).replace("’", "'").replace("'", " ").replaceAll("[^a-z0-9₹ ]", " ").replaceAll("\\s+", " ").trim();
        if (c.isEmpty()) return null;
        c = c.replaceAll("^(?:hey )?(?:jarvis )?(?:please |can you |could you )", "").replaceAll(" please$", "").trim();
        ShopIntent i;
        if (CAPTURE_PHRASE.matcher(c).matches()) return new ShopIntent(Type.CAPTURE);
        if (CART_ON_P.matcher(c).matches()) return new ShopIntent(Type.CART_ON);
        if (CART_OFF_P.matcher(c).matches()) return new ShopIntent(Type.CART_OFF);
        if (CART_STATUS_P.matcher(c).matches()) return new ShopIntent(Type.CART_STATUS);
        if ((i = cards(c)) != null) return i;
        if ((i = grocery(c)) != null) return i;
        if ((i = foodOffers(c)) != null) return i;
        if ((i = order(c)) != null) return i;
        if ((i = food(c)) != null) return i;
        if ((i = compare(c)) != null) return i;
        return followUp(c);
    }

    /** The parts of the sentence that only matter right after a scan: {@link #parse} returns those too, callers check the session. */
    public static boolean isFollowUp(ShopIntent i) {
        return i != null && (i.type == Type.SORT || i.type == Type.ANOTHER || i.type == Type.OPEN_PICK || i.type == Type.ADD_TO_CART
                || i.type == Type.ADD_NUMBER || i.type == Type.OPEN_CART || i.type == Type.SHOW_LIST);
    }

    // ------------------------------------------------------------------ products

    static String clean(String q) {
        String s = q == null ? "" : q.trim();
        s = s.replaceAll("^(?:the |a |an |some |new |brand new )+", "").replaceAll("(?: online| near me| now| today| for me)+$", "").trim();
        s = s.replaceAll("\\s+(?:on|from|in|at) (?:all |the |every )?(?:shopping |online |food |grocery )?(?:apps?|platforms?|sites?|websites?|stores?)$", "").trim();
        return s;
    }

    private static boolean goodQuery(String q) {
        return q.length() >= 2 && q.split(" ").length <= 9 && !BLOCK.matcher(q).matches() && !BAD_QUERY.matcher(q).matches() && !q.matches(".*\\b" + ANY_APP + "\\b.*");
    }

    private static ShopIntent compare(String c) {
        Matcher m;
        String q = null;
        Platform named = null;
        if ((m = p("^(?:i )?(?:need|want|would like|am looking|m looking|have) (?:to )?(?:purchase|buy|order|get|find) (.+)$").matcher(c)).find()
                || (m = p("^(?:i )?(?:need|want|m looking for|am looking for) (?:to )?(?:purchase|buy) (.+)$").matcher(c)).find()
                || (m = p("^(?:i )?(?:want|need) (?:a |an |the )?new (.+)$").matcher(c)).find()) {
            q = m.group(1);
        } else if ((m = p("^(?:compare|check|show me|tell me|find|get me) (?:the |all )?(?:prices?|rates?|costs?) (?:of|for) (.+)$").matcher(c)).find()
                || (m = p("^compare (.+?) (?:prices?|rates?)(?: .*)?$").matcher(c)).find()
                || (m = p("^compare (?:prices?|rates?)(?: of| for| on)? (.+)$").matcher(c)).find()
                || (m = p("^(?:what is|what s|whats|tell me) the (?:best|lowest|cheapest) (?:price|deal|rate) (?:of|for|on) (.+)$").matcher(c)).find()
                || (m = p("^(?:best|lowest|cheapest) (?:price|deal|rate)s? (?:of|for|on) (.+)$").matcher(c)).find()
                || (m = p("^(?:find|get|show|search for|look for|show me|get me|give me)? ?(?:me )?(?:the )?cheapest (.+)$").matcher(c)).find()
                || (m = p("^(?:where (?:can|do) i (?:buy|get|find)|where to (?:buy|get)) (.+?) (?:cheapest|cheaper|for less|at the lowest price|at the best price|cheap|online)$").matcher(c)).find()) {
            q = m.group(1);
        } else if ((m = p("^(?:is|are|does|do) (.+?) (?:cheaper|costlier|cheap|less|more expensive|available) (?:on|in|at) " + SHOP_APPS + "(?: than .*)?$").matcher(c)).find()) {
            q = m.group(1);
            named = Platform.named(m.group(2));
        } else if ((m = p("^(?:search|look|check|find|show) (?:for )?(.+?) (?:on|in|at) " + SHOP_APPS + "$").matcher(c)).find()) {
            ShopIntent o = new ShopIntent(Type.ORDER);
            o.query = clean(m.group(1));
            o.platform = Platform.named(m.group(2));
            return goodQuery(o.query) ? o : null;
        } else if ((m = p("^(?:check|compare|search|look|find) (?:for )?(.+?) (?:on|in|at) (?:all |every |the )?(?:shopping )?(?:apps|platforms|sites|stores)$").matcher(c)).find()) {
            q = m.group(1);
        }
        if (q == null) return null;
        q = clean(q);
        Matcher tail = p("^(.*?) (?:on|from|in|at) " + ANY_APP + "$").matcher(q);
        String miss = Platform.missingName(c);
        if (tail.find()) {
            q = clean(tail.group(1));
            Platform t = Platform.named(tail.group(2));
            if (t != null && named == null) named = t;
        }
        // "i need to buy milk": a reminder or list item, not a price check, unless a shopping word or a model-like word is there.
        if (c.matches("^(?:i )?(?:need|want|have) to (?:buy|get) .*") && q.split(" ").length < 2 && !q.matches(".*\\d.*")) return null;
        if (!goodQuery(q)) return null;
        ShopIntent o = new ShopIntent(Type.COMPARE);
        o.query = q;
        o.platform = named;
        o.missing = miss;
        if (c.contains("cheapest") || c.contains("lowest") || c.contains("cheaper") || c.contains("less")) o.sort = Ranker.Sort.PRICE;
        return o;
    }

    private static ShopIntent order(String c) {
        Matcher m = p("^(?:order|buy|purchase|get me|get|i want to order|i want to buy|i need to order|i need to buy|i would like to order|add) (?:some |a |an |the )?(.+?) (?:from|on|in|using|through|at) " + ANY_APP + "$").matcher(c);
        if (!m.find()) return null;
        String name = m.group(2);
        Platform pl = Platform.named(name);
        String miss = Platform.missingName(" " + name + " ");
        String q = clean(m.group(1));
        q = q.replaceAll(" to (?:my )?(?:cart|basket|bag)$", "");
        if (c.startsWith("add ") && !c.contains("cart")) return null; // "add milk to my shopping list on ..." is a list
        if (!goodQuery(q)) return null;
        // "order a burger from swiggy / zomato" stays the phone feature's (opens the app); dominos is ours.
        if (pl != null && pl.kind == Platform.Kind.FOOD && pl != Platform.DOMINOS && c.matches("^order .*")) return null;
        ShopIntent o = new ShopIntent(Type.ORDER);
        o.query = q;
        o.platform = pl;
        o.missing = pl == null ? miss : null;
        return o;
    }

    // ------------------------------------------------------------------ food

    private static ShopIntent food(String c) {
        Matcher m;
        String dish = null;
        Platform named = null;
        if ((m = p("^(?:i )?(?:want|would like|feel like|am craving|m craving|crave|need|fancy) (?:to eat |to have |to try )?(?:a |an |some |the )?(?:good |best |spicy |hot |cheesy |veg |non veg |chicken )?" + DISH + "(?: near me| today| now| tonight| for dinner| for lunch)?$").matcher(c)).find()) {
            dish = c.replaceAll("^(?:i )?(?:want|would like|feel like|am craving|m craving|crave|need|fancy) (?:to eat |to have |to try )?(?:a |an |some |the )?", "").replaceAll(" (?:near me|today|now|tonight|for dinner|for lunch)$", "");
        } else if ((m = p("^(?:find|show|show me|list|get me|search|search for|look for|what are the|which are the|what s the|whats the)? ?(?:me )?(?:the )?(?:best|top|good|nearest|cheapest|fastest)? ?" + DISH + "(?: places| restaurants| options| shops)?(?: near me| nearby| around me)?(?: (?:on|in|from) " + APPS + ")?$").matcher(c)).find()
                && (c.matches(".*\\b(?:best|top|near me|nearby|around me|find|show|list|search|which|nearest|fastest|cheapest)\\b.*"))) {
            dish = m.group(1);
            if (m.group(2) != null) named = Platform.named(m.group(2));
            if (c.matches("^(?:what|which).*") && !c.matches(".*(?:best|top|near|nearest|fastest|cheapest).*")) return null;
        } else if ((m = p("^(?:where can i (?:get|eat|find|order)|where to (?:get|eat|order)) (?:a |an |some |good )?" + DISH + "(?: near me| nearby)?$").matcher(c)).find()) {
            dish = m.group(1);
        } else if (p("^(?:i am hungry|i m hungry|i am so hungry|i m so hungry|i am starving|i m starving|i feel hungry|i am feeling hungry|i m feeling hungry|what should i eat|what shall i eat|i am famished)(?: right now| now| tonight)?$").matcher(c).find()) {
            // BUG round-5 note: "I'm hungry" went to Wikipedia. A friendly offer; the search runs only after a yes.
            return new ShopIntent(Type.HUNGRY);
        } else if ((m = p("^(?:i want to order food|order food|i want food|find me food)(?: near me)?$").matcher(c)).find()) {
            return null; // plain "order food" is the phone feature's
        } else if ((m = p("^(?:search|find|look for|show me|show) (?:for )?(.+?) (?:on|in|from) (zomato|swiggy|dominos|domino s|dominoes|domino)$").matcher(c)).find()) {
            dish = m.group(1);
            named = Platform.named(m.group(2));
        } else if ((m = p("^(?:order|get me|get) (?:a |an |some |the )?(.+?) (?:from|on) (dominos|domino s|dominoes|domino)$").matcher(c)).find()) {
            dish = m.group(1);
            named = Platform.DOMINOS;
        }
        if (dish == null) return null;
        dish = clean(dish).replaceAll("^(?:the )?(?:best|top|good|nearest|cheapest|fastest) ", "");
        if (dish.isEmpty() || dish.length() > 40 || BLOCK.matcher(dish).matches()) return null;
        ShopIntent o = new ShopIntent(Type.FOOD);
        o.query = dish;
        o.platform = named;
        o.sort = Ranker.Sort.RATING;
        if (c.contains("cheapest")) o.sort = Ranker.Sort.PRICE;
        if (c.contains("fastest") || c.contains("nearest")) o.sort = Ranker.Sort.FAST;
        return o;
    }

    private static ShopIntent foodOffers(String c) {
        String[] res = {
                "^(?:what|which|any|are there any|tell me the|show me the|show me|tell me|check the|check)? ?(?:are the |is the |s the )?(?:current |running |latest |today s |todays )?offers?(?: are| is)?(?: running| available| there| going on| today| now)? (?:on|in|at|for|from) " + APPS + "(?: today| now| right now)?$",
                "^" + APPS + " offers?(?: today| now| right now)?$",
                "^(?:what|which) " + APPS + " offers? (?:are |is )?(?:running|available|there|going on)(?: today| now| right now)?$"};
        Matcher m = null;
        for (String re : res) {
            Matcher t = p(re).matcher(c);
            if (t.find()) {
                m = t;
                break;
            }
        }
        if (m == null) return null;
        ShopIntent o = new ShopIntent(Type.APP_OFFERS);
        o.platform = Platform.named(m.group(m.groupCount()));
        return o.platform == null ? null : o;
    }

    // ------------------------------------------------------------------ grocery list

    private static ShopIntent grocery(String c) {
        String list = "(?:grocery|groceries|shopping) list";
        Matcher m = p("^(?:buy|order|get|add|shop for|purchase) (?:all )?(?:the )?(?:items )?(?:in |on |from )?(?:my |the )?(?:" + list + "|groceries)(?: (?:items )?(?:on|from|in|using|at) " + APPS + ")?$").matcher(c);
        if (m.find()) {
            ShopIntent o = new ShopIntent(Type.GROCERY);
            o.buyList = true;
            if (m.group(1) != null) o.platform = Platform.named(m.group(1));
            return o;
        }
        m = p("^(?:how much (?:will|would|does|is)|what (?:will|would|does|is)|what s|whats|price|check|total|work out|find out) (?:the )?(?:price of |cost of |total of |cost |total )?(?:my |the )?(?:" + list + ")(?: (?:cost|come to|come out to|total|be|price))?(?: (?:on|from|in|at) " + APPS + ")?$").matcher(c);
        if (m.find()) {
            ShopIntent o = new ShopIntent(Type.GROCERY);
            if (m.group(1) != null) o.platform = Platform.named(m.group(1));
            return o;
        }
        m = p("^(?:how much (?:will|would) (?:it|that) cost to buy|what would it cost to buy|price) (?:my |the )?(?:" + list + ")(?: (?:on|from|at) " + APPS + ")?$").matcher(c);
        if (m.find()) {
            ShopIntent o = new ShopIntent(Type.GROCERY);
            if (m.group(1) != null) o.platform = Platform.named(m.group(1));
            return o;
        }
        return null;
    }

    // ------------------------------------------------------------------ cards

    private static final String BANKS = "(hdfc|icici|sbi card|sbi|state bank of india|state bank|axis|kotak|yes bank|indusind|idfc first|idfc|bob card|bank of baroda|pnb|punjab national|canara|rbl|"
            + "au small finance|federal|amex|american express|hsbc|citi|standard chartered|onecard|slice|paytm|phonepe|phone pe|google pay|gpay|cred|amazon pay|payzapp)";
    private static final Pattern NETWORK = p("\\b(visa|mastercard|master card|rupay|ru pay|amex|american express|diners(?: club)?)\\b");
    private static final Pattern FULL_NUMBER = Pattern.compile("\\d(?:[\\s-]?\\d){7,}");
    private static final Pattern SECRET = p("\\b(cvv|cvc|pin|otp|expiry|expires|expiration|password|secret code)\\b");

    private static ShopIntent cards(String c) {
        Matcher m;
        if (p("^(?:which|what) card (?:should i (?:use|pay with|swipe)|is (?:the )?best(?: to (?:use|pay with))?(?: for (?:this|it|that))?|gives (?:the )?best (?:offer|discount|deal)|to (?:use|pay with))(?: (?:for|on) (?:this|it|that|the order))?$"
                + "|^(?:best|right) card (?:to (?:use|pay with)|for this)$|^(?:any|what|which) offers? (?:for|on|with|are there for) my (?:cards?|credit cards?|debit cards?)(?: today| now)?$"
                + "|^(?:what|which) offers? do my cards? (?:have|get|give)$|^(?:how should i pay|which card gives (?:me )?(?:the )?(?:best )?(?:offer|discount|cashback)|which card should i pay with|how do i get the best offer)$").matcher(c).find()) {
            return new ShopIntent(Type.WHICH_CARD);
        }
        if (p("^(?:my cards|(?:what|which) cards do (?:i|you) (?:have|know)|(?:list|show|tell me|read) my (?:payment |credit |debit |bank )?cards|what cards (?:do you know|have i told you)(?: about)?|which cards have i told you about|do you know my cards)$").matcher(c).find()) {
            return new ShopIntent(Type.CARD_LIST);
        }
        if (p("^(?:use|add|take|import|pick up|get) (?:the |my )?cards? (?:from|in) my (?:messages|money book|bank messages|sms|ledger)$|^(?:add|use) my (?:bank )?cards from (?:my )?(?:messages|money book)$").matcher(c).find()) {
            return new ShopIntent(Type.CARD_SEED);
        }
        if ((m = p("^(?:remove|delete|forget|drop|stop using|take out) (?:my |the )?(?:" + BANKS + " )?(?:credit |debit )?(?:card|upi|wallet)(?: ending (?:in |with )?\\d{1,4})?(?: from (?:my )?(?:cards|list))?$").matcher(c)).find()
                || (m = p("^(?:i (?:no longer|don t|do not|dont) (?:have|use)) (?:my |the )?(?:" + BANKS + " )?(?:credit |debit )?card(?: any ?more)?$").matcher(c)).find()
                || (m = p("^(?:remove|delete|forget) (?:my |all my |all )?(?:payment )?cards$").matcher(c)).find()) {
            ShopIntent o = new ShopIntent(Type.CARD_REMOVE);
            Matcher b = p("\\b" + BANKS + "\\b").matcher(c);
            if (b.find()) o.removeBank = CardBook.norm(b.group(1));
            if (c.contains("credit")) o.removeType = PayCard.Type.CREDIT;
            else if (c.contains("debit")) o.removeType = PayCard.Type.DEBIT;
            else if (c.contains("upi")) o.removeType = PayCard.Type.UPI;
            else if (c.contains("wallet")) o.removeType = PayCard.Type.WALLET;
            Matcher d = p("ending (?:in |with )?(\\d{1,4})").matcher(c);
            if (d.find()) o.card = new PayCard(o.removeBank, o.removeType, "", "", d.group(1));
            if (c.matches(".*\\ball\\b.*") || c.matches("^(?:remove|delete|forget) (?:my )?(?:payment )?cards$")) o.query = "all";
            return o;
        }
        // Telling Jarvis about a card.
        boolean card = p(".*\\b(?:credit card|debit card|card|upi|wallet)\\b.*").matcher(c).matches();
        boolean telling = p("^(?:i (?:have|own|use|got|hold|carry|pay with)|add|save|remember|note|my|here is|this is|i also have|i have also)\\b.*").matcher(c).matches();
        if (card && telling && p(".*\\b" + BANKS + "\\b.*").matcher(c).matches()
                && !c.matches(".*\\b(?:bill|due|limit|statement|balance|spent|spend|payment|paid|lost|blocked|stolen|expire|offer|offers|what|which|how|why|when|where|number)\\b.*") || (card && SECRET.matcher(c).find() && telling && c.matches(".*\\b(?:credit|debit) card\\b.*") && p(".*\\b" + BANKS + "\\b.*").matcher(c).matches() && !c.contains("lost"))) {
            ShopIntent o = new ShopIntent(Type.CARD_ADD);
            if (FULL_NUMBER.matcher(c).find() || SECRET.matcher(c).find()) {
                o.sensitive = true;
                return o;
            }
            Matcher b = p("\\b" + BANKS + "\\b").matcher(c);
            String bank = b.find() ? b.group(1) : "";
            PayCard.Type t = c.contains("debit") ? PayCard.Type.DEBIT : c.contains("upi") ? PayCard.Type.UPI : c.contains("wallet") ? PayCard.Type.WALLET : PayCard.Type.CREDIT;
            if (bank.matches("(?i)phonepe|phone pe|google pay|gpay|paytm|cred|amazon pay|payzapp") && !c.contains("card")) t = c.contains("wallet") ? PayCard.Type.WALLET : PayCard.Type.UPI;
            String network = "";
            Matcher n = NETWORK.matcher(c);
            if (n.find() && !(n.group(1).equals("amex") && CardBook.norm(bank).equals("amex"))) network = n.group(1);
            String last4 = "";
            Matcher d = p("(?:ending|ends|ending in|ends with|ending with|last (?:four|4)(?: digits)?(?: are| is)?|digits)\\s*(?:in |with |are |is )?((?:\\d\\s?){4}|\\d{3,4})").matcher(c);
            if (d.find()) last4 = d.group(1).replace(" ", "");
            // The card's name: the words between the bank and "credit/debit card".
            String name = "";
            Matcher nm = p("\\b" + BANKS + "\\s+((?:[a-z]+ ){0,3}?[a-z]+)\\s+(?:credit|debit) card").matcher(c);
            if (nm.find()) name = nm.group(2).replaceAll("^(?:bank |a |an |the |my )", "").replaceAll("^(?:visa|mastercard|master card|rupay|ru pay|amex) ", "");
            if (name.equals("bank") || name.matches("(?:visa|mastercard|master card|rupay|ru pay)")) name = "";
            if (t == PayCard.Type.CREDIT || t == PayCard.Type.DEBIT) {
                if (last4.length() != 4) {
                    o.card = new PayCard(CardBook.norm(bank).isEmpty() ? bank : display(bank), t, network, name, "");
                    return o; // asks for the last 4
                }
            }
            o.card = new PayCard(display(bank), t, network, name, last4);
            return o;
        }
        return null;
    }

    static String display(String bank) {
        String n = CardBook.norm(bank);
        switch (n) {
            case "sbi": return "SBI";
            case "hdfc": return "HDFC";
            case "icici": return "ICICI";
            case "axis": return "Axis";
            case "kotak": return "Kotak";
            case "pnb": return "PNB";
            case "bob": return "Bank of Baroda";
            case "yes": return "Yes Bank";
            case "indusind": return "IndusInd";
            case "idfc": return "IDFC First";
            case "amex": return "American Express";
            case "gpay": return "Google Pay";
            case "phonepe": return "PhonePe";
            case "paytm": return "Paytm";
            case "cred": return "CRED";
            case "amazonpay": return "Amazon Pay";
            case "payzapp": return "PayZapp";
            default: return bank.isEmpty() ? "" : Character.toUpperCase(bank.charAt(0)) + bank.substring(1);
        }
    }

    // ------------------------------------------------------------------ follow-ups

    private static ShopIntent followUp(String c) {
        Matcher m;
        if ((m = p("^(?:sort|show|rank|order|arrange)(?: them| it| the list| the results| these)?(?: by| on) (price|cost|amount|rating|ratings|stars|speed|delivery|fastest delivery|delivery time|fastest|cheapest|best)$").matcher(c)).find()
                || (m = p("^(?:show|give|tell|which is|which one is|what is) (?:me )?(?:the )?(cheapest|fastest|best rated|highest rated|quickest|best|lowest price)(?: one| option| choice)?$").matcher(c)).find()
                || (m = p("^(?:sort|rank) (?:them )?(?:by )?(cheapest|fastest|best rated|rating|price)(?: first)?$").matcher(c)).find()) {
            ShopIntent o = new ShopIntent(Type.SORT);
            String w = m.group(1);
            o.sort = w.matches("price|cost|amount|cheapest|lowest price") ? Ranker.Sort.PRICE
                    : w.matches("rating|ratings|stars|best rated|highest rated") ? Ranker.Sort.RATING
                    : w.matches("best") ? Ranker.Sort.BEST : Ranker.Sort.FAST;
            return o;
        }
        if (p("^(?:search|look for|try|check) (?:for )?(?:another|another one|something else|a different one|other (?:one|options?)|one more)$|^search another(?: one)?$|^another search$|^(?:search|look) again$").matcher(c).find()) {
            return new ShopIntent(Type.ANOTHER);
        }
        if ((m = p("^(?:open|show|take me to|go to|pick) (?:the |that |this )?" + APPS + " (?:one|result|listing|item|link)$").matcher(c)).find()) {
            ShopIntent o = new ShopIntent(Type.OPEN_PICK);
            o.platform = Platform.named(m.group(1));
            return o;
        }
        if (p("^(?:open|show|open up|go to) (?:the |that |this |the best |the top )(?:one|result|best one|top one|first one|first result|item|best choice|pick)$").matcher(c).find()) {
            return new ShopIntent(Type.OPEN_PICK);
        }
        int picked = ShopPick.addCommand(c);
        if (picked >= 0) {
            ShopIntent o = new ShopIntent(Type.ADD_NUMBER);
            o.number = picked;
            return o;
        }
        if (p("^(?:add (?:it|that|this|that one|this one|the first one|the top one) to (?:my |the )?(?:cart|basket|bag)|put (?:it|that) in (?:my |the )?(?:cart|basket)|add to (?:my |the )?cart)$").matcher(c).find()) {
            return new ShopIntent(Type.ADD_TO_CART);
        }
        if (p("^(?:open|show|take me to|go to) (?:my |the )?(?:shopping |flipkart |blinkit )?(?:cart|basket)$").matcher(c).find()) {
            return new ShopIntent(Type.OPEN_CART);
        }
        if (p("^(?:show|open|read|list) (?:me )?(?:the |all )?(?:results|comparison|compare screen|list of results|price list|options)$").matcher(c).find()) {
            return new ShopIntent(Type.SHOW_LIST);
        }
        return null;
    }
}
