package com.example.voiceassistant.features.world;

import java.util.Locale;

/** Which place a headline is about, from its words. Pure Java. */
public final class WorldPlaces {
    private WorldPlaces() {}

    static final String[] TAMIL_NADU = {
            "tamil nadu", "tamilnadu", "chennai", "madurai", "coimbatore", "tiruchi", "trichy", "tiruchirappalli", "salem",
            "tirunelveli", "nellai", "tiruppur", "tirupur", "erode", "vellore", "thoothukudi", "tuticorin", "thanjavur", "tanjore",
            "dindigul", "kanniyakumari", "kanyakumari", "nagercoil", "hosur", "cuddalore", "kancheepuram", "kanchipuram", "karur",
            "namakkal", "ooty", "nilgiris", "coonoor", "rameswaram", "pudukkottai", "sivaganga", "ramanathapuram", "virudhunagar",
            "sivakasi", "theni", "krishnagiri", "dharmapuri", "ariyalur", "perambalur", "tiruvarur", "nagapattinam",
            "mayiladuthurai", "tenkasi", "ranipet", "tirupathur", "kallakurichi", "chengalpattu", "tiruvallur", "tiruvannamalai",
            "villupuram", "mettur", "kodaikanal", "pollachi", "kumbakonam", "avadi", "tambaram", "ennore", "marina beach",
            "dmk", "aiadmk", "tvk", "stalin", "tn govt", "tngov", "madras high court", "madras hc"};

    static final String[] INDIA = {
            "india", "indian", "indians", "delhi", "mumbai", "bengaluru", "bangalore", "kolkata", "hyderabad", "pune", "ahmedabad",
            "jaipur", "lucknow", "patna", "bhopal", "kerala", "karnataka", "maharashtra", "gujarat", "punjab", "rajasthan",
            "uttar pradesh", "bihar", "odisha", "assam", "telangana", "andhra", "kashmir", "modi", "lok sabha", "rajya sabha",
            "rbi", "sebi", "sensex", "nifty", "bjp", "congress", "aap", "isro", "supreme court", "high court", "indian railways",
            "iit", "upi", "gst", "bcci", "ipl", "puducherry", "goa", "haryana", "jharkhand", "chhattisgarh", "uttarakhand"};

    /** TN, INDIA or WORLD for the text; the feed's own region when the words say nothing. */
    public static String of(String text, String feed) {
        String t = " " + WorldAnalyzer.normalise(text) + " ";
        if (hit(t, TAMIL_NADU)) return WorldItem.TN;
        if (hit(t, INDIA)) return WorldItem.INDIA;
        if (WorldItem.TN.equals(feed)) return WorldItem.TN;
        if (WorldItem.INDIA.equals(feed)) return WorldItem.INDIA;
        return WorldItem.WORLD;
    }

    private static boolean hit(String padded, String[] words) {
        for (String w : words) {
            if (padded.contains(" " + w + " ")) return true;
        }
        return false;
    }

    /** "Tamil Nadu", "India" or "the world", as spoken. */
    public static String name(String place) {
        if (WorldItem.TN.equals(place)) return "Tamil Nadu";
        if (WorldItem.INDIA.equals(place)) return "India";
        return "the world";
    }

    static String lower(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT);
    }
}
