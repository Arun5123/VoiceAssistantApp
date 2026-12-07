package com.example.voiceassistant.features.vocabulary;

import com.example.voiceassistant.utils.TextMatcher;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The vocabulary phrasings, each anchored to the whole utterance so they can't take other
 * features' commands ("remember that ...", "spell necessary", "what words have I learned").
 * Pure Java.
 */
final class VocabularyCommands {
    private VocabularyCommands() {}

    enum Type { LEARN, ASK, LIST, FORGET }

    static final class Parsed {
        final Type type;
        /** The word as said in the command (LEARN, FORGET), else "". */
        final String phrase;

        Parsed(Type type, String phrase) {
            this.type = type;
            this.phrase = phrase == null ? "" : phrase.trim();
        }
    }

    private static final String LEAD = "^(?:(?:please|jarvis|hey jarvis|ok jarvis|okay jarvis|can you|could you|would you|will you|i want you to|try to)\\s+)*";
    /** "... to your vocabulary" may close any of them ("save the word Kaushik to your vocabulary"). */
    private static final String TAIL = "(?:\\s+(?:please|jarvis|now|from now on|for me"
            + "|(?:to|in|into|from) (?:your|my) (?:vocabulary|dictionary|word list|learned words)))*$";

    private static final Pattern LEARN = Pattern.compile(LEAD + "(?:"
            + "(?:learn|remember|memori[sz]e|save|note) (?:the |this |a )?(?:new )?(?:name|word|spelling(?: of)?)"
            + "|(?:learn|remember) how to spell"
            + "|learn to (?:spell|recogni[sz]e|hear)"
            + ") (.+?)" + TAIL);
    private static final Pattern ADD_TO = Pattern.compile(LEAD
            + "(?:add|save|put) (.+?) (?:to|in|into) (?:your|my) (?:vocabulary|dictionary|word list)" + TAIL);
    private static final Pattern ASK = Pattern.compile(LEAD + "(?:"
            + "learn (?:a |this |my )?(?:new )?name"
            + "|learn (?:some )?new names"
            + "|(?:let me |can i |i want to |i'd like to |i would like to )?teach you (?:a |some |my |this )?(?:new )?(?:word|name|words|names|spelling)"
            + "|learn (?:a |the )?spelling"
            + ")" + TAIL);
    private static final Pattern LIST = Pattern.compile(LEAD + "(?:"
            + "(?:what|which) (?:new |other )?(?:words|names) (?:have|did) you (?:learn(?:ed|t)?|picked up|pick up)(?: from me)?(?: so far)?"
            + "|(?:what|which) (?:words|names) (?:do you know|have i taught you|did i teach you)"
            + "|(?:list|tell me|say|read|show)(?: me)? (?:all )?(?:the )?(?:words|names) (?:you(?:'?ve| have)? learn(?:ed|t)|i(?:'?ve| have)? taught you)"
            + "|(?:list|tell me|read|show)(?: me)? (?:all )?your (?:learn(?:ed|t) |custom |new )?(?:words|vocabulary|names)"
            + "|(?:what'?s|what is) in your vocabulary"
            + ")" + TAIL);
    private static final Pattern FORGET = Pattern.compile(LEAD + "(?:"
            + "(?:remove|delete|drop|forget) (?:the (?:word|name) )?(.+?) from (?:your|my) (?:vocabulary|dictionary|word list|learned words)"
            + "|(?:forget|unlearn|remove|delete) (?:the )?(?:learn(?:ed|t) |custom )?(?:word|name|spelling(?: of)?) (.+?)"
            + "|unlearn (.+?)"
            + ")" + TAIL);
    /**
     * Sentences, not names: "remember the name of my doctor is ..." belongs to memories, "save the
     * name Ravi as my brother" to nicknames, "learn a new word every day" to the dictionary.
     */
    private static final Pattern SENTENCE = Pattern.compile("^(?:of|for|that|today|tomorrow|every ?day|daily|each day)\\b"
            + "|\\b(?:is|are|was|were|means|as|from|to|into|in (?:tamil|english))\\b");

    static Parsed parse(String command) {
        if (command == null) return null;
        String c = command.trim().toLowerCase(java.util.Locale.ROOT).replaceAll("\\s+", " ");
        if (c.isEmpty()) return null;
        if (LIST.matcher(c).matches()) return new Parsed(Type.LIST, "");
        if (ASK.matcher(c).matches()) return new Parsed(Type.ASK, "");
        Matcher f = FORGET.matcher(c);
        if (f.matches()) {
            String p = first(f);
            if (p != null && wordLike(p)) return new Parsed(Type.FORGET, p);
        }
        Matcher m = LEARN.matcher(c);
        if (m.matches() && wordLike(m.group(1))) return new Parsed(Type.LEARN, m.group(1));
        Matcher a = ADD_TO.matcher(c);
        if (a.matches() && wordLike(a.group(1))) return new Parsed(Type.LEARN, a.group(1));
        return null;
    }

    /**
     * The same part of the utterance as spoken, keeping its capitals ("Kaushik"), when the
     * original was English; else {@code fallback}.
     */
    static String phraseAsSpoken(String original, String fallback) {
        if (original == null || original.isEmpty() || fallback == null || fallback.isEmpty()) return fallback;
        String o = original.trim().replaceAll("[?!]+$", "");
        String lower = o.toLowerCase(java.util.Locale.ROOT);
        if (lower.length() != o.length()) return fallback; // lower-casing changed the indexes ("İ")
        int at = lower.lastIndexOf(fallback.toLowerCase(java.util.Locale.ROOT));
        return at >= 0 && at + fallback.length() <= o.length() ? o.substring(at, at + fallback.length()) : fallback;
    }

    /**
     * The command parsed from the spoken original when it reads the same way. The router's clean-up
     * collapses stutters ("a a" to "a"), which loses letters in "learn the name s a a r a".
     */
    static Parsed fromOriginal(String original, Parsed cleaned) {
        if (original == null || cleaned == null || cleaned.type != Type.LEARN) return cleaned;
        Parsed p = parse(TextMatcher.normalize(original));
        return p != null && p.type == cleaned.type ? p : cleaned;
    }

    private static boolean wordLike(String phrase) {
        String p = phrase.trim();
        if (p.isEmpty() || SENTENCE.matcher(p).find()) return false;
        // Spelled letters can be many "words"; a name is at most a few.
        return Spelling.spelledWord(p) != null || p.split(" ").length <= 4;
    }

    private static String first(Matcher m) {
        for (int i = 1; i <= m.groupCount(); i++) if (m.group(i) != null) return m.group(i);
        return null;
    }
}
