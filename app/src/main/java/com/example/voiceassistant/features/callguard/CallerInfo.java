package com.example.voiceassistant.features.callguard;

import java.util.HashMap;
import java.util.Map;

/**
 * What can honestly be told about a number that isn't in the contacts, from the number alone:
 * a landline's city (STD code), a foreign country (country code), TRAI's 140 telemarketing series,
 * toll-free numbers. An Indian mobile number no longer tells its state (numbers move between
 * operators and circles), so for those Jarvis says only "a mobile number". Pure logic.
 */
final class CallerInfo {
    private CallerInfo() {}

    enum Kind { HIDDEN, SERVICE, TELEMARKETER, TOLL_FREE, MOBILE, LANDLINE, INTERNATIONAL, OTHER }

    /** Landline STD codes (without the leading 0) -> city. Longest code wins. */
    private static final Map<String, String> STD = new HashMap<>();
    /** Country calling codes -> country name. */
    private static final Map<String, String> COUNTRY = new HashMap<>();
    /** Countries many Indians get real calls from (family abroad, work); others look more like scam calls. */
    private static final java.util.Set<String> COMMON_ABROAD = new java.util.HashSet<>(java.util.Arrays.asList(
            "1", "44", "971", "966", "974", "965", "968", "973", "65", "60", "94", "61", "64", "49", "33", "353", "31"));

    static {
        String[][] std = {
                {"11", "Delhi"}, {"22", "Mumbai"}, {"33", "Kolkata"}, {"44", "Chennai"}, {"40", "Hyderabad"},
                {"80", "Bengaluru"}, {"20", "Pune"}, {"79", "Ahmedabad"}, {"422", "Coimbatore"}, {"452", "Madurai"},
                {"431", "Tiruchirappalli"}, {"427", "Salem"}, {"416", "Vellore"}, {"462", "Tirunelveli"},
                {"4362", "Thanjavur"}, {"413", "Puducherry"}, {"424", "Erode"}, {"421", "Tiruppur"}, {"461", "Thoothukudi"},
                {"4652", "Nagercoil"}, {"4142", "Cuddalore"}, {"44", "Chennai"}, {"484", "Kochi"}, {"471", "Thiruvananthapuram"},
                {"495", "Kozhikode"}, {"487", "Thrissur"}, {"821", "Mysuru"}, {"824", "Mangaluru"}, {"141", "Jaipur"},
                {"172", "Chandigarh"}, {"522", "Lucknow"}, {"512", "Kanpur"}, {"612", "Patna"}, {"674", "Bhubaneswar"},
                {"755", "Bhopal"}, {"731", "Indore"}, {"712", "Nagpur"}, {"832", "Goa"}, {"866", "Vijayawada"},
                {"891", "Visakhapatnam"}, {"265", "Vadodara"}, {"261", "Surat"}, {"361", "Guwahati"}, {"181", "Jalandhar"},
                {"161", "Ludhiana"}, {"183", "Amritsar"}, {"135", "Dehradun"}, {"191", "Jammu"}, {"194", "Srinagar"},
        };
        for (String[] s : std) STD.put(s[0], s[1]);
        String[][] cc = {
                {"1", "the US or Canada"}, {"44", "the UK"}, {"971", "the UAE"}, {"966", "Saudi Arabia"}, {"974", "Qatar"},
                {"965", "Kuwait"}, {"968", "Oman"}, {"973", "Bahrain"}, {"65", "Singapore"}, {"60", "Malaysia"},
                {"94", "Sri Lanka"}, {"61", "Australia"}, {"64", "New Zealand"}, {"49", "Germany"}, {"33", "France"},
                {"353", "Ireland"}, {"31", "the Netherlands"}, {"92", "Pakistan"}, {"880", "Bangladesh"}, {"977", "Nepal"},
                {"62", "Indonesia"}, {"84", "Vietnam"}, {"86", "China"}, {"7", "Russia"}, {"234", "Nigeria"},
                {"254", "Kenya"}, {"255", "Tanzania"}, {"263", "Zimbabwe"}, {"225", "Ivory Coast"}, {"232", "Sierra Leone"},
                {"81", "Japan"}, {"82", "South Korea"}, {"66", "Thailand"}, {"63", "the Philippines"}, {"27", "South Africa"},
        };
        for (String[] c : cc) COUNTRY.put(c[0], c[1]);
    }

    /** Digits only, keeping a leading "+" as "+". */
    static String clean(String number) {
        if (number == null) return "";
        String t = number.trim();
        boolean plus = t.startsWith("+");
        String d = t.replaceAll("[^0-9]", "");
        if (!plus && d.startsWith("00")) {
            plus = true;
            d = d.substring(2);
        }
        return plus ? "+" + d : d;
    }

    /** The national (Indian) part: "+91 98765 43210" -> "9876543210", "044 2345 6789" -> "4423456789"; null for foreign numbers. */
    static String national(String number) {
        String c = clean(number);
        if (c.startsWith("+")) {
            if (!c.startsWith("+91")) return null;
            return c.substring(3);
        }
        if (c.startsWith("0")) return c.substring(1);
        if (c.length() == 12 && c.startsWith("91")) return c.substring(2);
        return c;
    }

    static Kind kind(String number) {
        String c = clean(number);
        if (c.isEmpty() || c.equals("+")) return Kind.HIDDEN;
        String n = national(number);
        if (n == null) return Kind.INTERNATIONAL;
        if (n.length() <= 6) return Kind.SERVICE;
        if (n.startsWith("1800") || n.startsWith("1860")) return Kind.TOLL_FREE;
        if (n.length() == 10 && n.startsWith("140")) return Kind.TELEMARKETER;
        if (n.length() == 10 && n.charAt(0) >= '6' && n.charAt(0) <= '9') return Kind.MOBILE;
        if (n.length() == 10 && n.charAt(0) >= '1' && n.charAt(0) <= '5') return Kind.LANDLINE;
        return Kind.OTHER;
    }

