package com.example.voiceassistant.features.datareview;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Masks a sentence before it enters the replay corpus: every number becomes {n}, every name becomes {name} (a word right
 * after a person verb or preposition that is not an ordinary word), emails and links are cut. Pure. Errs on masking more.
 */
public final class Masker {
    private Masker() {}

    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)+");
    private static final Pattern LINK = Pattern.compile("(?i)\\bhttps?://\\S+|\\bwww\\.\\S+");
    private static final Pattern NUMBER = Pattern.compile("\\d+(?:[.,:/-]\\d+)*");
    /** Words after which a name usually comes. */
    private static final Set<String> BEFORE_NAME = new HashSet<>(Arrays.asList("call", "ring", "dial", "phone", "text", "message", "msg",
            "tell", "ask", "remind", "email", "mail", "whatsapp", "ping", "to", "from", "with", "for", "and", "wish", "congratulate",
            "is", "named", "called", "about", "meet", "meeting", "visit", "invite", "pay", "paid", "owe", "owes", "send", "reply"));
    /** Ordinary words that are never treated as names. */
    private static final Set<String> COMMON = new HashSet<>(Arrays.asList(
            "a", "an", "the", "my", "me", "your", "our", "his", "her", "their", "this", "that", "it", "him", "them", "us", "i", "you", "we",
            "he", "she", "they", "all", "every", "some", "any", "one", "no", "not", "now", "today", "tomorrow", "yesterday", "tonight",
            "morning", "evening", "night", "afternoon", "week", "month", "year", "day", "hour", "hours", "minute", "minutes", "am", "pm",
            "back", "home", "office", "work", "later", "soon", "again", "please", "jarvis", "everyone", "anyone", "someone", "mom", "mum",
            "dad", "amma", "appa", "wife", "husband", "son", "daughter", "brother", "sister", "boss", "friend", "family", "group", "team",
            "doctor", "on", "in", "at", "of", "by", "up", "down", "out", "off", "over", "what", "when", "where", "who", "how", "why", "which",
            "milk", "bread", "rice", "money", "rupees", "rs", "price", "weather", "news", "music", "song", "video", "photo", "photos", "alarm",
            "reminder", "timer", "list", "note", "notes", "message", "messages", "email", "call", "calls", "phone", "battery", "wifi",
            "bluetooth", "torch", "light", "volume", "the", "be", "do", "go", "get", "set", "turn", "open", "close", "play", "stop", "start",
            "buy", "order", "check", "find", "show", "read", "send", "make", "take", "give", "good", "bad", "new", "last", "next", "first",
            "happy", "birthday", "late", "early", "meeting", "lunch", "dinner", "breakfast", "school", "college", "bank", "shop", "market",
            "whatsapp", "telegram", "gmail", "google", "youtube", "spotify", "amazon", "flipkart", "swiggy", "zomato", "tamil", "english",
            "if", "then", "so", "but", "or", "too", "very", "much", "many", "more", "less", "is", "are", "was", "were", "will", "can",
            "could", "should", "would", "have", "has", "had", "don't", "dont", "about", "say", "said", "know", "remember", "forget"));
    private static final Pattern WORD = Pattern.compile("[\\p{L}']+");

    public static String mask(String sentence) {
        if (sentence == null) return "";
        // the misses list keeps Redactor-scrubbed words: its placeholders become ours
        String s = sentence.replace("[number]", "{n}").replace("[email]", "{email}").replace("[private]", "{private}");
        s = EMAIL.matcher(s).replaceAll("{email}");
        s = LINK.matcher(s).replaceAll("{link}");
        s = NUMBER.matcher(s).replaceAll("{n}");
        StringBuilder out = new StringBuilder();
        Matcher m = WORD.matcher(s);
        int at = 0;
        String prev = "";
        while (m.find()) {
            String w = m.group();
            String lw = w.toLowerCase(Locale.ROOT);
            String base = lw.endsWith("'s") ? lw.substring(0, lw.length() - 2) : lw;
            boolean name = (BEFORE_NAME.contains(prev) || prev.equals("{name}")) && !COMMON.contains(base) && !BEFORE_NAME.contains(base)
                    && base.length() > 1;
            // a capitalised word in the middle of a sentence is a name too ("message Priya")
            if (!name && m.start() > 0 && Character.isUpperCase(w.charAt(0)) && !COMMON.contains(base) && !base.equals("i")) name = true;
            out.append(s, at, m.start());
            if (name) {
                out.append("{name}").append(lw.endsWith("'s") ? "'s" : "");
                prev = "{name}";
            } else {
                out.append(w);
                prev = lw;
            }
            at = m.end();
        }
        out.append(s.substring(at));
        return out.toString().replaceAll("\\s+", " ").trim();
    }
}
