package com.example.voiceassistant.features.devkit;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The text a user dictates after "base64 encode", "url decode", "json escape". It is taken from the
 * utterance as spoken (case and punctuation intact), because the normalised command has lost both.
 */
public final class Payload {
    private Payload() {}

    private static final Set<String> LEAD = new HashSet<>(Arrays.asList("base64", "url", "json", "jason", "jayson", "encode", "decode", "escape", "unescape",
            "encoding", "decoding", "percent", "of", "this", "text", "string", "the", "for", "following", "please", "convert", "to", "a", "link", "from", "into",
            "in", "as", "me", "give", "hey", "jarvis", "can", "you", "could", "i", "want", "need", "would", "like"));
    private static final Pattern TAIL = Pattern.compile("(?i)\\s+(?:to|in|into|as|for|using|with)\\s+(?:base ?64|url|json|jason|percent)(?:\\s+(?:encoding|format|string))?[.?!]*$");

    public static String extract(String original) {
        if (original == null) return "";
        String t = original.trim().replaceAll("(?i)\\bbase[ -]?64\\b", "base64").replaceAll("(?i)\\bsixty ?four\\b", "64");
        t = TAIL.matcher(t).replaceAll("");
        String[] words = t.split("\\s+");
        int i = 0;
        while (i < words.length && LEAD.contains(words[i].toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", ""))) i++;
        StringBuilder sb = new StringBuilder();
        for (int k = i; k < words.length; k++) sb.append(k > i ? " " : "").append(words[k]);
        String out = sb.toString().trim();
        out = out.replaceAll("^[:,\\-]\\s*", "");
        if (out.length() >= 2 && ((out.startsWith("\"") && out.endsWith("\"")) || (out.startsWith("'") && out.endsWith("'")))) out = out.substring(1, out.length() - 1);
        return out.trim();
    }
}