    /** The landline's city, or null. */
    static String city(String number) {
        String n = national(number);
        if (n == null || kind(number) != Kind.LANDLINE) return null;
        for (int len = 4; len >= 2; len--) {
            if (n.length() > len && STD.containsKey(n.substring(0, len))) return STD.get(n.substring(0, len));
        }
        return null;
    }

    /** The calling code of a foreign number ("971"), or null. */
    static String countryCode(String number) {
        String c = clean(number);
        if (!c.startsWith("+") || c.startsWith("+91")) return null;
        String d = c.substring(1);
        for (int len = 3; len >= 1; len--) {
            if (d.length() > len && COUNTRY.containsKey(d.substring(0, len))) return d.substring(0, len);
        }
        return d.length() > 3 ? d.substring(0, Math.min(3, d.length())) : null;
    }

    static String country(String number) {
        String code = countryCode(number);
        return code == null ? null : COUNTRY.get(code);
    }

    /**
     * Whether the number looks like spam from what is known: TRAI's 140 telemarketing series, a
     * number the network could not verify (spoofed), one the user marked as spam, or a call from a
     * country few personal calls come from (missed-call scams).
     */
    static boolean spamLooking(String number, boolean verificationFailed, boolean markedByUser) {
        if (markedByUser || verificationFailed) return true;
        Kind k = kind(number);
        if (k == Kind.TELEMARKETER) return true;
        if (k == Kind.INTERNATIONAL) {
            String code = countryCode(number);
            return code == null || !COMMON_ABROAD.contains(code);
        }
        return false;
    }

    /** "98765 43210", "044 2345 6789", "+971 50 123 4567": readable in groups. */
    static String spoken(String number) {
        String c = clean(number);
        if (c.isEmpty()) return "";
        String n = national(number);
        if (n != null && n.length() == 10) {
            if (kind(number) == Kind.MOBILE || kind(number) == Kind.TELEMARKETER) return n.substring(0, 5) + " " + n.substring(5);
            int code = 3;
            for (int len = 4; len >= 2; len--) {
                if (STD.containsKey(n.substring(0, len))) {
                    code = len;
                    break;
                }
            }
            String rest = n.substring(code);
            int half = rest.length() / 2;
            return "0" + n.substring(0, code) + " " + rest.substring(0, half) + " " + rest.substring(half);
        }
        StringBuilder sb = new StringBuilder();
        String d = c.startsWith("+") ? c.substring(1) : c;
        if (c.startsWith("+")) sb.append('+');
        for (int i = 0; i < d.length(); i++) {
            if (i > 0 && i % 3 == 0) sb.append(' ');
            sb.append(d.charAt(i));
        }
        return sb.toString();
    }

    /**
     * What Jarvis says while an unknown number rings: "Unknown number calling, a Chennai landline.",
     * "Unknown number calling from Saudi Arabia.", "A telemarketing number is calling.",
     * "Unknown mobile number calling: 98765 43210."
     */
    static String intro(String number, boolean spam, boolean tamil) {
        Kind k = kind(number);
        String digits = spoken(number);
        switch (k) {
            case HIDDEN:
                return tamil ? "மறைக்கப்பட்ட எண்ணிலிருந்து அழைப்பு." : "A private number is calling.";
            case TELEMARKETER:
                return tamil ? "விளம்பர அழைப்பு எண் (140) அழைக்கிறது." : "A telemarketing number is calling, from the 140 series.";
            case TOLL_FREE:
                return tamil ? "ஒரு டோல்-ஃப்ரீ எண் அழைக்கிறது: " + digits + "." : "A toll-free number is calling: " + digits + ". Usually a company.";
            case INTERNATIONAL: {
                String country = country(number);
                String where = country != null ? country : null;
                if (tamil) return "தெரியாத வெளிநாட்டு எண் அழைக்கிறது" + (where != null ? ", " + where : "") + "." + (spam ? " மோசடி அழைப்பாக இருக்கலாம்." : "");
                return "Unknown number calling from " + (where != null ? where : "abroad") + "." + (spam ? " It could be a scam call." : "");
            }
            case LANDLINE: {
                String city = city(number);
                if (tamil) return "தெரியாத லேண்ட்லைன் எண் அழைக்கிறது" + (city != null ? ", " + city : "") + ": " + digits + ".";
                return "Unknown number calling, " + (city != null ? "a " + city + " landline" : "a landline") + ": " + digits + ".";
            }
            case MOBILE:
                if (tamil) return "தெரியாத மொபைல் எண் அழைக்கிறது: " + digits + "." + (spam ? " ஸ்பேம் போல் தெரிகிறது." : "");
                return "Unknown mobile number calling: " + digits + "." + (spam ? " It looks like spam." : "");
            default:
                return tamil ? "தெரியாத எண் அழைக்கிறது: " + digits + "." : "Unknown number calling: " + digits + ".";
        }
    }

    /** Last ten digits, so "+91 98765 43210" and "098765 43210" compare equal. */
    static String key(String number) {
        String d = number == null ? "" : number.replaceAll("[^0-9]", "");
        return d.length() > 10 ? d.substring(d.length() - 10) : d;
    }

    static boolean same(String a, String b) {
        String ka = key(a), kb = key(b);
        return ka.length() >= 6 && ka.equals(kb);
    }

    /** Whether a text can reach this number: a mobile (Indian or foreign), not a landline, service code or telemarketer. */
    static boolean textable(String number) {
        Kind k = kind(number);
        return k == Kind.MOBILE || k == Kind.INTERNATIONAL;
    }
}
