package com.example.voiceassistant.features.places;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads which item of a spoken list the user picked ("the second one", "number 3", a name). */
public final class ReplyChoice {
    private static final String[][] ORDINALS = {
            {"first", "1st", "nearest", "closest", "முதல்", "முதலாவது"},
            {"second", "2nd", "two", "இரண்டாவது", "இரண்டு", "ரெண்டாவது"},
            {"third", "3rd", "three", "last", "மூன்றாவது", "மூன்று"},
            {"fourth", "4th", "four", "நான்காவது"},
            {"fifth", "5th", "five", "ஐந்தாவது"},
    };
    private static final Pattern DIGIT = Pattern.compile("\\b([1-9])\\b");

    private ReplyChoice() {}

    /**
     * Index (0-based) of the chosen item, or -1 when the reply names none.
     * "last" means the last item. A name wins over an ordinal ("the one on Anna Salai").
     */
    public static int pick(String reply, List<String> names) {
        if (reply == null) return -1;
        String r = " " + reply.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{M}\\p{N} ]", " ").replaceAll("\\s+", " ").trim() + " ";
        int size = names.size();
        for (int i = 0; i < size; i++) {
            if (namedIn(r, names.get(i))) return i;
        }
        Matcher d = DIGIT.matcher(r);
        if (d.find() && r.matches(".*\\b(?:number|no|option|the|choice)\\s+" + d.group(1) + "\\b.*|^\\s*" + d.group(1) + "\\s*$")) {
            int n = Integer.parseInt(d.group(1)) - 1;
            return n < size ? n : -1;
        }
        for (int i = 0; i < ORDINALS.length; i++) {
            for (String w : ORDINALS[i]) {
                boolean ascii = w.chars().allMatch(ch -> ch < 128);
                boolean hit = ascii ? r.contains(" " + w + " ") : r.contains(w);
                if (!hit) continue;
                if (w.equals("last")) return size - 1;
                return i < size ? i : -1;
            }
        }
        return -1;
    }

    /** A distinctive word (4+ letters, not a generic place word) of the name appears in the reply. */
    static boolean namedIn(String paddedReply, String name) {
        if (name == null) return false;
        String n = name.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{M}\\p{N} ]", " ");
        for (String token : n.split("\\s+")) {
            if (token.length() < 4 || GENERIC.matcher(token).matches()) continue;
            if (paddedReply.contains(" " + token + " ")) return true;
        }
        return false;
    }

    private static final Pattern GENERIC = Pattern.compile(
            "(?:hospital|hospitals|clinic|pharmacy|bank|station|temple|church|mosque|hotel|restaurant|road|street"
                    + "|nagar|main|police|petrol|bunk|stand|stop|office|post|store|shop|india|limited|ltd|private)");
}
