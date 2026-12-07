package com.example.voiceassistant.features.billcheck;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Did I pay the EB bill?": which bill a did-I-pay question names, and the words that mark a
 * payment for it in a bank / UPI / biller SMS (TNEB, TANGEDCO, BESCOM; Indane, HP Gas; ACT, Airtel
 * Xstream...). Pure Java; questions are the normalized English command.
 */
public final class BillKinds {
    private BillKinds() {}

    public static final String ELECTRICITY = "electricity";
    public static final String GAS = "gas";
    public static final String WATER = "water";
    public static final String BROADBAND = "broadband";
    public static final String DTH = "dth";
    public static final String MOBILE = "mobile";
    public static final String CARD = "credit card";
    public static final String RENT = "rent";
    public static final String INSURANCE = "insurance";
    public static final String LOAN = "loan";
    public static final String MAINTENANCE = "maintenance";

    /** {kind, words in a question, words in a payment SMS}; most specific first. */
    private static final String[][] KINDS = {
            {ELECTRICITY, "\\b(?:eb|tneb|tangedco|tnpdcl|bescom|kseb|msedcl|electricity|electric|current|power)\\b|மின்",
                    "\\b(?:tneb\\w*|tangedco|tnpdcl|bescom|kseb|msedcl|mseb|cesc|bses\\w*|tata power|adani electricity|torrent power"
                            + "|apspdcl|tsspdcl|apepdcl|electricity|electric|eb bill|power bill)\\b"},
            {BROADBAND, "\\b(?:broadband|internet|wifi|wi fi|fiber|fibre|fibernet|act|hathway|xstream)\\b",
                    "\\b(?:act ?fibernet|act broadband|atria convergence|hathway|airtel ?(?:xstream|broadband|fiber|fibre)"
                            + "|jio ?(?:fiber|fibre|airfiber)|bsnl ?(?:ftth|broadband|bharat fiber)|excitel|tikona|broadband|fibernet)\\b"},
            {DTH, "\\b(?:dth|tata play|tata sky|sun direct|dish tv|cable tv|tv recharge|cable)\\b",
                    "\\b(?:tata ?play|tata ?sky|tatasky|sun ?direct|dish ?tv|d2h|airtel ?(?:digital|dth)|dth)\\b"},
            {GAS, "\\b(?:gas|lpg|cylinder|indane|hp gas|bharat gas)\\b|கேஸ்|சிலிண்டர்",
                    "\\b(?:indane|hp ?gas|bharat ?gas|bharatgas|lpg|gas cylinder|cylinder|piped gas|mahanagar gas|indraprastha gas"
                            + "|gail gas|gas booking|gas bill)\\b"},
            {WATER, "\\b(?:water|metro water)\\b|தண்ணீர்", "\\b(?:water|cmwssb|metro ?water|bwssb|jal board)\\b"},
            {CARD, "\\b(?:credit card|card bill|cc bill|card dues?|(?:hdfc|icici|sbi|axis|kotak|amex|onecard|rbl|indusind|idfc|hsbc|citi) card)\\b"
                    + "|கிரெடிட் கார்டு", ""},
            {RENT, "\\b(?:rent|house rent)\\b|வாடகை", "\\b(?:rent|house ?rent|nobroker|no broker|rentpay)\\b"},
            {MAINTENANCE, "\\b(?:maintenance|society|association)\\b",
                    "\\b(?:maintenance|society|association|mygate|nobrokerhood|apartment)\\b"},
            {INSURANCE, "\\b(?:insurance|lic|premium|policy)\\b", "\\b(?:lic|insurance|premium|policy)\\b"},
            {LOAN, "\\b(?:emi|loan|emis)\\b|கடன்", "\\b(?:emi|loan)\\b"},
            {MOBILE, "\\b(?:phone|mobile|postpaid|prepaid|recharge|airtel|jio|vi|vodafone|bsnl)\\b|மொபைல்|போன்",
                    "\\b(?:airtel|jio|vodafone|vi|bsnl|postpaid|prepaid|mobile recharge|recharge)\\b"},
    };
    private static final Pattern[] ASKED = new Pattern[KINDS.length];
    private static final Pattern[] PAID = new Pattern[KINDS.length];

