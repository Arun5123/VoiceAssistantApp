package com.example.voiceassistant.features.ledger;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Which bank or wallet sent a message: from the sender header ("VM-HDFCBK-S") or, failing that, the words. Pure Java. */
final class Banks {
    private Banks() {}

    /** Header fragment -> bank name; first hit wins, so the specific ones ("SBICRD") come before the general ("SBI"). */
    private static final String[][] HEADERS = {
            {"SBICRD", "SBI"}, {"SBICARD", "SBI"}, {"HDFC", "HDFC"}, {"ICICI", "ICICI"}, {"SBIINB", "SBI"}, {"SBMSMS", "SBI"},
            {"CBSSBI", "SBI"}, {"SBIPSG", "SBI"}, {"SBIUPI", "SBI"}, {"SBIBNK", "SBI"}, {"SBI", "SBI"}, {"AXIS", "Axis"}, {"KOTAK", "Kotak"},
            {"IOBCHN", "IOB"}, {"IOBBNK", "IOB"}, {"IOB", "IOB"}, {"INDBNK", "Indian Bank"}, {"INDIAN", "Indian Bank"},
            {"CANBNK", "Canara"}, {"CANARA", "Canara"}, {"PNBSMS", "PNB"}, {"PNB", "PNB"}, {"BOBSMS", "Bank of Baroda"},
            {"BOBTRN", "Bank of Baroda"}, {"BARODA", "Bank of Baroda"}, {"UBOI", "Union Bank"}, {"UNIONB", "Union Bank"},
            {"YESBNK", "Yes Bank"}, {"YESBK", "Yes Bank"}, {"IDFCFB", "IDFC First"}, {"IDFC", "IDFC First"}, {"INDUSB", "IndusInd"},
            {"INDUS", "IndusInd"}, {"FEDBNK", "Federal"}, {"FEDERL", "Federal"}, {"AUBANK", "AU"}, {"PYTMPB", "Paytm"}, {"PAYTMB", "Paytm"},
            {"PYTM", "Paytm"}, {"PAYTM", "Paytm"}, {"PHONPE", "PhonePe"}, {"PHNPE", "PhonePe"}, {"JUPITR", "Jupiter"}, {"AMEXIN", "Amex"},
            {"AMEX", "Amex"}, {"CITIBK", "Citi"}, {"CITI", "Citi"}, {"HSBC", "HSBC"}, {"SCBANK", "Standard Chartered"}, {"SCBNK", "Standard Chartered"},
            {"RBLBNK", "RBL"}, {"RBLBK", "RBL"}, {"BANDHN", "Bandhan"}, {"KARBNK", "Karnataka Bank"}, {"CSBBNK", "CSB"}, {"TMBANK", "TMB"},
            {"TMBBNK", "TMB"}, {"SIBSMS", "South Indian Bank"}, {"CUBANK", "City Union"}, {"KVBANK", "Karur Vysya"}, {"KVBBNK", "Karur Vysya"},
            {"IDBIBK", "IDBI"}, {"IDBI", "IDBI"}, {"UCOBNK", "UCO"}, {"CBOI", "Central Bank"}, {"CENTBK", "Central Bank"}, {"BOIIND", "Bank of India"},
            {"MAHABK", "Bank of Maharashtra"}, {"ONECRD", "OneCard"}, {"SLICEB", "Slice"}, {"AIRPAY", "Airtel Payments"}, {"APBLTD", "Airtel Payments"},
            {"MOBIKW", "MobiKwik"}, {"FRCHRG", "Freecharge"}, {"AMZPAY", "Amazon Pay"},
    };

    private static final Pattern WORDS = Pattern.compile("(?i)\\b(hdfc|icici|state bank of india|state bank|sbi|axis|kotak|yes bank|indusind|idfc(?: first)?|"
            + "rbl|au small finance|hsbc|citi(?:bank)?|amex|american express|bank of baroda|pnb|punjab national|canara|indian bank|iob|"
            + "indian overseas|union bank|federal bank|onecard|one card|paytm payments bank|paytm|phonepe|amazon pay|airtel payments|jupiter|"
            + "fi money|karnataka bank|south indian bank|tmb|tamilnad mercantile|city union|karur vysya|idbi|bandhan|standard chartered|mobikwik|freecharge)\\b");

    /** "VM-HDFCBK-S" -> "HDFCBK"; "" for a phone number or nothing. */
    static String header(String sender) {
        if (sender == null) return "";
        String s = sender.trim().toUpperCase(Locale.ROOT);
        if (s.isEmpty() || isPhone(s)) return "";
        if (s.matches("^[A-Z]{2}-.+")) s = s.substring(3);
        s = s.replaceAll("-[A-Z]$", "");
        return s.replaceAll("[^A-Z0-9]", "");
    }

