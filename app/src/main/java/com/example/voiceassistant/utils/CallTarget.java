package com.example.voiceassistant.utils;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * BUG-27 / BUG-28: what counts as "call someone". Pure, English only (Tamil keeps the router's own word order handling).
 * "ring up Ravi", "give Ravi a ring", "phone Ravi", "call up Ravi" are the call "call ravi"; "call of duty release date",
 * "call it a day", "call center number" are not calls at all; "call the police" is an emergency number, asked before dialling.
 */
public final class CallTarget {
    private CallTarget() {}

    private static final int F = Pattern.CASE_INSENSITIVE;
    private static final Pattern RING_UP = Pattern.compile("^(?:ring|call) up (.+)$", F);
    private static final Pattern GIVE_A_RING = Pattern.compile("^give (?:a (?:call|ring|buzz) to (.+)|(.+?) a (?:call|ring|buzz))$", F);
    /** "phone ravi" is a call; "phone number", "phone price", "phone is slow" are not. */
    private static final Pattern PHONE_NAME = Pattern.compile("^phone (?!(?:numbers?|prices?|reviews?|deals?|offers?|under|with|for|plans?|chargers?|cases?|covers?|"
            + "calls?|contacts?|battery|storage|camera|settings?|apps?|mode|info|health|book|bill|is|was|not|will|sale|stand|tips?|hacks?|"
            + "specs?|screen|speed|name|model|size|number|usage|data|memory|temperature|heating|hanging)\\b)(\\p{L}[\\p{L}']*(?: \\p{L}[\\p{L}']*)?)$", F);

    /** "call of duty", "call it a day", "call me", "call center", "ring the bell": the word is there, the request is not. */
    private static final Pattern NOT_A_CALL = Pattern.compile("^(?:call|dial|ring)\\s+(?:"
            + "(?:of|it|me|us|them|you)\\b"
            + "|(?:center|centre|log|logs|history|recording|recordings|forwarding|waiting|settings|blocking|blocker|screening|quality|duration|rates?|charges|app|record)\\b"
            + "|(?:the |a |my )?(?:bell|alarm|doorbell)\\b)", F);

    private static final Pattern EMERGENCY = Pattern.compile("^(?:call|dial|ring)(?: for)?(?: the)? (police|ambulance|fire(?: station| brigade| service| engine)?|emergency(?: services?| number)?)$", F);

    /** "ring up ravi" -> "call ravi"; anything else unchanged. */
    public static String rewrite(String c) {
        if (c == null) return null;
        String s = c.trim();
        Matcher m = RING_UP.matcher(s);
        if (m.matches()) return "call " + m.group(1).trim();
        m = GIVE_A_RING.matcher(s);
        if (m.matches()) return "call " + (m.group(1) != null ? m.group(1) : m.group(2)).trim();
        m = PHONE_NAME.matcher(s);
        if (m.matches()) return "call " + m.group(1).trim();
        return c;
    }

    /** True when the sentence has "call"/"dial"/"ring" but is not a request to phone someone. */
    public static boolean notACall(String c) {
        return c != null && NOT_A_CALL.matcher(c.trim()).find();
    }

    /** "call the police" -> "100"; null when it is not an emergency call. */
    public static String emergencyNumber(String c) {
        if (c == null) return null;
        Matcher m = EMERGENCY.matcher(c.trim());
        if (!m.matches()) return null;
        String w = m.group(1).toLowerCase(java.util.Locale.ROOT);
        if (w.startsWith("police")) return "100";
        if (w.startsWith("ambulance")) return "108";
        if (w.startsWith("fire")) return "101";
        return "112";
    }

    public static String emergencyName(String number) {
        switch (number) {
            case "100": return "the police";
            case "108": return "an ambulance";
            case "101": return "the fire service";
            default: return "the emergency number";
        }
    }
}
