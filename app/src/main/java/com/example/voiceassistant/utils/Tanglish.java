package com.example.voiceassistant.utils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Tamil spoken in English letters, the way the English recogniser writes it ("amma ku call pannu",
 * "naalaikku weather enna", "ravi ku message anuppu"), turned into the English command Jarvis
 * understands ("call amma", "what is the weather tomorrow", "send a message to ravi"). Only
 * applied when at least two Tamil words are heard, so plain English is left alone.
 */
public final class Tanglish {
    private Tanglish() {}

    /** Tamil words (as the recogniser spells them) to English. Empty: dropped ("pannu" = do). */
    private static final Map<String, String> WORDS = new HashMap<>();
    /** Verbs: they come last in Tamil and first in an English command. */
    private static final Set<String> VERBS = new HashSet<>(Arrays.asList("call", "send", "open", "tell", "play",
            "check", "remind", "stop", "show", "search", "set", "turn on", "turn off", "read"));
    /** Question words: last in Tamil, first in English. */
    private static final Set<String> QUESTIONS = new HashSet<>(Arrays.asList("what is", "when is", "how is", "who is",
            "how much is", "where is", "why is"));

    static {
        String[][] w = {
                {"pannu", ""}, {"pannunga", ""}, {"panna", ""}, {"pannidu", ""}, {"panniru", ""}, {"pannuda", ""},
                {"anuppu", "send"}, {"anupu", "send"}, {"anuppunga", "send"}, {"anupidu", "send"},
                {"kooppidu", "call"}, {"koopidu", "call"}, {"koopdu", "call"},
                {"thira", "open"}, {"thirai", "open"}, {"sollu", "tell"}, {"sollunga", "tell"}, {"solu", "tell"},
                {"podu", "play"}, {"paadu", "play"}, {"paaru", "check"}, {"paru", "check"}, {"kaattu", "show"}, {"kaatu", "show"},
                {"nyabagapaduthu", "remind"}, {"gyabagapaduthu", "remind"}, {"ninaivootu", "remind"},
                {"niruthu", "stop"}, {"nirutthu", "stop"}, {"thedu", "search"}, {"vei", "set"}, {"vai", "set"},
                {"enna", "what is"}, {"ennaa", "what is"}, {"eppo", "when is"}, {"eppodhu", "when is"}, {"eppadi", "how is"},
                {"yaaru", "who is"}, {"yaar", "who is"}, {"evlo", "how much is"}, {"evvalavu", "how much is"},
                {"enga", "where is"}, {"engae", "where is"}, {"yen", "why is"},
                {"inniki", "today"}, {"innaikku", "today"}, {"indru", "today"}, {"naalaikku", "tomorrow"}, {"naalai", "tomorrow"},
                {"nethu", "yesterday"}, {"netru", "yesterday"}, {"kaalaila", "in the morning"}, {"kaalai", "morning"},
                {"saayangalam", "in the evening"}, {"raathiri", "at night"}, {"rathiri", "at night"}, {"mani", "o'clock"},
                {"onnu", "1"}, {"rendu", "2"}, {"moonu", "3"}, {"naalu", "4"}, {"anju", "5"}, {"aaru", "6"},
                {"ezhu", "7"}, {"ettu", "8"}, {"onbadhu", "9"}, {"pathu", "10"},
                {"ku", "to"}, {"kku", "to"}, {"ukku", "to"}, {"la", "in"}, {"le", "in"}, {"oda", "'s"},
                {"nu", "saying"}, {"endru", "saying"}, {"apdinu", "saying"},
                {"konjam", ""}, {"please", ""}, {"da", ""}, {"di", ""}, {"ma", ""}, {"pa", ""}, {"sir", ""},
                {"paattu", "song"}, {"paatu", "song"}, {"seidhi", "news"}, {"seithi", "news"}, {"neram", "time"},
                {"mazhai", "rain"}, {"thanni", "water"}, {"veedu", "home"}, {"veetuku", "home"},
                {"satham", "volume"}, {"adhigam", "up"}, {"kammi", "down"}, {"velicham", "torch"},
                // Batch 12 (decision 14): the rest of the everyday words, still English out, still offline.
                {"venum", "need"}, {"venam", "not"}, {"illa", "no"}, {"illai", "no"}, {"naalaiku", "tomorrow"}, {"naalaiki", "tomorrow"},
                {"inniku", "today"}, {"innaiku", "today"}, {"ippo", "now"}, {"ippa", "now"}, {"ippodhu", "now"},
                {"marundhu", "medicine"}, {"marunthu", "medicine"}, {"maathirai", "tablet"}, {"mathirai", "tablet"},
                {"vaanilai", "weather"}, {"vanilai", "weather"}, {"thethi", "date"}, {"kizhamai", "day"}, {"evalo", "how much is"},
                {"irukku", ""}, {"irukkum", ""}, {"iruku", ""}, {"aagudhu", ""}, {"aachu", ""}, {"enakku", "me"},
                {"kooppidunga", "call"}, {"podunga", "play"}, {"kaattunga", "show"}, {"paarunga", "check"}, {"veinga", "set"},
                {"thirandhu", "open"}, {"anai", "off"}, {"anaichidu", "off"}, {"kootu", "up"}, {"kurai", "down"}, {"paadal", "song"},
        };
        for (String[] p : w) WORDS.put(p[0], p[1]);
    }

