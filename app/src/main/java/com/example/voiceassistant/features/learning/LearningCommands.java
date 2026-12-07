package com.example.voiceassistant.features.learning;

import com.example.voiceassistant.features.digest.DigestTime;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The learning-mode phrases. Narrow on purpose: "teach me a new word" and "word of the day" stay
 * with the dictionary, "quiz me on my words" with the word quiz, plain "news" with the answers.
 * Pure Java.
 */
public final class LearningCommands {
    private LearningCommands() {}

    public enum Type { TEACH, SCHEDULE, CHANGE, OFF, STATUS, QUIZ, NEWS }

    /** Which words: English, Tamil, or whatever the user set up (ANY). */
    public enum Lang { EN, TA, BOTH, ANY }

    public static final class Command {
        public final Type type;
        public final Lang lang;
        public final int hour;
        public final int minute;

        Command(Type type, Lang lang, int[] time) {
            this.type = type;
            this.lang = lang;
            this.hour = time == null ? -1 : time[0];
            this.minute = time == null ? -1 : time[1];
        }
    }

    /** The dictionary's own phrase ("teach me a new word", "give me another word"). */
    private static final Pattern DICTIONARY = Pattern.compile(
            "^(?:teach me|tell me|give me) (?:a |one )?(?:new|another|more) (?:english )?word(?: today)?$|^(?:another|one more) new word$");
    private static final Pattern TEACH = Pattern.compile(
            "^(?:(?:please|jarvis|can you|could you) )*(?:teach|tell|give|show) me (?:a |an |one |some |another |a new |a new |today's |todays )?"
                    + "(?:new )?(?:english |tamil )?(?:word|words|vocabulary)(?: (?:in|of) (?:english|tamil))?(?: (?:please|today|now))?$"
                    + "|^(?:teach me|i want to learn|let's learn|lets learn|help me learn) (?:some |a little |a bit of )?(?:english|tamil)(?: words?)?(?: today| please)?$"
                    + "|^(?:what(?:'s| is) )?(?:today's |todays |the )?tamil word(?: of the day)?(?: today)?$"
                    + "|^(?:another|one more) tamil word$");
    /** A daily lesson: "teach me a word every day at 8", "daily tamil word at 7 am", "learning mode at 9 pm". */
    private static final Pattern DAILY = Pattern.compile(
            "\\b(?:every ?day|daily|each day|every morning|every evening|every night)\\b");
    private static final Pattern LEARNING_THING = Pattern.compile(
            "\\b(?:learning mode|learning|word|words|lesson|vocabulary)\\b");
    private static final Pattern LEARNING_MODE = Pattern.compile(
            "\\blearning mode\\b|\\b(?:daily|morning|evening) (?:english |tamil )?(?:word|lesson)s?\\b(?! (?:quiz|game|test))|\\bword (?:lesson|time)\\b");
    private static final Pattern OFF = Pattern.compile(
            "\\b(?:stop|cancel|turn off|switch off|disable|pause|no more|end)\\b");
    private static final Pattern ON = Pattern.compile(
            "\\b(?:start|turn on|switch on|enable|begin|set up|setup)\\b");
    private static final Pattern CHANGE = Pattern.compile("\\b(?:change|move|shift|reschedule|update)\\b");
    private static final Pattern STATUS = Pattern.compile(
            "^(?:when|what time)\\b|\\bis (?:my |the )?(?:learning mode|daily word) (?:on|set)\\b");
    private static final Pattern QUIZ = Pattern.compile(
            "^(?:(?:please|jarvis|let's|lets|can you|give me|do|start|take) )*(?:a )?(?:quick|short|small) quiz(?: please| now)?$"
                    + "|^(?:(?:please|jarvis|let's|lets|can you|give me|do|start) )*(?:a )?(?:learning|tamil word|tamil words|tamil vocabulary) (?:quiz|test)(?: please| now)?$"
                    + "|^(?:quiz|test) me on (?:my |the )?tamil(?: words| vocabulary)?(?: please| now)?$"
                    + "|^(?:quiz|test) me on (?:what|everything|the things) i(?:'ve| have)? learn(?:ed|t)?(?: please)?$");
    private static final Pattern NEWS = Pattern.compile(
            "\\b(?:explain|tell|read|give|say|summari[sz]e)\\b.*\\bnews\\b.*\\b(?:simply|simple|easy|easily|plain|like i'?m|in short)\\b"
                    + "|\\b(?:simple|easy|plain|simplified|kid'?s?) (?:english )?news\\b"
                    + "|\\bnews (?:in )?(?:simple|easy|plain) (?:words|english|language|terms)\\b"
                    + "|^(?:please )?explain (?:today's |todays |the |the latest |the top )?(?:news|headlines)(?: today| to me)?$");

    public static Command parse(String command) {
        if (command == null) return null;
        String c = command.trim().toLowerCase(Locale.ROOT).replaceAll("[?.!,]+$", "").replaceAll("\\s+", " ");
        if (c.isEmpty() || c.startsWith("remind ")) return null;
        if (NEWS.matcher(c).find()) return new Command(Type.NEWS, Lang.ANY, null);
        if (QUIZ.matcher(c).matches()) return new Command(Type.QUIZ, c.contains("tamil") ? Lang.TA : Lang.ANY, null);
        Lang lang = lang(c);
        boolean mode = LEARNING_MODE.matcher(c).find();
        boolean daily = DAILY.matcher(c).find() && LEARNING_THING.matcher(c).find();
        if (mode || daily) {
            int[] time = DigestTime.parse(c);
            if (OFF.matcher(c).find()) return new Command(Type.OFF, lang, null);
            if (STATUS.matcher(c).find()) return new Command(Type.STATUS, lang, null);
            if (time != null) return new Command(Type.SCHEDULE, lang, time);
            if (CHANGE.matcher(c).find() || ON.matcher(c).find() || daily) return new Command(Type.CHANGE, lang, null);
            if (mode && c.matches("^(?:(?:please|jarvis) )?(?:the )?learning mode(?: on)?$")) return new Command(Type.CHANGE, lang, null);
            return null;
        }
        if (DICTIONARY.matcher(c).matches()) return null;
        if (TEACH.matcher(c).matches()) return new Command(Type.TEACH, lang, null);
        return null;
    }

    static Lang lang(String c) {
        boolean ta = c.contains("tamil");
        boolean en = c.contains("english");
        if (ta && en || c.contains("both")) return Lang.BOTH;
        if (ta) return Lang.TA;
        if (en) return Lang.EN;
        return Lang.ANY;
    }

    /** "both" / "tamil" / "english" said in reply to "which language?"; null for anything else. */
    public static Lang langReply(String reply) {
        if (reply == null) return null;
        String r = reply.toLowerCase(Locale.ROOT);
        boolean ta = r.contains("tamil") || r.contains("தமிழ்");
        boolean en = r.contains("english") || r.contains("ஆங்கில");
        if (ta && en || r.matches(".*\\b(?:both|either|mix|alternate)\\b.*") || r.contains("இரண்டும்")) return Lang.BOTH;
        if (ta) return Lang.TA;
        if (en) return Lang.EN;
        return null;
    }
}
