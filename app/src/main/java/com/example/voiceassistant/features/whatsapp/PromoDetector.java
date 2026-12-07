package com.example.voiceassistant.features.whatsapp;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tells promotions and business messages from people. A chat is promotional when it comes from a
 * business (a brand like Zomato or a name like "Sri Murugan Stores") or from an unknown number with
 * marketing words, or when even a saved contact only sent a pure advert ("Flat 50% off... Shop now...
 * T&C apply"). A friend's message with a link, or one mentioning a sale, stays a person's message.
 */
final class PromoDetector {
    private PromoDetector() {}

    enum Sender { PERSON, BUSINESS, NUMBER }

    /** Brands that message people on WhatsApp in India (whole words of the chat's name). */
    private static final Set<String> BRANDS = new HashSet<>(Arrays.asList(
            "zomato", "swiggy", "instamart", "blinkit", "zepto", "bigbasket", "dunzo", "myntra", "ajio", "nykaa", "meesho",
            "flipkart", "amazon", "snapdeal", "shopsy", "tatacliq", "croma", "jiomart", "jio", "airtel", "vodafone", "bsnl",
            "paytm", "phonepe", "gpay", "cred", "mobikwik", "freecharge", "hdfc", "icici", "sbi", "idfc", "indusind",
            "makemytrip", "goibibo", "cleartrip", "yatra", "ixigo", "redbus", "irctc", "abhibus", "easemytrip", "oyo", "agoda",
            "uber", "ola", "rapido", "bookmyshow", "pvr", "inox", "dominos", "domino's", "kfc", "mcdonald's", "mcdonalds",
            "starbucks", "licious", "lenskart", "firstcry", "practo", "pharmeasy", "1mg", "netmeds", "medplus", "unacademy",
            "byju's", "byjus", "vedantu", "upgrad", "dream11", "zerodha", "groww", "upstox", "decathlon", "caratlane",
            "joyalukkas", "pothys", "rmkv", "westside", "zudio", "pantaloons", "lifestyle", "shoppers",
            "uniqlo", "boat", "noise", "dmart", "spencer's", "spencers", "ikea", "pepperfry", "wakefit", "hotstar", "jiocinema",
            "jiohotstar", "netflix", "zee5", "sonyliv", "aha", "spotify", "jiosaavn", "truecaller", "policybazaar", "acko",
            "lic", "urbanclap", "nobroker", "magicbricks", "99acres", "housing.com", "naukri", "olx", "quikr", "justdial", "sulekha", "tataneu", "slice", "niyo", "a2b"));
    /** Words that end (or alone make) a business's name: "Kumar Textiles", "HDFC Bank", "Zomato Offers". */
    private static final Set<String> BUSINESS_WORDS = new HashSet<>(Arrays.asList(
            "bank", "banking", "official", "care", "customercare", "support", "helpdesk", "services", "service", "ltd", "limited",
            "pvt", "llp", "inc", "corp", "company", "store", "stores", "shop", "shoppe", "shopping", "mart", "supermarket",
            "hypermarket", "traders", "trading", "textiles", "silks", "sarees", "jewellers", "jewellery", "jewelry", "diamonds",
            "enterprises", "agencies", "agency", "motors", "automobiles", "travels", "tours", "holidays", "airlines", "airways",
            "hotels", "resorts", "restaurant", "restaurants", "bakery", "bakers", "sweets", "foods", "kitchen", "pizza",
            "biryani", "hospital", "hospitals", "clinic", "clinics", "diagnostics", "labs", "pharmacy", "pharma", "medicals",
            "opticals", "academy", "institute", "classes", "coaching", "insurance", "finance", "finserv", "capital",
            "securities", "investments", "loans", "realty", "realtors", "properties", "builders", "developers", "constructions",
            "infra", "technologies", "solutions", "systems", "infotech", "digital", "media", "studios", "events", "salon",
            "spa", "parlour", "boutique", "fashion", "fashions", "collections", "offers", "deals", "discounts", "coupons",
            "rewards", "alerts", "updates", "notifications", "online", "express", "logistics", "courier", "cargo", "india"));
    /** Words that don't decide either way: "Sri", "The", "&". */
    private static final Set<String> NEUTRAL = new HashSet<>(Arrays.asList(
            "the", "of", "and", "&", "sri", "shri", "shree", "new", "my", "by", "co", "app", "team", "pay", "club", "plus", "pro"));

    private static final Pattern[] STRONG = {
            Pattern.compile("\\b\\d{1,2}\\s?%\\s?(?:off|discount|cashback|savings?)\\b"),
            Pattern.compile("\\b(?:up\\s?to|upto|flat|extra|min(?:imum)?)\\s+(?:₹|rs\\.?|inr)?\\s?\\d[\\d,]*\\s?%?\\s*(?:off|discount|cashback)"),
            Pattern.compile("\\b(?:coupon|promo ?code|voucher|use code|apply code)\\b"),
            Pattern.compile("\\bcash ?back\\b"),
            Pattern.compile("\\b(?:reply|send|sms|type)\\s+['\"]?stop\\b|\\bunsubscribe\\b|\\bopt[- ]?out\\b|\\bto stop (?:receiving|these)\\b"),
            Pattern.compile("[*]?\\bt\\s?&\\s?c\\b|\\btnc\\b|\\bterms and conditions apply\\b|\\bconditions apply\\b"),
            Pattern.compile("\\b(?:mega|big|flash|clearance|festive|season|end of season|diwali|pongal|summer|grand|super) sale\\b|\\bsale (?:is )?(?:live|ends|starts)\\b"),
            Pattern.compile("\\b(?:shop|order|book|buy|grab|claim|download|install|subscribe|register|apply|upgrade|recharge|renew|activate|redeem) now\\b"),
            Pattern.compile("\\blimited (?:time|period|stock|offer|seats)\\b|\\bhurry\\b|\\blast (?:day|chance|few hours)\\b|\\bends (?:today|tonight|soon|in)\\b"),
            Pattern.compile("\\b(?:offer|deal|sale) (?:valid|ends|expires)\\b|\\bvalid (?:till|until|upto|up to)\\b"),
            Pattern.compile("\\bpre-?approved\\b|\\binstant (?:loan|credit)\\b|\\bloan (?:offer|upto|up to|of rs)\\b|\\bno[- ]cost emi\\b"),
            Pattern.compile("\\byou(?:'ve| have) won\\b|\\blucky (?:draw|winner)\\b|\\bfree (?:gift|delivery|shipping|trial)\\b"),
            Pattern.compile("\\bdeals? of the day\\b|\\bbest (?:deals|offers|price)\\b|\\blowest price\\b|\\bexclusive (?:offers?|deals?|discounts?)\\b"
                    + "|\\bspecial offers?\\b|\\bnew arrivals\\b|\\brefer (?:and|&) earn\\b"),
            Pattern.compile("தள்ளுபடி|சலுகை|ஆஃபர்")};
    private static final Pattern[] WEAK = {
            Pattern.compile("\\boffers?\\b"), Pattern.compile("\\bdiscount(?:s|ed)?\\b"), Pattern.compile("\\bdeals?\\b"),
            Pattern.compile("\\bsale\\b"), Pattern.compile("\\bfree\\b"), Pattern.compile("(?:₹|\\brs\\.?|\\binr)\\s?\\d"),
            Pattern.compile("\\bemi\\b"), Pattern.compile("\\bcongratulations\\b"), Pattern.compile("\\bexclusive\\b"),
            Pattern.compile("\\bcollection\\b"), Pattern.compile("\\bvisit (?:us|our|your nearest)\\b"), Pattern.compile("\\bclick (?:here|now|the link)\\b|\\btap (?:here|now|the link)\\b"),
            Pattern.compile("இலவசம்")};
    private static final Pattern LINK = Pattern.compile("(?i)\\b(?:https?://|www\\.)\\S+|\\b[a-z0-9-]+\\.(?:com|in|co|io|ly|me|link|app|shop|store)/\\S*");
    /** Link shorteners adverts use. */
    private static final Pattern SHORT_LINK = Pattern.compile("(?i)\\b(?:bit\\.ly|tinyurl\\.com|cutt\\.ly|rb\\.gy|t\\.ly|shorturl\\.at|"
            + "goo\\.gl|is\\.gd|s\\.id|lnkd\\.in|amzn\\.to|fkrt\\.it|myntr\\.it|ajio\\.me|zomato\\.onelink|swig\\.gy|clnk\\.in|wa\\.link)\\b");
    private static final Pattern SHOUT = Pattern.compile("\\b[A-Z]{4,}\\b.*\\b[A-Z]{4,}\\b");
    private static final Pattern PARTY_EMOJI = Pattern.compile("[\\x{1F525}\\x{1F389}\\x{1F381}\\x{1F6CD}\\x{1F4A5}\\x{1F4B0}\\x{1F4B8}\\x{2728}\\x{1F3F7}\\x{23F0}]");
    /** Signs of a person talking: "I", "are you...?", "call me", a greeting that isn't a shop's. */
    private static final Pattern TALK = Pattern.compile(
            "\\b(?:i|i'm|im|i am|i'll|i will|i've|i was|i'd|me|let's|lets|bro|dude|da|di|machan|macha|machi)\\b"
                    + "|\\b(?:are|did|can|could|will|would|have|were|do) (?:you|u)\\b[^.!]*\\?|\\bwhere are you\\b|\\bcall me\\b|\\breached\\b"
                    + "|\\bhow are you\\b|\\b(?:free|coming) (?:now|today|tonight|tomorrow)\\b");
    private static final Pattern GREETING = Pattern.compile("^(?:hi|hey|hello|hii+|heyy+|good morning|gm|good night|gn|anna|akka|amma|appa)\\b");
    private static final Pattern SHOP_TALK = Pattern.compile("\\b(?:order|offer|sale|discount|deal|delivery|account|a/c|payment|bill|policy|booking)\\b");

    /** Decides a chat's kind: person, group or promotion. */
    static Chat.Kind classify(Chat chat) {
        int best = 0;
        boolean talk = false;
        for (Line l : chat.lines) {
            best = Math.max(best, score(l.text));
            talk |= talks(l.text);
        }
        if (chat.group) {
            return dealsName(chat.name) && best >= 2 && !talk ? Chat.Kind.PROMO : Chat.Kind.GROUP;
        }
        switch (sender(chat.name)) {
            case BUSINESS:
                // "Ravi Bank" chatting about dinner is still Ravi.
                if (talk && best < 2) return Chat.Kind.PERSON;
                // A contact saved by trade ("Mani Travels", "Suresh Bank") with a plain message ("Cab at 6") is
                // someone to answer; a brand (Zomato, "HDFC Bank") is always a business.
                return best == 0 && !brand(chat.name) ? Chat.Kind.PERSON : Chat.Kind.PROMO;
            case NUMBER:
                // A stranger: marketing words make it an advert, but a customer asking about a sale is a person.
                if (chat.fromWhatsAppBusiness()) return best >= 4 && !talk ? Chat.Kind.PROMO : Chat.Kind.PERSON;
                return best >= 4 || best >= 2 && !talk ? Chat.Kind.PROMO : Chat.Kind.PERSON;
            default:
                // A saved contact: only a pure advert (a forwarded offer) counts, never a link or a mention of a sale.
                return best >= 4 && !talk ? Chat.Kind.PROMO : Chat.Kind.PERSON;
        }
    }

    /** How much a message reads like marketing: strong signs count 2, weak ones 1, a link 1 (2 for a shortener). */
    static int score(String text) {
        if (text == null || text.isEmpty()) return 0;
        String t = text.toLowerCase(Locale.ROOT);
        int s = 0;
        for (Pattern p : STRONG) if (p.matcher(t).find()) s += 2;
        int weak = 0;
        for (Pattern p : WEAK) if (p.matcher(t).find()) weak++;
        s += Math.min(weak, 3);
        if (SHORT_LINK.matcher(t).find()) s += 2;
        else if (LINK.matcher(t).find()) s += 1;
        if (SHOUT.matcher(text).find()) s += 1;
        Matcher e = PARTY_EMOJI.matcher(text);
        int emoji = 0;
        while (e.find()) emoji++;
        if (emoji >= 2) s += 1;
        return s;
    }

    /** Whether a message sounds like a person talking to the owner. */
    static boolean talks(String text) {
        if (text == null) return false;
        String t = text.toLowerCase(Locale.ROOT).trim();
        if (TALK.matcher(t).find()) return true;
        return GREETING.matcher(t).find() && !SHOP_TALK.matcher(t).find() && score(text) == 0;
    }

    /** Who a one-to-one chat's name says the sender is. */
    static Sender sender(String name) {
        if (ChatBuilder.looksLikeNumber(name)) return Sender.NUMBER;
        String n = ChatBuilder.clean(name).toLowerCase(Locale.ROOT);
        if (n.matches(".*\\b[a-z0-9-]+\\.(?:com|in|co\\.in|net|org)\\b.*")) return Sender.BUSINESS;
        List<String> words = Arrays.asList(n.replaceAll("[^\\p{L}\\p{N}'&.]+", " ").trim().split("\\s+"));
        if (words.isEmpty() || words.get(0).isEmpty()) return Sender.PERSON;
        boolean allBusiness = true;
        boolean anyBusiness = false;
        for (String w : words) {
            boolean brand = BRANDS.contains(w);
            boolean business = BUSINESS_WORDS.contains(w);
            anyBusiness |= brand || business;
            if (!brand && !business && !NEUTRAL.contains(w)) allBusiness = false;
        }
        if (allBusiness && anyBusiness) return Sender.BUSINESS;
        // "Sri Murugan Stores", "Kumar Textiles": a shop's name ends in what it is.
        String last = words.get(words.size() - 1);
        return words.size() >= 2 && BUSINESS_WORDS.contains(last) && !last.equals("india") ? Sender.BUSINESS : Sender.PERSON;
    }

    /**
     * A name made only of brand and business words ("Zomato", "HDFC Bank", "Swiggy Offers") or a web
     * address, as opposed to a person's name followed by a trade ("Mani Travels").
     */
    static boolean brand(String name) {
        String n = ChatBuilder.clean(name).toLowerCase(Locale.ROOT);
        if (n.matches(".*\\b[a-z0-9-]+\\.(?:com|in|co\\.in|net|org)\\b.*")) return true;
        boolean any = false;
        for (String w : n.replaceAll("[^\\p{L}\\p{N}'&.]+", " ").trim().split("\\s+")) {
            boolean b = BRANDS.contains(w) || BUSINESS_WORDS.contains(w);
            if (!b && !NEUTRAL.contains(w)) return false;
            any |= b;
        }
        return any;
    }

    /** Group names like "Big Bazaar Offers" or "Loot Deals". */
    private static boolean dealsName(String name) {
        return name.toLowerCase(Locale.ROOT).matches(".*\\b(?:offers?|deals?|discounts?|sale|coupons?|loot|shopping|promo(?:tion)?s?)\\b.*");
    }
}
