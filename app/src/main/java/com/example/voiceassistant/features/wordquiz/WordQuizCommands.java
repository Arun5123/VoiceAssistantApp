package com.example.voiceassistant.features.wordquiz;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The word-quiz phrases, narrow on purpose so a general "quiz me" stays with the games and
 * "word of the day" stays with the dictionary. Pure Java.
 */
final class WordQuizCommands {
    private WordQuizCommands() {}

    enum Type { QUIZ, STATS, LIST, ON, OFF }

    private static final Pattern QUIZ = Pattern.compile(
            "^(?:(?:please|can you|could you|jarvis|let's|lets)\\s+)*(?:"
                    + "(?:quiz|test) me on (?:my |the )?(?:english )?(?:new |recent )?(?:vocabulary|vocab)(?: words)?(?: (?:i(?:'?ve| have)? learn(?:ed|t)?))?"
                    + "|(?:quiz|test) me on (?:my|the|my new|my recent|new|recent) (?:english )?(?:new )?words(?: (?:i(?:'?ve| have)? learn(?:ed|t)?))?"
                    + "|(?:quiz|test) me on (?:the )?words (?:i(?:'?ve| have)? learn(?:ed|t)?)"
                    + "|(?:quiz|test) me on (?:the |my )?words? of the day"
                    + "|test (?:my|me on my) (?:english )?(?:vocabulary|vocab|words)"
                    + "|(?:start |do |take |have |give me |play )?(?:a |the |my |another )?(?:quick |short |small |new )?"
                    + "(?:english )?(?:vocabulary|vocab|word|words) (?:quiz|test)"
                    + "|check my (?:english )?vocabulary"
                    + "|revise (?:my|the) (?:new )?words"
                    + ")(?: (?:please|now|jarvis|today|again))?$");
    private static final Pattern STATS = Pattern.compile(
            "\\bhow many (?:new |english )?words (?:have i|did i|i have|i'?ve|have i already|do i) (?:learn(?:ed|t)?|know)\\b"
                    + "|\\b(?:my|what's my|whats my|what is my) (?:vocabulary|vocab|word quiz|words?) (?:score|progress)\\b"
                    + "|\\bhow am i doing (?:with|on) (?:my )?(?:new )?(?:words|vocabulary)\\b");
    private static final Pattern LIST = Pattern.compile(
            "\\b(?:what|which) (?:new |english )?words (?:have i|did i|i have|i'?ve) (?:learn(?:ed|t)?)\\b"
                    + "|\\b(?:what|which) are (?:the |my )?(?:new )?words i(?:'?ve| have)? learn(?:ed|t)?\\b"
                    + "|\\b(?:list|tell me|say) (?:all )?(?:the |my )?words i(?:'?ve| have)? learn(?:ed|t)?\\b");
    /** Needs "evening/daily" or the plural, so "start a word quiz" starts one instead. */
    private static final Pattern TOGGLE = Pattern.compile(
            "\\b(stop|start|turn off|turn on|no more|resume|pause|enable|disable)\\b.*"
                    + "\\b(?:(?:evening|daily|nightly) (?:word|words|vocabulary) quiz(?:zes)?|(?:word|vocabulary) quizzes)\\b");
    /**
     * "Stop the word quiz" said as a new command (a running quiz takes "stop" itself) turns the
     * evening question off; "turn on the word quiz" turns it back on. "Start the word quiz" starts one.
     */
    private static final Pattern OFF_ONE = Pattern.compile(
            "^(?:please )?(?:stop|turn off|switch off|disable|pause|cancel) (?:the |my )?(?:word|vocabulary) quiz(?: please)?$");
    private static final Pattern ON_ONE = Pattern.compile(
            "^(?:please )?(?:turn on|switch on|enable) (?:the |my )?(?:word|vocabulary) quiz(?: please)?$");

    static Type parse(String command) {
        if (command == null) return null;
        String c = command.trim().toLowerCase(java.util.Locale.ROOT).replaceAll("\\s+", " ");
        Matcher t = TOGGLE.matcher(c);
        if (t.find()) {
            return t.group(1).matches("start|turn on|resume|enable") ? Type.ON : Type.OFF;
        }
        if (OFF_ONE.matcher(c).matches()) return Type.OFF;
        if (ON_ONE.matcher(c).matches()) return Type.ON;
        if (QUIZ.matcher(c).matches()) return Type.QUIZ;
        if (STATS.matcher(c).find()) return Type.STATS;
        if (LIST.matcher(c).find()) return Type.LIST;
        return null;
    }
}
