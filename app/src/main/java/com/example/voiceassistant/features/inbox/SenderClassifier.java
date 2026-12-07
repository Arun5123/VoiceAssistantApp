package com.example.voiceassistant.features.inbox;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Real people, groups the owner is in, or promotional/automated (brands, offers, OTPs and alerts,
 * newsletters, unknown business senders, no-reply emails, SMS sender IDs like "VM-HDFCBK",
 * channels). A friend's message that mentions a sale or has a link stays a person's.
 *
 * <p>The marketing word lists follow features.whatsapp.PromoDetector (batch 6), which is
 * package-private there; features don't depend on each other, so the rules are kept here and extended
 * for SMS, email, Instagram and Teams.
 */
final class SenderClassifier {
    private SenderClassifier() {}

    enum Kind { PERSON, GROUP, PROMO }

    private static final Set<String> BRANDS = new HashSet<>(Arrays.asList(
            "zomato", "swiggy", "instamart", "blinkit", "zepto", "bigbasket", "dunzo", "myntra", "ajio", "nykaa", "meesho",
            "flipkart", "amazon", "snapdeal", "shopsy", "tatacliq", "croma", "jiomart", "jio", "airtel", "vodafone", "vi", "bsnl",
            "paytm", "phonepe", "gpay", "cred", "mobikwik", "freecharge", "hdfc", "icici", "sbi", "idfc", "indusind", "axis", "kotak",
            "makemytrip", "goibibo", "cleartrip", "yatra", "ixigo", "redbus", "irctc", "abhibus", "easemytrip", "oyo", "agoda",
            "uber", "ola", "rapido", "bookmyshow", "pvr", "inox", "dominos", "domino's", "kfc", "mcdonald's", "mcdonalds",
            "starbucks", "licious", "lenskart", "firstcry", "practo", "pharmeasy", "1mg", "netmeds", "medplus", "unacademy",
            "byju's", "byjus", "vedantu", "upgrad", "dream11", "zerodha", "groww", "upstox", "decathlon", "caratlane",
            "joyalukkas", "pothys", "rmkv", "westside", "zudio", "pantaloons", "uniqlo", "boat", "dmart", "ikea", "pepperfry",
            "wakefit", "hotstar", "jiocinema", "jiohotstar", "netflix", "zee5", "sonyliv", "spotify", "jiosaavn", "truecaller",
            "policybazaar", "acko", "lic", "nobroker", "magicbricks", "99acres", "naukri", "olx", "quikr", "justdial", "tataneu",
            "google", "youtube", "linkedin", "facebook", "instagram", "meta", "twitter", "x", "quora", "medium", "substack",
            "microsoft", "outlook", "office", "teams", "apple", "samsung", "github", "slack", "zoom", "canva", "coursera",
            "udemy", "pinterest", "reddit", "indeed", "glassdoor", "dropbox", "paypal", "booking.com", "airbnb", "swiggy one",
            "workflows", "approvals", "power automate", "copilot", "polly", "forms", "planner", "telegram", "whatsapp",
            "channel", "bot", "newsletter", "digest"));
    private static final Set<String> BUSINESS_WORDS = new HashSet<>(Arrays.asList(
            "bank", "banking", "official", "care", "customercare", "support", "helpdesk", "services", "service", "ltd", "limited",
            "pvt", "llp", "inc", "corp", "company", "store", "stores", "shop", "shoppe", "shopping", "mart", "supermarket",
            "traders", "trading", "textiles", "silks", "sarees", "jewellers", "jewellery", "jewelry", "enterprises", "agencies",
            "agency", "motors", "travels", "tours", "holidays", "airlines", "airways", "hotels", "resorts", "restaurant", "bakery",
            "sweets", "foods", "kitchen", "pizza", "biryani", "hospital", "hospitals", "clinic", "clinics", "diagnostics", "labs",
            "pharmacy", "pharma", "medicals", "opticals", "academy", "institute", "classes", "coaching", "insurance", "finance",
            "finserv", "capital", "securities", "investments", "loans", "realty", "properties", "builders", "developers",
            "technologies", "solutions", "systems", "infotech", "digital", "media", "studios", "events", "salon", "spa",
            "boutique", "fashion", "fashions", "collections", "offers", "deals", "discounts", "coupons", "rewards", "alerts",
            "updates", "notifications", "notification", "online", "express", "logistics", "courier", "team", "news", "weekly",
            "daily", "hq", "careers", "jobs", "recruitment", "hr", "billing", "accounts", "security", "noreply", "no-reply",
            "info", "hello", "marketing", "promotions", "community", "membership", "club", "india"));
    private static final Set<String> NEUTRAL = new HashSet<>(Arrays.asList(
            "the", "of", "and", "&", "sri", "shri", "shree", "new", "my", "by", "co", "app", "pay", "plus", "pro", "from", "at", "via"));

