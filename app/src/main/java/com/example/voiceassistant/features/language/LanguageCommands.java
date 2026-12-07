package com.example.voiceassistant.features.language;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses the explicit language-help phrasings: translation, dictionary meaning, synonyms,
 * antonyms, spelling, pronunciation and word of the day. Every pattern is anchored to the whole
 * (normalised English) sentence so general questions are never stolen. Pure Java for unit tests.
 */
public final class LanguageCommands {
    public enum Type { TRANSLATE, DEFINE, SYNONYMS, ANTONYMS, SPELL, PRONOUNCE, WORD_OF_DAY, NEW_WORD }

    public static final class Command {
        public final Type type;
        /** The word/phrase to look up or the text to translate. */
        public final String text;
        /** Target language for TRANSLATE, else null. */
        public final Languages.Language language;

        Command(Type type, String text, Languages.Language language) {
            this.type = type;
            this.text = text;
            this.language = language;
        }
    }

    private static final String LANG = "(" + Languages.namesRegex() + ")(?: language)?";
    // A looked-up word or short phrase ("give up", "ad hoc"): 1-3 words.
    private static final String WORD = "(?:the word |the term |word )?([a-z][a-z'-]*(?: [a-z][a-z'-]*){0,2})";

    private static final Pattern[] TRANSLATE_TEXT_FIRST = {
            Pattern.compile("^translate (.+?) (?:to|into|in) " + LANG + "$"),
            Pattern.compile("^how (?:do|would|can|should) (?:you|i|we) (?:say|write|tell) (.+?) in " + LANG + "$"),
            Pattern.compile("^how to (?:say|write) (.+?) in " + LANG + "$"),
            Pattern.compile("^what(?:'s| is) (?:the )?(?:meaning of |translation of )?(.+?) in " + LANG + "$"),
            Pattern.compile("^(?:the )?(?:meaning|translation) of (.+?) in " + LANG + "$"),
            Pattern.compile("^say (.+?) in " + LANG + "$"),
    };
    // "translate to hindi" with no text: Jarvis asks what to translate.
    private static final Pattern TRANSLATE_NO_TEXT = Pattern.compile("^(?:start )?translat(?:e|ing|ion) (?:to|into) " + LANG + "$");
    private static final Pattern[] TRANSLATE_LANG_FIRST = {
            Pattern.compile("^translate (?:to|into) " + LANG + " (.+)$"),
            Pattern.compile("^what(?:'s| is) (?:the )?" + LANG + " (?:word |term )?for (.+)$"),
            Pattern.compile("^(?:the )?" + LANG + " (?:word |term )?for (.+)$"),
    };

    private static final Pattern[] DEFINE = {
            Pattern.compile("^(?:what(?:'s| is) )?(?:the )?(?:meaning|definition|dictionary meaning) of " + WORD + "$"),
            Pattern.compile("^define " + WORD + "$"),
            Pattern.compile("^what does " + WORD + " mean$"),
            Pattern.compile("^what is meant by " + WORD + "$"),
            Pattern.compile("^(?:look up|lookup) " + WORD + " in the dictionary$"),
    };
    private static final Pattern[] SYNONYMS = {
            Pattern.compile("^(?:what (?:is|are) )?(?:the |a |some |other )?(?:synonyms?|other words?|another word|similar words?) (?:for|of) " + WORD + "$"),
            Pattern.compile("^(?:give me |tell me )?(?:a |some )?(?:synonyms?|similar words?) (?:for|of) " + WORD + "$"),
            Pattern.compile("^(?:what(?:'s| is) )?another word for " + WORD + "$"),
    };
    private static final Pattern[] ANTONYMS = {
            Pattern.compile("^(?:what(?:'s| is| are) )?(?:the |an |some )?(?:opposite(?: word)?|antonyms?) (?:of|for) " + WORD + "$"),
            Pattern.compile("^(?:give me |tell me )?(?:the |an |some )?(?:opposite(?: word)?|antonyms?) (?:of|for) " + WORD + "$"),
    };
    private static final Pattern[] SPELL = {
            Pattern.compile("^(?:how (?:do (?:you|i)|to|should i) |can you |could you )?spell " + WORD + "$"),
            Pattern.compile("^(?:what(?:'s| is) )?(?:the )?spelling (?:of|for) " + WORD + "$"),
    };
    private static final Pattern[] PRONOUNCE = {
            Pattern.compile("^(?:how (?:do (?:you|i)|to|should i|can i) |can you |could you )?pronounce " + WORD + "$"),
            Pattern.compile("^(?:what(?:'s| is) )?(?:the )?(?:correct |right )?pronunciation (?:of|for) " + WORD + "$"),
            Pattern.compile("^how is " + WORD + " pronounced$"),
    };
    private static final Pattern WORD_OF_DAY = Pattern.compile(
            "^(?:what(?:'s| is) |tell me |give me )?(?:the |today's |todays )?word of the day(?: today)?$");
    private static final Pattern NEW_WORD = Pattern.compile(
            "^(?:teach me|tell me|give me) (?:a |one )?(?:new|another|more) (?:english )?word(?: today)?$|^(?:another|one more) new word$");

