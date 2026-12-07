package com.example.voiceassistant.features.understand;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Words for the matcher: tokenising, contractions, a light stemmer, near-synonym classes and word weights. Pure. */
final class Lexicon {
    private Lexicon() {}

    /** Words that carry no meaning of their own in a request. */
    private static final Set<String> STOP = new HashSet<>(java.util.Arrays.asList(
            "a", "an", "the", "of", "to", "my", "me", "i", "you", "your", "is", "are", "am", "was", "were", "be", "been", "do", "does", "did",
            "have", "has", "had", "can", "could", "would", "will", "should", "shall", "please", "for", "in", "on", "at", "it", "this", "that",
            "with", "and", "or", "also", "just", "some", "any", "us", "we", "our", "so", "then", "kindly", "jarvis", "there", "about", "by",
            "from", "into", "as", "up", "out", "one", "if", "than", "other", "all", "very", "really", "much", "many", "regularly", "exactly", "right", "actually", "currently", "while"));
    /** Words that matter a little (verbs of asking and question words). */
    private static final Set<String> WEAK = new HashSet<>(java.util.Arrays.asList(
            "tell", "give", "show", "get", "want", "need", "let", "make", "put", "what", "which", "how", "now", "when", "who", "why", "whom", "wh"));
    /** Words only a particular kind of request uses: one of them is enough to anchor a match. */
    private static final Set<String> DOMAIN = new HashSet<>(java.util.Arrays.asList(
            "spend", "gst", "subscription", "standup", "rahu", "kalam", "panchang", "watchlist", "nifty", "sensex", "dividend", "medicine", "bp", "insurance", "ration",
            "aadhaar", "pan", "vault", "torch", "whatsapp", "telegram", "alarm", "timer", "pomodoro", "github", "okhttp", "hex", "hexadecimal", "sip", "nse", "scam",
            "countdown", "balance", "expiry", "expire", "expir", "digest", "briefing", "screening", "calendar", "tip", "discount"));
    private static final Set<String> CURRENCY = new HashSet<>(java.util.Arrays.asList("rupee", "rupees", "rs", "inr"));

    private static final Map<String, String> SYN = new HashMap<>();

    private static void syn(String concept, String... words) {
        for (String w : words) SYN.put(w, concept);
    }

    static {
        syn("call", "call", "ring", "phone", "dial", "buzz");
        syn("message", "message", "msg", "sms", "text", "ping");
        syn("mail", "mail", "email", "gmail");
        syn("medicine", "medicine", "tablet", "pill", "medication", "capsule", "drug", "med");
        syn("forget", "forgot", "forgotten", "forget");
        syn("summary", "summary", "summarise", "summarize", "recap", "digest", "sum");
        syn("plan", "plan", "schedule", "agenda", "timetable", "organise", "organize", "arrange");
        syn("check", "check", "see", "view", "look", "display");
        syn("brief", "brief", "briefing", "update");
        syn("money", "money", "cash");
        syn("price", "price", "rate", "quote", "value");
        syn("stock", "stock", "share", "equity");
        syn("doing", "doing", "performing", "status", "trading");
        syn("simple", "simple", "easy", "plain", "simply", "basic", "easier");
        syn("big", "big", "large", "bigger", "larger", "huge");
        syn("scam", "scam", "fraud", "fake", "phishing", "cheat", "genuine");
        syn("torch", "torch", "flashlight");
        syn("on", "on", "enable", "activate");
        syn("off", "off", "disable", "deactivate");
        syn("tomorrow", "tomorrow", "tmrw", "tomorow");
        syn("purchase", "buy", "bought", "purchase", "purchased");
        syn("location", "location", "whereabout");
        syn("park", "park", "parked", "parking");
        syn("inform", "inform", "notify", "alert");
        syn("pending", "pending", "outstanding", "left", "undone");
        syn("missed", "miss", "missed");
        syn("go", "go", "reach");
        syn("navigate", "navigate", "navigation", "direction", "route", "guide");
        syn("panchang", "panchang", "panchangam", "panchangham");
        syn("holiday", "holiday", "holidays");
        syn("spend", "spend", "spent", "spending", "expense");
        syn("concentrate", "concentrate", "focus");
        syn("want", "want", "need", "wish", "wanna");
        syn("talk", "talk", "talked", "speak", "spoke", "spoken", "speaking");
        syn("stop", "stop", "pause", "hold");
        syn("fuel", "fuel", "petrol");
        syn("wake", "wake");
        syn("delete", "delete", "remove", "erase", "clear");
    }