    private static final Pattern[] STRONG = {
            Pattern.compile("\\b\\d{1,2}\\s?%\\s?(?:off|discount|cashback|savings?)\\b"),
            Pattern.compile("\\b(?:up\\s?to|upto|flat|extra|min(?:imum)?)\\s+(?:₹|rs\\.?|inr)?\\s?\\d[\\d,]*\\s?%?\\s*(?:off|discount|cashback)"),
            Pattern.compile("\\b(?:coupon|promo ?code|voucher|use code|apply code)\\b"),
            Pattern.compile("\\bcash ?back\\b"),
            Pattern.compile("\\b(?:reply|send|sms|type)\\s+['\"]?stop\\b|\\bunsubscribe\\b|\\bopt[- ]?out\\b|\\bto stop (?:receiving|these)\\b"
                    + "|\\bview (?:it )?in (?:your )?browser\\b|\\bmanage (?:your )?(?:preferences|subscriptions?|email settings)\\b"),
            Pattern.compile("[*]?\\bt\\s?&\\s?c\\b|\\btnc\\b|\\bconditions apply\\b"),
            Pattern.compile("\\b(?:mega|big|flash|clearance|festive|season|end of season|diwali|pongal|summer|grand|super|black friday) sale\\b"
                    + "|\\bsale (?:is )?(?:live|ends|starts)\\b"),
            Pattern.compile("\\b(?:shop|order|book|buy|grab|claim|download|install|subscribe|register|apply|upgrade|recharge|renew|activate|redeem) now\\b"),
            Pattern.compile("\\blimited (?:time|period|stock|offer|seats)\\b|\\bhurry\\b|\\blast (?:day|chance|few hours)\\b|\\bends (?:today|tonight|soon)\\b"),
            Pattern.compile("\\bpre-?approved\\b|\\binstant (?:loan|credit)\\b|\\bno[- ]cost emi\\b"),
            Pattern.compile("\\byou(?:'ve| have) won\\b|\\blucky (?:draw|winner)\\b|\\bfree (?:gift|delivery|shipping|trial)\\b"),
            Pattern.compile("\\bdeals? of the day\\b|\\bbest (?:deals|offers|price)\\b|\\bexclusive (?:offers?|deals?)\\b|\\bspecial offers?\\b"
                    + "|\\bnew arrivals\\b|\\brefer (?:and|&) earn\\b|\\bweekly (?:digest|newsletter|roundup)\\b|\\bthis week in\\b"),
            Pattern.compile("தள்ளுபடி|சலுகை|ஆஃபர்")};
    private static final Pattern[] WEAK = {
            Pattern.compile("\\boffers?\\b"), Pattern.compile("\\bdiscount(?:s|ed)?\\b"), Pattern.compile("\\bdeals?\\b"),
            Pattern.compile("\\bsale\\b"), Pattern.compile("\\bfree\\b"), Pattern.compile("(?:₹|\\brs\\.?|\\binr)\\s?\\d"),
            Pattern.compile("\\bemi\\b"), Pattern.compile("\\bcongratulations\\b"), Pattern.compile("\\bexclusive\\b"),
            Pattern.compile("\\bnewsletter\\b"), Pattern.compile("\\bwebinar\\b"), Pattern.compile("\\bclick (?:here|now|the link)\\b"),
            Pattern.compile("இலவசம்")};
    private static final Pattern SHORT_LINK = Pattern.compile("(?i)\\b(?:bit\\.ly|tinyurl\\.com|cutt\\.ly|rb\\.gy|t\\.ly|goo\\.gl|is\\.gd"
            + "|amzn\\.to|fkrt\\.it|myntr\\.it|swig\\.gy|clnk\\.in|wa\\.link|i\\.sbi|hdfcbk\\.io)\\b");
    private static final Pattern LINK = Pattern.compile("(?i)\\b(?:https?://|www\\.)\\S+");
    /** One-time codes, bank and delivery alerts: automated, never a person. */
    private static final Pattern AUTOMATED = Pattern.compile(
            "\\b(?:otp|one[- ]time password|verification code|security code|login code|is your (?:\\w+ )?code|do not share"
                    + "|never share (?:this|your)|a/c (?:no|x+)|acct x+|debited|credited|avl bal|available balance|txn|transaction of"
                    + "|your order (?:has been|is|was)|out for delivery|has been (?:shipped|delivered|dispatched)|track your"
                    + "|e-?statement|payment (?:of|received)|bill (?:of|is) (?:rs|₹|inr)|due date|recharge (?:of|successful)"
                    + "|data (?:pack|balance)|ticket (?:no|confirmed)|pnr\\b|booking (?:id|confirmed))");
    /** Signs of a person talking to the owner. */
    private static final Pattern TALK = Pattern.compile(
            "\\b(?:i|i'm|im|i am|i'll|i will|i've|i was|i'd|me|let's|lets|bro|dude|da|di|machan|macha|machi|dear|buddy)\\b"
                    + "|\\b(?:are|did|can|could|will|would|have|were|do) (?:you|u)\\b[^.!]*\\?|\\bwhere are you\\b|\\bcall me\\b|\\breached\\b"
                    + "|\\bhow are you\\b|\\b(?:free|coming) (?:now|today|tonight|tomorrow)\\b");
    /** SMS sender IDs: "VM-HDFCBK", "AX-AMAZON-S", "JD-JIOINF", a 5–6 digit short code, "HDFCBK". */
    private static final Pattern SMS_HEADER = Pattern.compile("^(?:[A-Z]{2}-[A-Z0-9]{3,9}(?:-[A-Z])?|\\d{5,6}|[A-Z]{6})$");
    private static final Pattern NO_REPLY = Pattern.compile(
            "(?i)(?:^|[^a-z])(?:no-?reply|do-?not-?reply|donotreply|newsletters?|news|notifications?|notify|alerts?|updates?|info|hello"
                    + "|marketing|promo(?:tions)?|offers|deals|mailer|digest|support|help|team|billing|accounts?|receipts?|orders?"
                    + "|bounce|feedback|care|service|admin|security|jobs|careers|editor|community|members?)@");
    private static final Pattern DEALS_NAME = Pattern.compile(
            "(?i).*\\b(?:offers?|deals?|discounts?|sale|coupons?|loot|shopping|promo(?:tion)?s?|jobs?|updates|news|alerts)\\b.*");

