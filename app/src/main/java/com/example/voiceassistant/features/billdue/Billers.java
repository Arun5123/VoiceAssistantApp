package com.example.voiceassistant.features.billdue;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Which kind of bill a message or a question is about: "TNEB", "EB", "current bill" and
 * "electricity" are all the electricity bill; "Airtel", "Jio" and "postpaid" the mobile bill. Pure Java.
 */
public final class Billers {
    private Billers() {}

    public static final String ELECTRICITY = "electricity";
    public static final String CARD = "credit card";

    /** Canonical name and its aliases, most specific first ("airtel broadband" is broadband, not mobile). */
    private static final String[][] GROUPS = {
            {ELECTRICITY, "electricity", "electric", "eb", "tneb", "tangedco", "tnpdcl", "bescom", "kseb", "msedcl",
                    "power bill", "eb bill", "மின்சார"},
            {"broadband", "broadband", "internet", "wifi", "wi fi", "fibernet", "fiber", "fibre", "act fibernet", "hathway"},
            {"dth", "dth", "tata play", "tata sky", "tatasky", "sun direct", "dish tv", "d2h", "digital tv", "cable tv"},
            {"water", "water", "metro water", "metrowater", "cmwssb", "தண்ணீர்"},
            {"gas", "gas", "lpg", "indane", "hp gas", "bharat gas", "piped gas", "cylinder"},
            {"insurance", "insurance", "lic", "policy premium", "premium due", "renewal premium"},
            {CARD, "credit card", "creditcard", "card", "கிரெடிட் கார்டு", "கார்டு"},
            {"loan", "loan", "emi", "கடன்"},
            {"mobile", "mobile", "phone", "postpaid", "airtel", "jio", "vi", "vodafone", "bsnl", "மொபைல்", "போன்"},
    };
    private static final Pattern[] PATTERNS = new Pattern[GROUPS.length];

    static {
        for (int i = 0; i < GROUPS.length; i++) {
            StringBuilder sb = new StringBuilder();
            for (int j = 1; j < GROUPS[i].length; j++) {
                if (sb.length() > 0) sb.append('|');
                String w = GROUPS[i][j];
                boolean ascii = w.chars().allMatch(ch -> ch < 128);
                sb.append(ascii ? "\\b" + Pattern.quote(w) + "\\b" : Pattern.quote(w));
            }
            PATTERNS[i] = Pattern.compile(sb.toString(), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        }
    }

    /** The canonical bill type named in {@code text} ("electricity", "credit card", "mobile"...), or "". */
    public static String canonical(String text) {
        if (text == null || text.isEmpty()) return "";
        for (int i = 0; i < GROUPS.length; i++) {
            if (PATTERNS[i].matcher(text).find()) return GROUPS[i][0];
        }
        return "";
    }

    /**
     * Words in a message that aren't the bill's type: how to pay ("pay using credit card or UPI",
     * "via mobile banking") and cards that aren't credit cards ("SIM card", "debit card").
     */
    private static final Pattern NOT_THE_BILL = Pattern.compile("(?i)\\b(?:sim|debit|atm|aadhaa?r|pan|ration|gift|voter|id)\\s*cards?\\b"
            + "|\\b(?:by|using|via|through|with|or|and)\\s+(?:your\\s+|a\\s+|any\\s+)?(?:credit\\s*(?:/|or)\\s*debit\\s+cards?"
            + "|debit\\s*(?:/|or)\\s*credit\\s+cards?|credit\\s+cards?|cards?|net\\s*banking|upi|mobile\\s+banking|mobile\\s+app"
            + "|phone\\s*banking|wallets?)\\b");

    /** The bill type an SMS is about, ignoring how it says to pay ("Airtel bill... pay by credit card" is mobile). */
    public static String ofMessage(String body) {
        if (body == null || body.isEmpty()) return "";
        return canonical(NOT_THE_BILL.matcher(body).replaceAll(" "));
    }

    /** "VM-TNEBLT-S" -> "TNEBLT": the sender id without the operator prefix and route suffix. */
    public static String senderCore(String sender) {
        if (sender == null) return "";
        StringBuilder sb = new StringBuilder();
        for (String part : sender.toUpperCase(Locale.ROOT).split("-")) {
            if (part.length() >= 3) sb.append(part);
        }
        return sb.length() == 0 ? sender.toUpperCase(Locale.ROOT).trim() : sb.toString();
    }

    /** Spoken name of a canonical bill type in Tamil ("மின்சார"), or the name itself. */
    public static String tamilName(String canonical) {
        switch (canonical) {
            case ELECTRICITY: return "மின்சார";
            case CARD: return "கிரெடிட் கார்டு";
            case "mobile": return "மொபைல்";
            case "broadband": return "இன்டர்நெட்";
            case "water": return "தண்ணீர்";
            case "gas": return "கேஸ்";
            case "loan": return "கடன் EMI";
            case "insurance": return "காப்பீடு";
            case "dth": return "DTH";
            default: return canonical;
        }
    }

    private static final Pattern QUERY = Pattern.compile(
            "(?i)\\b(?:my|the|our)\\s+(.+?)\\s+(?:bill|bills|payment|due date|dues?)\\b");

    /**
     * The bill a question names: "when is my credit card bill due" -> "credit card"; "when is my
     * airtel bill due" -> "mobile". Returns the raw words when they aren't a known type ("hdfc"), "" for none.
     */
    public static String fromQuestion(String command) {
        if (command == null) return "";
        // People call the electricity bill the "current bill" (கரண்ட் பில்); messages never do.
        command = command.replaceAll("(?i)\\bcurrent bill\\b|கரண்ட் பில்", "electricity bill");
        String canon = canonical(command);
        if (!canon.isEmpty()) return canon;
        Matcher m = QUERY.matcher(command);
        if (m.find()) {
            String words = m.group(1).replaceAll("(?i)\\b(next|upcoming|monthly|this|month's|months|bills?|any|all|pending|due|date|dates|for|of|my|the|our|to|i|do|have|is|a|an|what|when|pay|payment)\\b", " ")
                    .replaceAll("\\s+", " ").trim();
            if (!words.isEmpty() && words.split("\\s+").length <= 3) return words.toLowerCase(Locale.ROOT);
        }
        return "";
    }
}