    /** Words that are clearly Tamil (not also English words like "la", "ma", "pa", "di"). */
    private static final Set<String> STRONG = new HashSet<>(Arrays.asList("pannu", "pannunga", "panna", "pannidu", "anuppu",
            "anupu", "kooppidu", "koopidu", "sollu", "sollunga", "podu", "paaru", "nyabagapaduthu", "niruthu", "nirutthu",
            "enna", "ennaa", "eppo", "eppadi", "yaaru", "evlo", "evvalavu", "enga", "inniki", "innaikku", "naalaikku",
            "nethu", "kaalaila", "saayangalam", "raathiri", "mani", "ku", "kku", "ukku", "nu", "konjam", "paattu", "mazhai",
            "thanni", "veetuku", "satham", "kammi", "velicham", "thira", "thedu", "seidhi", "anju", "rendu", "moonu",
            "venum", "naalaiku", "inniku", "innaiku", "ippo", "marundhu", "marunthu", "maathirai", "vaanilai", "kizhamai", "kooppidunga",
            "podunga", "kaattunga", "paarunga", "veinga", "thirandhu", "anaichidu", "kootu", "paadal"));

    /** Tanglish heard: at least two clearly Tamil words, in English letters. */
    public static boolean looksTanglish(String text) {
        if (text == null || !TextMatcher.isAscii(text)) return false;
        int n = 0;
        for (String t : tokens(text)) if (STRONG.contains(t)) n++;
        return n >= 2;
    }

    /** The English command for Tanglish ({@link #looksTanglish} first). */
    public static String toEnglish(String text) {
        List<String> words = new ArrayList<>();
        for (String t : tokens(text)) {
            String e = WORDS.get(t);
            if (e == null) words.add(t);
            else if (!e.isEmpty()) words.add(e);
        }
        // "... saying hi send message to ravi": Tamil puts the message before "nu".
        String verb = null;
        String question = null;
        for (int i = words.size() - 1; i >= 0 && (verb == null && question == null); i--) {
            String w = words.get(i);
            if (VERBS.contains(w)) verb = words.remove(i);
            else if (QUESTIONS.contains(w)) question = words.remove(i);
        }
        String rest = String.join(" ", words).replaceAll("\\s+", " ").trim();
        // Tamil says the day first ("tomorrow weather"); English last ("weather tomorrow").
        java.util.regex.Matcher day = java.util.regex.Pattern.compile(
                "^(today|tomorrow|yesterday|in the morning|in the evening|at night) (.+)$").matcher(rest);
        if (day.matches()) rest = day.group(2) + " " + day.group(1);
        // "ravi to call" -> "call ravi"; "amma to message send" -> "send a message to amma".
        String moved = rest.replaceAll("^(\\S+(?: \\S+)?) to (message|sms|whatsapp message)\\b", "$2 to $1");
        rest = !moved.equals(rest) ? moved : rest.replaceAll("^(\\S+(?: \\S+)?) to\\b", "to $1");
        String out;
        if (verb != null) {
            if (verb.equals("call")) out = "call " + rest.replaceAll("^to ", "");
            else if (verb.equals("send") && rest.matches(".*\\b(message|sms)\\b.*")) out = "send a " + rest;
            else if (verb.equals("remind")) out = "remind me " + rest.replaceAll("^to ", "to ");
            else out = verb + " " + rest;
        } else if (question != null) {
            out = question + " the " + rest;
        } else {
            out = rest;
        }
        // "send a message saying hi to ravi" -> keep "saying" last so the body is understood.
        out = out.replaceAll("^send a (.+?) saying (.+?) (message|sms)(.*)$", "send a $3$4 saying $2")
                .replaceAll("^send a (message|sms) to (\\S+(?: \\S+)?) saying (.+) saying$", "send a $1 to $2 saying $3");
        return out.replaceAll("\\bthe the\\b", "the").replaceAll("\\s+", " ").trim();
    }

    private static List<String> tokens(String text) {
        List<String> out = new ArrayList<>();
        for (String t : text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9' ]", " ").split("\\s+")) {
            if (t.isEmpty()) continue;
            // "ammaku", "ravikku": the dative stuck on the name.
            if (t.length() > 4 && t.endsWith("kku") && !STRONG.contains(t)) {
                out.add(t.substring(0, t.length() - 3));
                out.add("kku");
            } else {
                out.add(t);
            }
        }
        return out;
    }
}
