package com.example.voiceassistant.features.expenses;

import com.example.voiceassistant.features.money.Categories;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Spending categories for bank payments, guessed from the merchant name ("BHARAT PETROLEUM" is
 * fuel, "SWIGGY INSTAMART" groceries, "ZOMATO" food). Falls back to the expense tracker's
 * {@link Categories} keywords, then to "other". Pure Java.
 */
public final class SpendCategories {
    private SpendCategories() {}

    public static final String FOOD = Categories.FOOD;
    public static final String FUEL = "fuel";
    public static final String SHOPPING = Categories.SHOPPING;
    public static final String GROCERIES = Categories.GROCERIES;
    public static final String TRAVEL = Categories.TRAVEL;
    public static final String BILLS = Categories.BILLS;
    public static final String TRANSFERS = "transfers";
    public static final String CASH = "cash";
    public static final String HEALTH = Categories.HEALTH;
    public static final String ENTERTAINMENT = Categories.ENTERTAINMENT;
    public static final String EDUCATION = Categories.EDUCATION;
    public static final String INVESTMENTS = Categories.INVESTMENTS;
    public static final String FEES = Categories.FEES;
    public static final String OTHER = Categories.OTHER;

    /** Checked in this order: "Swiggy Instamart" is groceries before "Swiggy" is food, "Amazon Prime" entertainment before shopping. */
    private static final Map<String, Pattern> MERCHANTS = new LinkedHashMap<>();

    static {
        MERCHANTS.put(GROCERIES, words("instamart", "bigbasket", "big basket", "bbnow", "blinkit", "grofers", "zepto",
                "dmart", "d mart", "avenue supermarts", "reliance fresh", "reliance smart", "smart bazaar", "jiomart",
                "more retail", "more supermarket", "spencer", "spencers", "nilgiris", "natures basket", "ratnadeep",
                "metro cash", "supermarket", "super market", "hypermarket", "grocery", "groceries", "kirana",
                "provision", "provisions", "vegetables", "vegetable", "fruits", "aavin", "dairy", "country delight",
                "milkbasket", "departmental store"));
        MERCHANTS.put(FUEL, words("petrol", "diesel", "fuel", "fuels", "hpcl", "hindustan petroleum", "bpcl",
                "bharat petroleum", "iocl", "indian oil", "indianoil", "shell", "nayara", "jio bp", "jio-bp",
                "reliance bp", "filling station", "petro", "cng"));
        MERCHANTS.put(ENTERTAINMENT, words("netflix", "hotstar", "disney", "spotify", "bookmyshow", "book my show",
                "pvr", "inox", "prime video", "amazon prime", "youtube", "zee5", "sonyliv", "jiocinema", "gaana",
                "apple music", "playstation", "steam", "cinemas", "theatre"));
        MERCHANTS.put(TRAVEL, words("uber", "ola", "olacabs", "ola cabs", "rapido", "irctc", "redbus", "makemytrip",
                "make my trip", "goibibo", "cleartrip", "yatra", "ixigo", "indigo", "interglobe", "air india", "vistara",
                "spicejet", "akasa", "metro rail", "cmrl", "bmrcl", "dmrc", "fastag", "toll", "parking", "namma yatri",
                "blusmart", "railway", "railways", "travels", "tours", "airlines", "airways"));
        MERCHANTS.put(FOOD, words("swiggy", "zomato", "dominos", "domino", "mcdonalds", "mcdonald", "kfc", "pizza hut",
                "burger king", "subway", "starbucks", "cafe coffee day", "ccd", "haldiram", "haldirams",
                "saravana bhavan", "sangeetha", "a2b", "adyar ananda bhavan", "anjappar", "thalappakatti", "restaurant",
                "restaurants", "cafe", "bakery", "bakers", "sweets", "biryani", "food", "foods", "eatery", "kitchen",
                "dhaba", "mess", "canteen", "juice", "tea", "chai", "eatsure", "box8", "faasos", "behrouz", "hotel"));
        MERCHANTS.put(HEALTH, words("apollo", "pharmacy", "pharma", "medplus", "medicals", "medical", "1mg", "pharmeasy",
                "netmeds", "hospital", "hospitals", "clinic", "diagnostics", "dental", "healthcare"));
        MERCHANTS.put(BILLS, words("airtel", "jio", "reliance jio", "vodafone", "vi", "bsnl", "tneb", "tangedco",
                "tnpdcl", "bescom", "electricity", "act fibernet", "hathway", "tata play", "tatasky", "tata sky",
                "sun direct", "broadband", "recharge", "lic", "insurance", "premium", "emi", "loan", "indane",
                "bharat gas", "hp gas", "gas", "rent", "maintenance", "municipal", "property tax", "water", "bbps",
                "billdesk", "bill payment"));
        MERCHANTS.put(INVESTMENTS, words("indstocks", "zerodha", "kite", "groww", "upstox", "kuvera", "coin",
                "angel one", "paytm money", "mutual fund", "mf sip", "sip", "ppf", "nps", "sovereign gold"));
        MERCHANTS.put(SHOPPING, words("amazon", "amazon pay", "flipkart", "myntra", "ajio", "nykaa", "meesho",
                "tata cliq", "croma", "reliance digital", "vijay sales", "decathlon", "lifestyle", "westside", "trends",
                "pantaloons", "max fashion", "zudio", "ikea", "lenskart", "firstcry", "snapdeal", "shoppers stop",
                "uniqlo", "tanishq", "jewellers", "jewellery", "textiles", "silks", "pothys", "mall", "fashion",
                "footwear", "electronics"));
    }

