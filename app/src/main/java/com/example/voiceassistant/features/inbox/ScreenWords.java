package com.example.voiceassistant.features.inbox;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Small recognisers for the bits of text chat apps put around messages (times, badges, ticks). */
final class ScreenWords {
    private ScreenWords() {}

    private static final String CLOCK = "\\d{1,2}[:.]\\d{2}(?:\\s*[ap]\\.?\\s?m\\.?)?";
    private static final String MONTH = "(?:jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)[a-z]*\\.?";
    private static final String WEEKDAY = "(?:mon|tue|tues|wed|thu|thur|thurs|fri|sat|sun)(?:day|sday|nesday|rsday|urday)?";
    private static final Pattern TIME = Pattern.compile("(?i)^(?:" + CLOCK
            + "|yesterday|today|now|just now|" + WEEKDAY
            + "|\\d{1,2}[/.-]\\d{1,2}[/.-]\\d{2,4}|" + MONTH + "\\s+\\d{1,2}(?:,?\\s+\\d{4})?|\\d{1,2}\\s+" + MONTH + "(?:\\s+\\d{4})?"
            + "|\\d+\\s*(?:s|m|h|d|w|y|sec|secs|min|mins|minutes?|hr|hrs|hours?|days?|wk|wks|weeks?)(?:\\s+ago)?)$");
    private static final Pattern COUNT = Pattern.compile("^(\\d{1,4})\\+?$");
    private static final Pattern UNREAD_WORDS = Pattern.compile(
            "(?i)^(\\d{1,4}\\+?)\\s+(?:new|unread)\\s+messages?$|^(?:new message|unread|unread message|new messages)$"
                    + "|^(\\d{1,4})\\s+unread(?:\\s+(?:messages?|chats?))?$");
    /** Icons on the owner's own last message. */
    private static final Pattern OWN_TICK = Pattern.compile("(?i)^(?:read|seen|delivered|sent|pending|message read|message delivered"
            + "|message sent|double tick|blue ticks?)$");
    private static final Pattern MUTED = Pattern.compile("(?i)^(?:muted|muted chat|chat muted|mute|notifications? (?:muted|off)"
            + "|silenced)$");
    private static final Pattern PINNED = Pattern.compile("(?i)^(?:pinned|pinned chat|pin)$");
    private static final Pattern INVISIBLE = Pattern.compile("[\\u200b\\u200e\\u200f\\u2066-\\u2069\\ufeff]");
    private static final Pattern ODD_SPACE = Pattern.compile("[\\u00a0\\u2007\\u2009\\u202f]");
    /** "Ravi: hi", "~ Ravi: hi", "+91 98765 43210: hi", "You: hi". */
    private static final Pattern SENDER_PREFIX = Pattern.compile(
            "^(~\\s?)?((?:\\+[\\d ()-]{8,18})|(?:[\\p{L}][\\p{L}\\p{M}.'’-]*(?:\\s+[\\p{L}][\\p{L}\\p{M}.'’-]*){0,2}))\\s*:\\s+(.+)$",
            Pattern.DOTALL);
    /** Labels before a colon that are part of a message, not a sender ("Note: ...", "Reminder: ..."). */
    private static final Pattern NOT_SENDER = Pattern.compile(
            "(?i)^(?:note|reminder|ps|p\\.s|fyi|update|important|alert|urgent|re|fw|fwd|subject|ref|ans|answer|question|q|a|tip"
                    + "|warning|ok|okay|time|date|venue|address|link|location|otp|code|hi|hello|hey|dear|sorry|thanks|done)$");

    static String clean(String s) {
        if (s == null) return "";
        return ODD_SPACE.matcher(INVISIBLE.matcher(s).replaceAll("")).replaceAll(" ").replaceAll("\\s+", " ").trim();
    }

    static boolean isTime(String s) {
        return TIME.matcher(clean(s).replaceAll("^[·•]\\s*", "")).matches();
    }

    /** The number in an unread badge ("3", "12", "99+"), or -1 when it isn't one. */
    static int count(String s) {
        Matcher m = COUNT.matcher(clean(s));
        if (!m.matches()) return -1;
        int n = Integer.parseInt(m.group(1));
        return n > 0 && n < 10000 ? n : -1;
    }

    /** "3 unread messages", "4+ new messages" -> 3, 4; "Unread", "New message" -> -1 meaning "some"; else 0. */
    static int unreadWords(String s) {
        Matcher m = UNREAD_WORDS.matcher(clean(s));
        if (!m.matches()) return 0;
        String n = m.group(1) != null ? m.group(1) : m.group(2);
        if (n == null) return -1;
        return Integer.parseInt(n.replace("+", ""));
    }

    static boolean isOwnTick(String s) {
        return OWN_TICK.matcher(clean(s)).matches();
    }

    static boolean isMuted(String s) {
        return MUTED.matcher(clean(s)).matches();
    }

    static boolean isPinned(String s) {
        return PINNED.matcher(clean(s)).matches();
    }

    /** "You: ok" -> true. */
    static boolean startsWithYou(String s) {
        return clean(s).toLowerCase(Locale.ROOT).matches("^(?:you|me)\\s*:\\s*.*");
    }

    /**
     * Splits "Ravi: see you" into {"Ravi", "see you"}; null when the text has no sender prefix
     * (or the word before the colon is a label like "Note").
     */
    static String[] senderPrefix(String s) {
        Matcher m = SENDER_PREFIX.matcher(clean(s));
        if (!m.matches()) return null;
        String who = m.group(2).trim();
        if (NOT_SENDER.matcher(who).matches()) return null;
        return new String[]{who, m.group(3).trim()};
    }

    /** A phone number shown as a name ("+91 98765 43210", "98765 43210"). */
    static boolean looksLikeNumber(String s) {
        String t = clean(s).replaceAll("[\\s()-]", "");
        return t.matches("\\+?\\d{7,15}");
    }
}