    private static final Set<String> BE_CONTRACTIONS = new HashSet<>(java.util.Arrays.asList(
            "what", "who", "how", "where", "when", "there", "here", "that", "it", "he", "she", "why", "which"));

    /** Lower-case words with contractions expanded and punctuation gone. Digits and "%" survive; "ravi's" becomes "ravi". */
    static List<String> words(String sentence) {
        String s = sentence == null ? "" : sentence.toLowerCase(Locale.ROOT);
        s = s.replace("text to speech", "speech synthesis").replace("’", "'").replace("stand-up", "standup").replace("stand up", "standup").replace("wi-fi", "wifi")
                .replace("rahukalam", "rahu kalam").replace("rahukaalam", "rahu kalam").replace("e-mail", "email")
                .replace("watch list", "watchlist").replace("whats app", "whatsapp").replace("what's app", "whatsapp")
                .replace("%", " percent ").replace("per cent", "percent").replace("won't", "will not").replace("can't", "can not")
                .replace("n't", " not").replace("'m", " am").replace("'ll", " will").replace("'ve", " have").replace("'re", " are")
                .replace("'d", " would").replace("let's", "let us");
        List<String> out = new ArrayList<>();
        for (String raw : s.split("[^\\p{L}\\p{N}'.:]+")) {
            String w = raw.replaceAll("^[.:']+|[.:']+$", "");
            if (w.isEmpty()) continue;
            if (w.endsWith("'s")) {
                String base = w.substring(0, w.length() - 2);
                if (BE_CONTRACTIONS.contains(base)) {
                    out.add(base);
                    out.add("is");
                    continue;
                }
                w = base;
            }
            w = w.replace("'", "");
            if (!w.isEmpty()) out.add(w);
        }
        return out;
    }

    static boolean isNumber(String w) {
        return w.matches("\\d[\\d.:]*") || NUMBER_WORDS.contains(w);
    }

    private static final Set<String> NUMBER_WORDS = new HashSet<>(java.util.Arrays.asList(
            "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve", "fifteen", "twenty", "thirty",
            "forty", "fifty", "hundred", "thousand", "lakh", "half", "quarter"));

    /** A crude stem: plural, -ing and -ed endings go, so "tablets" and "tablet" meet. */
    static String stem(String w) {
        if (w.length() <= 3 || isNumber(w)) return w;
        if (w.endsWith("ies") && w.length() > 4) return w.substring(0, w.length() - 3) + "y";
        if (w.endsWith("ing") && w.length() > 5) {
            String b = w.substring(0, w.length() - 3);
            if (b.length() > 2 && b.charAt(b.length() - 1) == b.charAt(b.length() - 2) && "bdgmnprt".indexOf(b.charAt(b.length() - 1)) >= 0) b = b.substring(0, b.length() - 1);
            return b;
        }
        if (w.endsWith("ed") && w.length() > 4) return w.substring(0, w.length() - 2);
        if (w.endsWith("es") && w.length() > 4 && (w.endsWith("ses") || w.endsWith("xes") || w.endsWith("ches") || w.endsWith("shes"))) return w.substring(0, w.length() - 2);
        if (w.endsWith("s") && !w.endsWith("ss") && !w.endsWith("us") && !w.endsWith("is")) return w.substring(0, w.length() - 1);
        if (w.endsWith("e") && w.length() > 4) return w.substring(0, w.length() - 1);
        return w;
    }

    /** The concept a word stands for: its synonym class, else its stem. */
    static String concept(String w) {
        String c = SYN.get(w);
        if (c != null) return c;
        String s = stem(w);
        c = SYN.get(s);
        return c != null ? c : s;
    }

    /** How much a word counts when comparing sentences: 0 for filler, small for question and asking words. */
    static double weight(String word) {
        if (STOP.contains(word)) return 0;
        if (WEAK.contains(word)) return 0.45;
        if (isNumber(word) || CURRENCY.contains(word)) return 0.3;
        return DOMAIN.contains(concept(word)) ? 1.5 : 1.0;
    }

    /** True when two concepts are the same or a one-letter slip apart (long words only). */
    static boolean similar(String a, String b) {
        if (a.equals(b)) return true;
        if (a.length() < 6 || b.length() < 6 || Math.abs(a.length() - b.length()) > 1) return false;
        return editDistance(a, b) <= 1;
    }

    private static int editDistance(String a, String b) {
        int[] prev = new int[b.length() + 1];
        int[] cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                cur[j] = Math.min(Math.min(cur[j - 1], prev[j]) + 1, prev[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
            }
            int[] t = prev;
            prev = cur;
            cur = t;
        }
        return prev[b.length()];
    }
}