    // "meaning of life" and "define success for me" style questions are philosophy, not dictionary.
    private static final Pattern NOT_A_WORD = Pattern.compile(
            "^(?:life|love|this|that|it|my name|your name|this word|that word|the word|it all|all this|all that)$");
    // "translate this to hindi": a translation with no text yet; Jarvis asks for it.
    private static final Pattern PRONOUN = Pattern.compile("^(?:this|that|it|these|those|something|this for me|it again|that again)$");
    // "what's the news in tamil", "what is the weather in hindi" ask for content in a reply language,
    // they are not translations; leave them to the web answers.
    private static final Pattern TOPIC = Pattern.compile(
            "^(?:the )?(?:latest |today's |todays )?(?:news|headlines?|weather|forecast|temperature|time|date|day|score|scores|update|updates)$");

    private LanguageCommands() {}

    /** The parsed command, or null when the sentence isn't one of ours. */
    public static Command parse(String command) {
        if (command == null) return null;
        String c = clean(command);
        if (c.isEmpty()) return null;

        if (WORD_OF_DAY.matcher(c).matches()) return new Command(Type.WORD_OF_DAY, "", null);
        if (NEW_WORD.matcher(c).matches()) return new Command(Type.NEW_WORD, "", null);

        Matcher noText = TRANSLATE_NO_TEXT.matcher(c);
        if (noText.matches()) {
            Languages.Language lang = Languages.find(noText.group(1));
            return lang == null ? null : new Command(Type.TRANSLATE, "", lang);
        }
        for (int i = 0; i < TRANSLATE_TEXT_FIRST.length; i++) {
            Matcher m = TRANSLATE_TEXT_FIRST[i].matcher(c);
            // Only "translate ..." itself may leave the text for a follow-up question.
            if (m.matches()) return translate(m.group(1), m.group(2), i == 0, i == 3);
        }
        for (int i = 0; i < TRANSLATE_LANG_FIRST.length; i++) {
            Matcher m = TRANSLATE_LANG_FIRST[i].matcher(c);
            if (m.matches()) return translate(m.group(2), m.group(1), i == 0, false);
        }
        Command cmd = word(c, DEFINE, Type.DEFINE);
        if (cmd == null) cmd = word(c, SYNONYMS, Type.SYNONYMS);
        if (cmd == null) cmd = word(c, ANTONYMS, Type.ANTONYMS);
        if (cmd == null) cmd = word(c, SPELL, Type.SPELL);
        if (cmd == null) cmd = word(c, PRONOUNCE, Type.PRONOUNCE);
        return cmd;
    }

    /**
     * {@code explicit}: the sentence starts with "translate", so "translate this to hindi" is still
     * ours (text "" means ask for it). "say it in tamil" is not; {@code whatIs}: "what's the news in
     * tamil" is a request for news, not a translation.
     */
    private static Command translate(String text, String languageName, boolean explicit, boolean whatIs) {
        String t = stripQuotes(text);
        Languages.Language lang = Languages.find(languageName);
        if (t.isEmpty() || lang == null) return null;
        if (PRONOUN.matcher(t).matches()) return explicit ? new Command(Type.TRANSLATE, "", lang) : null;
        if (whatIs && TOPIC.matcher(t).matches()) return null;
        return new Command(Type.TRANSLATE, t, lang);
    }

    private static Command word(String c, Pattern[] patterns, Type type) {
        for (Pattern p : patterns) {
            Matcher m = p.matcher(c);
            if (m.matches()) {
                String w = stripQuotes(m.group(1));
                if (w.isEmpty() || NOT_A_WORD.matcher(w).matches()) return null;
                return new Command(type, w, null);
            }
        }
        return null;
    }

    /** Drops the wake word, politeness and trailing fillers around the request. */
    static String clean(String command) {
        String c = command.toLowerCase(Locale.ROOT).trim().replaceAll("[?!,\"]", " ").replaceAll("\\s+", " ").trim();
        c = c.replaceAll("\\.$", "").trim();
        String before;
        do {
            before = c;
            c = c.replaceAll("^(?:hey |ok |okay )?jarvis ", "")
                    .replaceAll("^(?:please|kindly|can you|could you|would you|will you) (?=translate|tell|say|define|give|spell|pronounce)", "")
                    .replaceAll("^tell me (?=what|how|the meaning|meaning|the synonym|synonym|the opposite|opposite|the spelling|the pronunciation)", "")
                    .replaceAll("^(?:do you know |i want to know |i'd like to know )", "")
                    .replaceAll(" (?:please|for me|jarvis|sir)$", "")
                    .trim();
        } while (!c.equals(before));
        return c;
    }

    private static String stripQuotes(String s) {
        return s.replaceAll("^['\\s]+|['\\s]+$", "").replaceAll("\\s+", " ").trim();
    }
}
