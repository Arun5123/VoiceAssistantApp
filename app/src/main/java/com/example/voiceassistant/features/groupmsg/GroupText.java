package com.example.voiceassistant.features.groupmsg;

import com.example.voiceassistant.assist.TextPolisher;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Turns the spoken words into the message the group reads: "I'll be late." rather than
 * "i will be late". Family and friends get the relaxed form (contractions); work groups
 * ("office", "team", "project") keep it neat but plain. Nothing is invented.
 */
final class GroupText {
    private GroupText() {}

    private static final Pattern WORK = Pattern.compile(
            "\\b(?:office|work|team|project|client|clients|staff|department|dept|colleagues|management|board|official|sales|ops|engineering|hr|company)\\b");

    /** True for a work group, whose messages stay neat rather than chatty. */
    static boolean isWork(String groupName) {
        return groupName != null && WORK.matcher(groupName.toLowerCase(Locale.ROOT)).find();
    }

    /**
     * The message for the group. "to wait for me" (from "tell the group to wait for me") becomes
     * "Please wait for me."; a leading "that" or "saying" is dropped.
     */
    static String compose(String spoken, String groupName) {
        if (spoken == null) return "";
        String t = spoken.trim().replaceAll("\\s+", " ");
        t = t.replaceFirst("(?i)^(?:that|saying|to say|say)\\s+", "");
        if (t.matches("(?i)^to (?!be\\b)\\w.*")) {
            t = "please " + t.substring(3);
        }
        // "we are" said for the speaker's side stays; "they" stays: only the speaker's own words are polished.
        if (t.isEmpty()) return "";
        String out = isWork(groupName) ? TextPolisher.correct(t) : TextPolisher.casual(t);
        return out == null || out.trim().isEmpty() ? TextPolisher.tidy(t) : out.trim();
    }

    /** "make it more polite" while confirming. */
    static String polite(String text) {
        String p = TextPolisher.polite(text);
        return p == null || p.isEmpty() ? text : p;
    }
}
