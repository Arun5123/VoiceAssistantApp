package com.example.voiceassistant.features.followups;

import java.util.Locale;
import java.util.regex.Pattern;

/** Names as apps show them ("Ravi Kumar 🙂", "Family: Ravi", "AX-HDFCBK") and as the user says them ("ravi"). */
final class People {
    private People() {}

    private static final Pattern BUSINESS = Pattern.compile("(?i)^[A-Z]{2}-[A-Z0-9]{3,}|no-?reply|noreply|donotreply|newsletter|"
            + "notification|alerts?\\b|offers?\\b|\\bbank\\b|support|customer ?care|\\bteam\\b|\\bpromo|marketing|"
            + "\\bdeals?\\b|\\bstore\\b|\\bshop\\b|\\bltd\\b|pvt|limited|\\binc\\b");

    /** Letters, digits and spaces only, trimmed: "Ravi Kumar 🙂" -> "Ravi Kumar". */
    static String clean(String name) {
        if (name == null) return "";
        return name.replaceAll("[^\\p{L}\\p{M}\\p{N} .'-]", " ").replaceAll("\\s+", " ").trim();
    }

    static String firstName(String name) {
        String c = clean(name);
        if (c.isEmpty()) return "";
        String first = c.split(" ")[0];
        String[] titles = {"dr", "dr.", "mr", "mr.", "mrs", "mrs.", "ms", "ms."};
        for (String title : titles) {
            if (first.equalsIgnoreCase(title) && c.split(" ").length > 1) return c.split(" ")[1];
        }
        return first;
    }

    /**
     * The person and the group from a notification sender: ("Family: Ravi", true) -> {"Ravi", "Family"};
     * ("Ravi", false) -> {"Ravi", ""}.
     */
    static String[] split(String sender, boolean group) {
        String s = sender == null ? "" : sender.trim();
        int colon = s.indexOf(": ");
        if (colon > 0) return new String[]{clean(s.substring(colon + 2)), clean(s.substring(0, colon))};
        if (group) {
            // "Ravi @ Family" (some apps).
            int at = s.indexOf(" @ ");
            if (at > 0) return new String[]{clean(s.substring(0, at)), clean(s.substring(at + 3))};
        }
        return new String[]{clean(s), ""};
    }

    /** True for shops, banks, OTP senders, short codes and no-reply mailboxes: their "we'll send" is not a promise to follow up. */
    static boolean isBusiness(String sender) {
        String c = sender == null ? "" : sender.trim();
        // A full phone number is a person not saved in contacts; a short code ("56767") is a business.
        if (c.matches("[+0-9 ()-]+")) return c.replaceAll("\\D", "").length() < 10;
        if (c.isEmpty() || !c.matches(".*\\p{L}.*")) return true;
        return BUSINESS.matcher(c).find();
    }

    /**
     * Whether a spoken or shown name means the same person: "ravi" and "Ravi Kumar", "Ravi Kumar"
     * and "ravi kumar", "Amma" and "Amma ❤️". Different first names never match.
     */
    static boolean same(String a, String b) {
        String x = clean(a).toLowerCase(Locale.ROOT);
        String y = clean(b).toLowerCase(Locale.ROOT);
        if (x.isEmpty() || y.isEmpty()) return false;
        if (x.equals(y)) return true;
        String[] xs = x.split(" ");
        String[] ys = y.split(" ");
        if (xs.length == 1 || ys.length == 1) return firstName(x).toLowerCase(Locale.ROOT).equals(firstName(y).toLowerCase(Locale.ROOT));
        return x.startsWith(y + " ") || y.startsWith(x + " ");
    }
}