    /** The one-letter DLT category after the header ("-P" promotional, "-S" service, "-T" transactional, "-G" government), or ' '. */
    static char category(String sender) {
        if (sender == null) return ' ';
        Matcher m = Pattern.compile("(?i)^[A-Z]{2}-[A-Z0-9]{3,9}-([A-Z])$").matcher(sender.trim());
        return m.find() ? Character.toUpperCase(m.group(1).charAt(0)) : ' ';
    }

    static boolean isPhone(String sender) {
        return sender != null && sender.replaceAll("[\\s+()\\-]", "").matches("\\d{6,}");
    }

    static String fromHeader(String sender) {
        String h = header(sender);
        if (h.isEmpty()) return "";
        for (String[] e : HEADERS) if (h.contains(e[0])) return e[1];
        return "";
    }

    /** App/wallet headers that report payments across multiple underlying bank accounts. */
    static boolean isPaymentApp(String bank) {
        return "Paytm".equals(bank) || "PhonePe".equals(bank) || "Amazon Pay".equals(bank)
                || "MobiKwik".equals(bank) || "Freecharge".equals(bank);
    }

    public static String fromWords(String body) {
        if (body == null) return "";
        Matcher m = WORDS.matcher(body);
        if (!m.find()) return "";
        return canonical(m.group(1));
    }

    private static final Pattern NEAR_ACCOUNT = Pattern.compile("(?i)\\b(hdfc|icici|state bank of india|state bank|sbi|axis|kotak|yes bank|indusind|idfc(?: first)?|"
            + "rbl|hsbc|citi(?:bank)?|amex|american express|bank of baroda|pnb|canara|indian bank|iob|union bank|federal bank|onecard|"
            + "paytm payments bank|paytm|phonepe|karnataka bank|south indian bank|tmb|city union|karur vysya|idbi|bandhan|standard chartered)\\s+(?:bank\\s+)?"
            + "(?:a/?c|acct?|account|(?:credit |debit )?card|wallet)\\b");

    /** The bank named right before "a/c", "card" or "account" ("debited from HDFC Bank A/c XX1234"): it is the account's bank even when an app sent the SMS. */
    static String nearAccount(String body) {
        if (body == null) return "";
        Matcher m = NEAR_ACCOUNT.matcher(body);
        if (m.find()) return canonical(m.group(1));
        m = BANK_LABEL.matcher(body);
        if (m.find()) return canonical(m.group(1) != null ? m.group(1) : m.group(2));
        return "";
    }

    /** "Bank: HDFC XX1234" and "HDFC Bank XX1234". */
    private static final Pattern BANK_LABEL = Pattern.compile("(?i)\\bbank\\s*[:\\-]\\s*(hdfc|icici|sbi|state bank|axis|kotak|yes bank|indusind|idfc|canara|indian bank|iob|pnb|union bank|federal|tmb)\\b"
            + "|\\b(hdfc|icici|sbi|axis|kotak|yes|indusind|idfc|canara|iob|pnb|union|federal|tmb)\\s+bank\\s+(?:[x*]{1,}\\d{3,4})\\b");

    /** The sender header first (it cannot name the payee's bank by accident), then the words. */
    static String bank(String sender, String body) {
        String h = fromHeader(sender);
        return h.isEmpty() ? fromWords(body) : h;
    }

    private static String canonical(String raw) {
        switch (raw.toLowerCase(Locale.ROOT)) {
            case "hdfc": return "HDFC";
            case "icici": return "ICICI";
            case "state bank of india": case "state bank": case "sbi": return "SBI";
            case "axis": return "Axis";
            case "kotak": return "Kotak";
            case "yes bank": return "Yes Bank";
            case "indusind": return "IndusInd";
            case "idfc": case "idfc first": return "IDFC First";
            case "rbl": return "RBL";
            case "au small finance": return "AU";
            case "hsbc": return "HSBC";
            case "citi": case "citibank": return "Citi";
            case "amex": case "american express": return "Amex";
            case "bank of baroda": return "Bank of Baroda";
            case "pnb": case "punjab national": return "PNB";
            case "canara": return "Canara";
            case "indian bank": return "Indian Bank";
            case "iob": case "indian overseas": return "IOB";
            case "union bank": return "Union Bank";
            case "federal bank": return "Federal";
            case "onecard": case "one card": return "OneCard";
            case "paytm payments bank": case "paytm": return "Paytm";
            case "phonepe": return "PhonePe";
            case "amazon pay": return "Amazon Pay";
            case "airtel payments": return "Airtel Payments";
            case "jupiter": return "Jupiter";
            case "fi money": return "Fi";
            case "karnataka bank": return "Karnataka Bank";
            case "south indian bank": return "South Indian Bank";
            case "tmb": case "tamilnad mercantile": return "TMB";
            case "city union": return "City Union";
            case "karur vysya": return "Karur Vysya";
            case "idbi": return "IDBI";
            case "bandhan": return "Bandhan";
            case "standard chartered": return "Standard Chartered";
            case "mobikwik": return "MobiKwik";
            case "freecharge": return "Freecharge";
            default: return raw;
        }
    }
}
