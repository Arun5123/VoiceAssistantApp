package com.example.voiceassistant.features.places;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Turns reverse-geocoding parts into a short spoken area: "T. Nagar, Chennai". Pure Java. */
public final class AreaName {
    private AreaName() {}

    /**
     * The first two useful, distinct parts, most specific first. Administrative noise from
     * OpenStreetMap ("Ward 136", "Zone 10 Kodambakkam", postcodes) is cleaned up or skipped.
     *
     * @return null when nothing usable was given
     */
    public static String describe(String... parts) {
        List<String> picked = new ArrayList<>();
        for (String raw : parts) {
            String p = clean(raw);
            if (p == null) continue;
            boolean dup = false;
            for (String q : picked) {
                String a = p.toLowerCase(Locale.ROOT);
                String b = q.toLowerCase(Locale.ROOT);
                if (a.equals(b) || a.contains(b) || b.contains(a)) {
                    dup = true;
                    break;
                }
            }
            if (!dup) picked.add(p);
            if (picked.size() == 2) break;
        }
        return picked.isEmpty() ? null : String.join(", ", picked);
    }

    static String clean(String raw) {
        if (raw == null) return null;
        String p = raw.trim();
        // Greater Chennai's OSM suburbs read "Zone 10 Kodambakkam": the zone number means nothing aloud.
        p = p.replaceFirst("(?i)^zone\\s*\\d+\\s+", "");
        p = p.replaceFirst("(?i)\\s+(?:taluk|taluka|tehsil|district|metropolitan area|corporation)$", "");
        if (p.isEmpty()) return null;
        if (p.matches("(?i)^(?:ward|zone|division|block|sector)\\s*\\d+.*")) return null;
        if (p.matches("[\\d\\s-]+")) return null;
        return p;
    }
}