    /** Words in a payee that mean a shop or a company, not a person. */
    private static final Pattern BUSINESS = words("store", "stores", "mart", "shop", "shoppe", "enterprises",
            "enterprise", "traders", "trading", "agency", "agencies", "services", "service", "solutions", "pvt", "ltd",
            "limited", "llp", "india", "centre", "center", "company", "co", "corporation", "industries", "associates",
            "bank", "pay", "payments", "online", "technologies", "tech", "retail", "studio", "salon", "works",
            "and sons", "brothers", "hub", "point", "station", "world");

    private static Pattern words(String... list) {
        StringBuilder sb = new StringBuilder();
        for (String w : list) {
            if (sb.length() > 0) sb.append('|');
            sb.append("\\b").append(Pattern.quote(w)).append("\\b");
        }
        return Pattern.compile(sb.toString(), Pattern.CASE_INSENSITIVE);
    }

    /** The category of a payee name, or "" when no keyword knows it. */
    public static String ofMerchant(String merchant) {
        if (merchant == null || merchant.trim().isEmpty()) return "";
        String m = merchant.replace('*', ' ').replace('_', ' ');
        for (Map.Entry<String, Pattern> e : MERCHANTS.entrySet()) {
            if (e.getValue().matcher(m).find()) return e.getKey();
        }
        String general = Categories.of(m);
        if (Categories.OTHER.equals(general)) return "";
        // The tracker files fuel under travel; for bank payments it gets its own category.
        return general;
    }

    /** "Ravi Kumar", "LAKSHMI S": two to four plain words with no shop words. */
    public static boolean looksLikePerson(String name) {
        if (name == null) return false;
        String n = name.trim();
        if (!n.matches("(?i)[a-z]+(?: [a-z.]+){1,3}")) return false;
        return !BUSINESS.matcher(n).find() && ofMerchant(n).isEmpty();
    }

    /** A category the user named ("fuel", "petrol", "food", "transfers", "cash"), or null. */
    public static String fromName(String word) {
        if (word == null) return null;
        String w = word.trim().toLowerCase(Locale.ROOT).replaceAll("^(the|my|on|for) ", "");
        switch (w) {
            case "fuel": case "petrol": case "diesel": case "gas station": case "பெட்ரோல்":
                return FUEL;
            case "transfers": case "transfer": case "money transfers": case "sending money": case "upi transfers":
                return TRANSFERS;
            case "cash": case "atm": case "cash withdrawals": case "withdrawals": case "atm withdrawals":
                return CASH;
            case "travel": case "transport": case "cabs": case "cab": case "taxi":
                return TRAVEL;
            case "eating out": case "food delivery": case "restaurants": case "swiggy and zomato":
                return FOOD;
            case "online shopping": case "clothes":
                return SHOPPING;
            default:
                return Categories.fromName(w);
        }
    }

    /** Spoken name of a category. */
    public static String label(String category, boolean tamil) {
        switch (category) {
            case FUEL: return tamil ? "பெட்ரோல்" : "fuel";
            case TRANSFERS: return tamil ? "பணப் பரிமாற்றம்" : "transfers";
            case CASH: return tamil ? "ATM பணம்" : "cash withdrawals";
            default: return Categories.label(category, tamil);
        }
    }
}
