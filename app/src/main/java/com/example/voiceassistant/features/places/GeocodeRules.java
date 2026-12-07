package com.example.voiceassistant.features.places;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** When to trust the quick city geocoder and when to ask OpenStreetMap instead. Pure Java. */
public final class GeocodeRules {
    /** Words that mark a point of interest rather than a town: Open-Meteo only knows towns. */
    private static final Pattern POI = Pattern.compile(
            "\\b(?:airport|beach|temple|kovil|church|mosque|station|stand|bus|railway|hospital|college|university"
                    + "|school|mall|market|park|road|street|salai|nagar|colony|office|hotel|lodge|theatre|theater"
                    + "|cinema|bank|stadium|museum|zoo|lake|falls|fort|palace|tower|bridge|junction|signal|circle"
                    + "|gate|layout|apartments?|complex|centre|center|hall|garden|tank|dam|hill|hills|my|the)\\b"
                    + "|\\d");

    private GeocodeRules() {}

    /** Plain town names go to Open-Meteo first (fast, no rate limit); anything else to Nominatim. */
    public static boolean looksLikeTown(String query) {
        String q = query.toLowerCase(Locale.ROOT).trim();
        return !q.isEmpty() && q.split("\\s+").length <= 3 && !POI.matcher(q).find();
    }

    /**
     * Whether an Open-Meteo result really is the town the user named: the same name, a populated
     * place, and in India or big enough to be the famous one ("London" yes, "Bangalore Town,
     * Pakistan" no, "Marina Beach, South Africa" no).
     */
    public static boolean acceptOpenMeteo(String query, String name, String featureCode, String countryCode,
                                          long population) {
        if (name == null || featureCode == null || !featureCode.startsWith("PPL")) return false;
        if (!fold(name).equals(fold(query))) return false;
        return "IN".equalsIgnoreCase(countryCode) || population >= 100_000;
    }

    /** Lower-case ASCII without accents or spaces: "Kodaikānāl" == "kodaikanal". */
    static String fold(String s) {
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return n.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9\\p{L}]", "");
    }

    /** "chennai airport" -> "Chennai Airport", for speaking a place the way the user named it. */
    public static String titleCase(String s) {
        StringBuilder sb = new StringBuilder();
        for (String w : s.trim().split("\\s+")) {
            if (w.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            if (w.equals("of") || w.equals("the") || w.equals("and") || w.equals("to")) {
                sb.append(w);
            } else {
                sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
            }
        }
        if (sb.length() > 0 && Character.isLowerCase(sb.charAt(0))) sb.setCharAt(0, Character.toUpperCase(sb.charAt(0)));
        return sb.toString();
    }
}