    static {
        for (int i = 0; i < KINDS.length; i++) {
            ASKED[i] = Pattern.compile(KINDS[i][1], Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
            PAID[i] = KINDS[i][2].isEmpty() ? null : Pattern.compile(KINDS[i][2], Pattern.CASE_INSENSITIVE);
        }
    }

    /** A credit card bill payment: from the bank ("towards your HDFC credit card") or the card ("payment received"). */
    private static final Pattern CARD_PAYMENT = Pattern.compile("\\b(?:towards|for|to)\\s+(?:your\\s+)?(?:[a-z]+\\s+){0,3}?"
            + "(?:credit\\s*card|cc)\\b|\\bcredit card (?:bill )?payment\\b|\\bcc (?:bill )?payment\\b"
            + "|\\bpayment\\b.{0,40}\\b(?:received|credited)\\b.{0,60}\\bcard\\b|\\bcard\\b.{0,60}\\bpayment\\b.{0,30}\\breceived\\b"
            + "|\\bvia cred\\b|\\bcred club\\b|\\bbbps\\b.{0,40}\\bcredit card\\b", Pattern.CASE_INSENSITIVE);

    /** "did I pay ...", "have I paid ...", "has the ... been paid". */
    private static final Pattern DID_I_PAY = Pattern.compile("^(?:did|have|has) (?:i|we) (?:already |actually |even )?(?:pay|paid)\\b(.*)$"
            + "|^(?:is|was|has) (?:my|the|our|this month's|this months) (.+?) (?:been )?(?:already )?paid\\b.*$"
            + "|^(?:did|has) (?:my|the|our) (.+?) (?:get |been )?paid\\b.*$"
            + "|^(.+?) (?:கட்டினேனா|கட்டிட்டேனா|கட்டியாச்சா|கட்டிவிட்டேனா|கட்டினோமா)\\s*$");
    /** Not a yes/no question about a bill: amounts, reminders, paying someone. */
    private static final Pattern NOT_OURS = Pattern.compile("\\b(?:how much|remind|reminder|when is|when's|due date|set a|note)\\b");
    /** Did I pay a person ("did I pay Ravi back")? Only bills count. */
    private static final Pattern BILL_WORDS = Pattern.compile("\\b(?:bill|bills|rent|emi|premium|recharge|dues?|maintenance|"
            + "subscription|insurance|charges?|cylinder|payment)\\b|பில்|வாடகை");

    /** "did I pay with my credit card": how, not which bill. */
    private static final Pattern PAID_WITH = Pattern.compile("\\b(?:with|using|by|via|through) (?:my |the |a )?(?:\\w+ )?"
            + "(?:credit card|card|upi|cash|gpay|phonepe|paytm)\\b");

    /** The bill a did-I-pay question asks about, or null when it isn't one. */
    public static String asked(String command) {
        if (command == null) return null;
        String c = command.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        if (NOT_OURS.matcher(c).find()) return null;
        Matcher m = DID_I_PAY.matcher(c);
        if (!m.matches()) return null;
        String rest = "";
        for (int i = 1; i <= m.groupCount(); i++) if (m.group(i) != null) rest = m.group(i);
        if (rest.trim().isEmpty() || PAID_WITH.matcher(rest).find()) return null;
        String kind = kindIn(rest);
        if (kind == null) return null;
        // "did I pay for gas" / "did I pay the rent" name the bill without saying "bill".
        boolean selfNaming = kind.equals(RENT) || kind.equals(GAS) || kind.equals(LOAN) || kind.equals(INSURANCE)
                || kind.equals(MAINTENANCE) || kind.equals(CARD);
        if (!selfNaming && !BILL_WORDS.matcher(rest).find()) return null;
        return kind;
    }

    /** The first bill kind named in some words, or null. */
    static String kindIn(String words) {
        for (int i = 0; i < KINDS.length; i++) {
            if (ASKED[i].matcher(words).find()) return KINDS[i][0];
        }
        return null;
    }

    /** Whether a payment SMS (lower-case text plus payee) is for this kind of bill. */
    public static boolean pays(String kind, String haystack) {
        if (haystack == null || haystack.isEmpty()) return false;
        if (CARD.equals(kind)) return CARD_PAYMENT.matcher(haystack).find();
        // A card bill payment is never another bill ("Airtel Axis credit card").
        if (CARD_PAYMENT.matcher(haystack).find()) return false;
        for (int i = 0; i < KINDS.length; i++) {
            if (!KINDS[i][0].equals(kind)) continue;
            if (PAID[i] == null || !PAID[i].matcher(haystack).find()) return false;
            if (MOBILE.equals(kind)) {
                // "Airtel Xstream" is broadband, "Airtel digital TV" is DTH.
                return !paysAs(BROADBAND, haystack) && !paysAs(DTH, haystack);
            }
            return true;
        }
        return false;
    }

    private static boolean paysAs(String kind, String haystack) {
        for (int i = 0; i < KINDS.length; i++) {
            if (KINDS[i][0].equals(kind)) return PAID[i] != null && PAID[i].matcher(haystack).find();
        }
        return false;
    }

    /** How to say the bill: "electricity bill", "rent", "credit card bill". */
    public static String label(String kind, boolean ta) {
        switch (kind) {
            case ELECTRICITY: return ta ? "மின்சார பில்" : "electricity bill";
            case GAS: return ta ? "கேஸ் பில்" : "gas bill";
            case WATER: return ta ? "தண்ணீர் பில்" : "water bill";
            case BROADBAND: return ta ? "இன்டர்நெட் பில்" : "broadband bill";
            case DTH: return ta ? "DTH ரீசார்ஜ்" : "DTH recharge";
            case MOBILE: return ta ? "மொபைல் பில்" : "phone bill";
            case CARD: return ta ? "கிரெடிட் கார்டு பில்" : "credit card bill";
            case RENT: return ta ? "வாடகை" : "rent";
            case INSURANCE: return ta ? "காப்பீட்டுத் தொகை" : "insurance premium";
            case LOAN: return ta ? "கடன் EMI" : "loan EMI";
            case MAINTENANCE: return ta ? "மெயின்டனன்ஸ் கட்டணம்" : "maintenance";
            default: return kind;
        }
    }

    /** The bill-due scanner's name for this kind ("" when it has none). */
    static String billDueKind(String kind) {
        switch (kind) {
            case ELECTRICITY: case BROADBAND: case DTH: case WATER: case GAS: case INSURANCE: case MOBILE:
                return kind;
            case CARD: return com.example.voiceassistant.features.billdue.Billers.CARD;
            case LOAN: return "loan";
            default: return "";
        }
    }
}