    /** What kind of chat or email the row is; {@code messages} are the latest ones read from the chat (may be empty). */
    static Kind classify(InboxApp app, ListRow row, List<String> messages) {
        StringBuilder all = new StringBuilder(row.preview);
        if (row.subject != null) all.append(' ').append(row.subject);
        if (messages != null) for (String m : messages) all.append(' ').append(m);
        String text = all.toString();
        int score = score(text);
        boolean talk = talks(text);
        String name = row.title;
        if (row.title.endsWith("(channel)")) return Kind.PROMO;
        if (isAutomated(text) && !row.group) return Kind.PROMO;
        if (app.email) return emailKind(row, score, talk);
        if (app == InboxApp.MESSAGES && SMS_HEADER.matcher(name.trim()).matches()) return Kind.PROMO;
        if (row.group) return DEALS_NAME.matcher(name).matches() && !talk ? Kind.PROMO : Kind.GROUP;
        switch (sender(name)) {
            case BUSINESS:
                return talk && score < 2 ? Kind.PERSON : Kind.PROMO;
            case NUMBER:
                return score >= 4 || score >= 2 && !talk ? Kind.PROMO : Kind.PERSON;
            default:
                return score >= 4 && !talk ? Kind.PROMO : Kind.PERSON;
        }
    }

    private static Kind emailKind(ListRow row, int score, boolean talk) {
        String address = row.address == null ? "" : row.address;
        if (NO_REPLY.matcher(address).find()) return Kind.PROMO;
        if (score >= 2 && !talk) return Kind.PROMO;
        Sender s = sender(row.title);
        if (s == Sender.BUSINESS) return talk && score == 0 ? Kind.PERSON : Kind.PROMO;
        if (score >= 4) return Kind.PROMO;
        return row.group ? Kind.GROUP : Kind.PERSON;
    }

    static boolean isAutomated(String text) {
        return text != null && AUTOMATED.matcher(text.toLowerCase(Locale.ROOT)).find();
    }

    /** How much a text reads like marketing: strong signs 2, weak ones 1 (at most 3), a link 1, a shortener 2. */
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
        return s;
    }

    static boolean talks(String text) {
        return text != null && TALK.matcher(text.toLowerCase(Locale.ROOT)).find();
    }

    enum Sender { PERSON, BUSINESS, NUMBER }

    static Sender sender(String name) {
        if (ScreenWords.looksLikeNumber(name)) return Sender.NUMBER;
        String n = ScreenWords.clean(name).toLowerCase(Locale.ROOT);
        if (n.matches(".*\\b[a-z0-9-]+\\.(?:com|in|co\\.in|net|org|io)\\b.*")) return Sender.BUSINESS;
        String[] words = n.replaceAll("[^\\p{L}\\p{N}'&.-]+", " ").trim().split("\\s+");
        if (words.length == 0 || words[0].isEmpty()) return Sender.PERSON;
        boolean allBusiness = true;
        boolean anyBusiness = false;
        for (String w : words) {
            boolean brand = BRANDS.contains(w);
            boolean business = BUSINESS_WORDS.contains(w);
            anyBusiness |= brand || business;
            if (!brand && !business && !NEUTRAL.contains(w)) allBusiness = false;
        }
        if (allBusiness && anyBusiness) return Sender.BUSINESS;
        if (words.length >= 2 && BRANDS.contains(words[0])) return Sender.BUSINESS; // "Amazon Pay India", "Swiggy One"
        String last = words[words.length - 1];
        return words.length >= 2 && BUSINESS_WORDS.contains(last) && !last.equals("india") ? Sender.BUSINESS : Sender.PERSON;
    }
}
