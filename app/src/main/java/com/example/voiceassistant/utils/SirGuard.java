package com.example.voiceassistant.utils;

import java.util.regex.Pattern;

/**
 * BUG-31: the last step of the reply path. A spoken reply never addresses the user as "sir": "Sir, this month you spent ...",
 * "Okay, sir.", "Sorry sir, ...", "சார், ...". Pure. Leaves "Sirius", "Sir Isaac Newton" and anything inside quotation marks
 * (a message the user dictated, read back) alone.
 */
public final class SirGuard {
    private SirGuard() {}

    /** At the start: "Sir, ..." / "sir. ..." / "Sir you ..." (a lowercase next word; "Sir Isaac" keeps its title). */
    private static final Pattern LEADING = Pattern.compile("^\\s*(?:sir|சார்)\\s*(?:[,:;.!\\-]+\\s*|\\s+(?=(?-i:\\p{Ll})))", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    /** Anywhere else: ", sir" / "Sorry sir," / "Okay Sir." (a capital "Sir Isaac" mid-sentence keeps its title). */
    private static final Pattern TRAILING = Pattern.compile(
            "(?i:,\\s*(?:sir|சார்)(?=[\\s.?!,:;]|$))|(?i:\\s+(?:sir|சார்)(?=[.?!,:;]|$))|\\s+(?:sir|சார்)(?=\\s)");
    /** A sentence that starts with it after a full stop: "Done. Sir, your balance ...". */
    private static final Pattern SENTENCE_START = Pattern.compile("(?<=[.?!]\\s)(?:sir|சார்)\\s*,\\s*", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    public static String strip(String text) {
        if (text == null || text.isEmpty()) return text;
        String lower = text.toLowerCase();
        if (!lower.contains("sir") && !text.contains("சார்")) return text;
        // Quoted parts stay exactly as they are: even segments are outside quotation marks.
        String[] parts = text.split("(?<=[\"“”])|(?=[\"“”])", -1);
        StringBuilder out = new StringBuilder();
        boolean inside = false;
        boolean first = true;
        for (String part : parts) {
            if (part.length() == 1 && "\"“”".contains(part)) {
                inside = !inside;
                out.append(part);
                continue;
            }
            out.append(inside ? part : clean(part, first && out.length() == 0));
            if (!part.isEmpty()) first = false;
        }
        String result = out.toString().replaceAll(" {2,}", " ").trim();
        return capitalised(result, text);
    }

    private static String clean(String s, boolean atStart) {
        if (atStart) s = LEADING.matcher(s).replaceFirst("");
        s = SENTENCE_START.matcher(s).replaceAll("");
        return TRAILING.matcher(s).replaceAll("");
    }

    /** "Sir, this month ..." -> "This month ...": keep the capital the reply started with. */
    private static String capitalised(String result, String original) {
        if (result.isEmpty() || !Character.isUpperCase(original.trim().charAt(0))) return result;
        return Character.toUpperCase(result.charAt(0)) + result.substring(1);
    }
}
