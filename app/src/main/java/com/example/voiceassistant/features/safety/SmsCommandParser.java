package com.example.voiceassistant.features.safety;

import java.util.Locale;

/**
 * Parses find-my-phone SMS commands: exactly "<code> locate" or "<code> ring". Pure Java.
 * Anything else (wrong code, extra words, feature off) is NONE so the receiver stays silent.
 */
public final class SmsCommandParser {
    public enum Command { NONE, LOCATE, RING }

    public static final int MIN_CODE_LENGTH = 6;

    private SmsCommandParser() {}

    /** A usable secret: at least 6 characters, one word (the SMS is "code command"). */
    public static boolean isValidCode(String code) {
        if (code == null) return false;
        String c = code.trim();
        return c.length() >= MIN_CODE_LENGTH && !c.matches(".*\\s.*");
    }

    /**
     * Phones auto-capitalise and add stray spaces, so case and surrounding/double whitespace are
     * forgiven; everything else must match exactly.
     */
    public static Command parse(String body, String code, boolean enabled) {
        if (!enabled || body == null || !isValidCode(code)) return Command.NONE;
        String[] words = body.trim().split("\\s+");
        if (words.length != 2) return Command.NONE;
        if (!constantTimeEqualsIgnoreCase(words[0], code.trim())) return Command.NONE;
        switch (words[1].toLowerCase(Locale.ROOT)) {
            case "locate": return Command.LOCATE;
            case "ring": return Command.RING;
            default: return Command.NONE;
        }
    }

    /**
     * True when the SMS has the shape of a find-my-phone command ("<word> locate" / "<word> ring") whose first word could be
     * a code (at least {@link #MIN_CODE_LENGTH} characters). Looks only at the shape, never at the code, so a wrong-code
     * count built on it says nothing about how close a guess was. Shorter first words can never be right, so they are not
     * counted ("pls ring" from a friend is just a text).
     */
    public static boolean looksLikeCommand(String body) {
        if (body == null) return false;
        String[] words = body.trim().split("\\s+");
        if (words.length != 2 || words[0].length() < MIN_CODE_LENGTH) return false;
        String verb = words[1].toLowerCase(Locale.ROOT);
        return verb.equals("locate") || verb.equals("ring");
    }

    // Avoids leaking how many leading characters matched through timing.
    private static boolean constantTimeEqualsIgnoreCase(String a, String b) {
        String x = a.toLowerCase(Locale.ROOT);
        String y = b.toLowerCase(Locale.ROOT);
        int diff = x.length() ^ y.length();
        for (int i = 0; i < Math.max(x.length(), y.length()); i++) {
            char cx = i < x.length() ? x.charAt(i) : 0;
            char cy = i < y.length() ? y.charAt(i) : 0;
            diff |= cx ^ cy;
        }
        return diff == 0;
    }
}
