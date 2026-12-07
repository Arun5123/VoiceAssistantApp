package com.example.voiceassistant.features.comms;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Small pure helpers for spoken names. */
final class Names {
    private Names() {}

    /** Title-cases a dictated name: "ravi kumar" -> "Ravi Kumar". */
    static String titleCase(String name) {
        StringBuilder sb = new StringBuilder();
        for (String w : name.trim().split("\\s+")) {
            if (w.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return sb.toString();
    }

    /** Which of the offered names the user meant ("the first one", "Ravi Shankar", "second"), or -1. */
    static int pick(String reply, List<String> names) {
        String r = reply.toLowerCase(Locale.ROOT);
        // "the second one": check the ordinals before the word "one" can count as "first".
        if (names.isEmpty()) return -1;
        // Tamil replies too: "இரண்டாவது" (second), "முதல்" (first); word boundaries don't work around Tamil letters.
        if (names.size() > 2 && (r.matches(".*\\b(third|3rd)\\b.*|\\s*three\\s*") || r.matches(".*(மூன்றாவது|மூணாவது).*"))) return 2;
        if (names.size() > 1 && (r.matches(".*\\b(second|2nd)\\b.*|\\s*two\\s*") || r.matches(".*(இரண்டாவது|ரெண்டாவது).*"))) return 1;
        if (r.matches(".*\\b(first|1st)\\b.*|\\s*one\\s*") || r.matches(".*(முதல்|முதலாவது|முதலாம்).*")) return 0;
        int best = -1, bestHits = 0;
        boolean tie = false;
        for (int i = 0; i < names.size(); i++) {
            int hits = 0;
            for (String w : names.get(i).toLowerCase(Locale.ROOT).split("\\s+")) {
                if (w.length() > 1 && r.matches(".*(?<![\\p{L}])" + Pattern.quote(w) + "(?![\\p{L}]).*")) hits++;
            }
            if (hits > bestHits) {
                bestHits = hits;
                best = i;
                tie = false;
            } else if (hits == bestHits && hits > 0) {
                tie = true;
            }
        }
        return tie ? -1 : best;
    }
}
