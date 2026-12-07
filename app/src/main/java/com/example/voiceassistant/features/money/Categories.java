package com.example.voiceassistant.features.money;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Expense categories, guessed from keywords in what the money was spent on. Pure Java. */
public final class Categories {
    private Categories() {}

    public static final String FOOD = "food";
    public static final String TRAVEL = "travel";
    public static final String GROCERIES = "groceries";
    public static final String BILLS = "bills";
    public static final String SHOPPING = "shopping";
    public static final String HEALTH = "health";
    public static final String ENTERTAINMENT = "entertainment";
    public static final String EDUCATION = "education";
    public static final String INVESTMENTS = "investments";
    public static final String FEES = "fees";
    public static final String TRANSFER = "transfer";
    public static final String OTHER = "other";
    public static final String INCOME = "income";

    public static final String[] ALL = {FOOD, TRAVEL, GROCERIES, BILLS, SHOPPING, HEALTH, ENTERTAINMENT,
            EDUCATION, OTHER};

    // Checked in this order: "movie ticket" is entertainment before "ticket" could mean travel,
    // "school fees" education before anything else, "milk" groceries before "tea"-style food words.
    private static final Map<String, Pattern> KEYWORDS = new LinkedHashMap<>();

    static {
        KEYWORDS.put(BILLS, words("electricity", "eb bill", "eb", "current bill", "power bill", "light bill",
                "water bill", "phone bill", "mobile bill", "recharge", "internet", "broadband", "wifi bill",
                "gas cylinder", "gas", "cylinder", "rent", "emi", "dth", "maintenance", "insurance",
                "கரண்ட்", "மின் கட்டணம்", "வாடகை", "ரீசார்ஜ்"));
        KEYWORDS.put(HEALTH, words("medicine", "medicines", "medical", "doctor", "hospital", "pharmacy",
                "tablet", "tablets", "clinic", "dentist", "scan", "மருந்து", "டாக்டர்", "மருத்துவ"));
        KEYWORDS.put(EDUCATION, words("fees", "fee", "book", "books", "course", "tuition", "school", "college",
                "exam", "stationery", "கல்வி", "புத்தக"));
        KEYWORDS.put(ENTERTAINMENT, words("movie", "movies", "cinema", "netflix", "hotstar", "prime video",
                "spotify", "game", "games", "concert", "படம்", "சினிமா"));
        KEYWORDS.put(GROCERIES, words("groceries", "grocery", "vegetables", "vegetable", "veggies", "milk",
                "supermarket", "fruits", "fruit", "rice", "provisions", "provision", "kirana", "eggs",
                "மளிகை", "காய்கறி", "பால்"));
        KEYWORDS.put(FOOD, words("lunch", "dinner", "breakfast", "hotel", "restaurant", "snacks", "snack", "tea",
                "coffee", "swiggy", "zomato", "food", "meal", "meals", "biryani", "juice", "tiffin", "canteen",
                "pizza", "burger", "ice cream", "parotta", "dosa", "சாப்பாடு", "உணவு", "டீ", "காபி", "டிபன்"));
        KEYWORDS.put(TRAVEL, words("petrol", "diesel", "fuel", "bus", "auto", "cab", "taxi", "uber", "ola",
                "rapido", "train", "flight", "metro", "travel", "ticket", "tickets", "toll", "parking",
                "பெட்ரோல்", "பஸ்", "ஆட்டோ", "ரயில்"));
        KEYWORDS.put(SHOPPING, words("clothes", "dress", "dresses", "shirt", "saree", "shopping", "amazon",
                "flipkart", "myntra", "meesho", "shoes", "gift", "gifts", "jewellery", "ஷாப்பிங்", "துணி"));
    }

    private static final Pattern GENERIC_BILL = words("bill", "bills", "பில்");

    private static Pattern words(String... list) {
        StringBuilder sb = new StringBuilder();
        for (String w : list) {
            if (sb.length() > 0) sb.append('|');
            boolean ascii = w.chars().allMatch(ch -> ch < 128);
            // Plurals too: "2 coffees", "shirts".
            sb.append(ascii ? "\\b" + Pattern.quote(w) + "(?:s|es)?\\b" : Pattern.quote(w));
        }
        return Pattern.compile(sb.toString(), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }

    /** The category of an expense description ("lunch" -> food), OTHER when nothing matches. */
    public static String of(String description) {
        if (description == null || description.isEmpty()) return OTHER;
        for (Map.Entry<String, Pattern> e : KEYWORDS.entrySet()) {
            if (e.getValue().matcher(description).find()) return e.getKey();
        }
        // A bare "bill" only counts once nothing more specific ("hotel bill") matched.
        if (GENERIC_BILL.matcher(description).find()) return BILLS;
        String named = fromName(description);
        return named != null ? named : OTHER;
    }

    /** A category the user named in a query ("food", "fuel", "medical"), or null. */
    public static String fromName(String word) {
        if (word == null) return null;
        switch (word.trim().toLowerCase(Locale.ROOT)) {
            case "food": case "foods": case "eating": case "eating out": case "meals": case "உணவு":
                return FOOD;
            case "travel": case "travelling": case "traveling": case "transport": case "transportation":
            case "fuel": case "commute": case "பயணம்":
                return TRAVEL;
            case "groceries": case "grocery": case "மளிகை":
                return GROCERIES;
            case "bills": case "bill": case "utilities": case "utility bills": case "பில்":
                return BILLS;
            case "shopping": case "ஷாப்பிங்":
                return SHOPPING;
            case "health": case "medical": case "healthcare": case "medicines": case "மருத்துவம்":
                return HEALTH;
            case "entertainment": case "fun": case "movies": case "பொழுதுபோக்கு":
                return ENTERTAINMENT;
            case "education": case "studies": case "study": case "கல்வி":
                return EDUCATION;
            case "investments": case "investment": case "sip": case "mutual funds": case "mutual fund": case "முதலீடு":
                return INVESTMENTS;
            case "fees": case "fee": case "charges": case "bank charges": case "late fee": case "கட்டணங்கள்":
                return FEES;
            case "transfer": case "transfers": case "பணப் பரிமாற்றம்":
                return TRANSFER;
            case "other": case "others": case "miscellaneous": case "misc":
                return OTHER;
            default:
                return null;
        }
    }

    public static String label(String category, boolean tamil) {
        if (!tamil) return category;
        switch (category) {
            case FOOD: return "உணவு";
            case TRAVEL: return "பயணம்";
            case GROCERIES: return "மளிகை";
            case BILLS: return "பில்கள்";
            case SHOPPING: return "ஷாப்பிங்";
            case HEALTH: return "மருத்துவம்";
            case ENTERTAINMENT: return "பொழுதுபோக்கு";
            case EDUCATION: return "கல்வி";
            case INVESTMENTS: return "முதலீடு";
            case FEES: return "கட்டணங்கள்";
            case TRANSFER: return "பணப் பரிமாற்றம்";
            case INCOME: return "வருமானம்";
            default: return "மற்றவை";
        }
    }
}
