package com.example.voiceassistant.features.geo;

import java.util.Locale;
import java.util.regex.Pattern;

/** Place names: "my house" and "home" are one place, "work" is "the office". Pure Java. */
final class PlaceNames {
    static final String HOME = "home";
    static final String OFFICE = "office";

    /** Everyday places; a name ending in one of these is a place even without a saved entry. */
    private static final Pattern NOUN = Pattern.compile("(?:^|\\s)(?:home|house|office|work|workplace|college|school|gym"
            + "|shop|store|market|supermarket|mall|hospital|clinic|temple|church|mosque|station|stand|bus stop|airport"
            + "|bank|hotel|restaurant|park|beach|factory|site|hostel|flat|apartment|place|library|pharmacy|salon|garage"
            + "|theatre|theater|cafe|canteen|bakery|university|campus|ground|stadium|club|centre|center|showroom)$");
    private static final Pattern HOME_WORDS = Pattern.compile(
            "^(?:home|house|my place|residence|back home|home sweet home|veedu|வீடு|வீட்டுக்கு)$");
    private static final Pattern OFFICE_WORDS = Pattern.compile(
            "^(?:office|work|workplace|work place|company|job|the job|ஆபீஸ்|அலுவலகம்)$");
    private static final Pattern LEAD = Pattern.compile("^(?:to|at|in|from|of|the|my|our|your)\\s+");
    private static final Pattern TRAIL = Pattern.compile(
            "\\s+(?:today|tonight|tomorrow|now|please|this evening|this morning|again|next time|ok|okay)$");

    private PlaceNames() {}

    /** "the Office" → "office", "my house" → "home", "Amma's house" → "amma's house"; "" for nothing. */
    static String key(String raw) {
        if (raw == null) return "";
        String k = raw.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{M}\\p{N}' ]", " ").replaceAll("\\s+", " ").trim();
        String before;
        do {
            before = k;
            k = LEAD.matcher(k).replaceFirst("");
            k = TRAIL.matcher(k).replaceFirst("");
        } while (!k.equals(before));
        if (HOME_WORDS.matcher(k).matches()) return HOME;
        if (OFFICE_WORDS.matcher(k).matches()) return OFFICE;
        return k;
    }

    /** An everyday kind of place ("gym", "railway station", "amma's house"). */
    static boolean isPlaceNoun(String key) {
        return key != null && (NOUN.matcher(key).find());
    }

    /** True for "gym", "temple": there are many, so Jarvis must ask which one instead of looking it up. */
    static boolean isGeneric(String key) {
        return HOME.equals(key) || OFFICE.equals(key) || key.contains("'s ") || key.split(" ").length <= 2 && isPlaceNoun(key);
    }

    /** How the place is said in English: "home", "the office", "the gym", "Amma's house", "Chennai". */
    static String label(String key) {
        if (key == null || key.isEmpty()) return "";
        if (HOME.equals(key)) return "home";
        if (OFFICE.equals(key)) return "the office";
        if (key.contains("'s ")) return capitalise(key);
        if (isPlaceNoun(key) && key.split(" ").length <= 2) return "the " + key;
        return titleCase(key);
    }

    /** Tamil "to the place": "வீட்டுக்கு", "அலுவலகத்துக்கு", else "&lt;label&gt; இடத்துக்கு". */
    static String tamilTo(String key, String label) {
        if (HOME.equals(key)) return "வீட்டுக்கு";
        if (OFFICE.equals(key)) return "அலுவலகத்துக்கு";
        return label + " இடத்துக்கு";
    }

    /** Tamil "from the place". */
    static String tamilFrom(String key, String label) {
        if (HOME.equals(key)) return "வீட்டிலிருந்து";
        if (OFFICE.equals(key)) return "அலுவலகத்திலிருந்து";
        return label + " இடத்திலிருந்து";
    }

    static String titleCase(String s) {
        StringBuilder sb = new StringBuilder();
        for (String w : s.trim().split("\\s+")) {
            if (w.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(capitalise(w));
        }
        return sb.toString();
    }

    private static String capitalise(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
