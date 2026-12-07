package com.example.voiceassistant.features.friend;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * How Jarvis talks to the user: casual, normal or formal ("be more casual", "be formal"). Pure:
 * {@link #apply} restyles an English reply (contractions and a few everyday words), so any reply
 * in the app can be passed through it. Tamil replies already use the respectful forms and are left
 * as they are.
 */
public final class Tone {
    private Tone() {}

    public enum Level { CASUAL, NORMAL, FORMAL }

    /** "casual" / "normal" / "formal" as stored; anything else is NORMAL. */
    public static Level parse(String stored) {
        if (stored == null) return Level.NORMAL;
        switch (stored.toLowerCase(Locale.ROOT)) {
            case "casual": return Level.CASUAL;
            case "formal": return Level.FORMAL;
            default: return Level.NORMAL;
        }
    }

    /** One step towards casual (+1) or formal (-1): "be more casual" twice from formal ends at casual. */
    public static Level step(Level from, int towardsCasual) {
        int i = from == Level.CASUAL ? 2 : from == Level.NORMAL ? 1 : 0;
        i = Math.max(0, Math.min(2, i + towardsCasual));
        return i == 2 ? Level.CASUAL : i == 1 ? Level.NORMAL : Level.FORMAL;
    }

    private static final String[][] EXPAND = {
            {"i'm", "I am"}, {"i've", "I have"}, {"i'll", "I will"}, {"i'd", "I would"}, {"you're", "you are"},
            {"you've", "you have"}, {"you'll", "you will"}, {"you'd", "you would"}, {"it's", "it is"}, {"that's", "that is"},
            {"there's", "there is"}, {"what's", "what is"}, {"let's", "let us"}, {"don't", "do not"}, {"doesn't", "does not"},
            {"didn't", "did not"}, {"can't", "cannot"}, {"won't", "will not"}, {"isn't", "is not"}, {"aren't", "are not"},
            {"wasn't", "was not"}, {"haven't", "have not"}, {"couldn't", "could not"}, {"shouldn't", "should not"},
            {"wouldn't", "would not"}, {"we'll", "we will"}, {"we're", "we are"}, {"they're", "they are"},
            {"who's", "who is"}, {"how's", "how is"},
    };
    private static final String[][] FORMAL_WORDS = {
            {"hey", "Hello"}, {"hi", "Hello"}, {"yeah", "yes"}, {"yep", "yes"}, {"nope", "no"}, {"okay", "all right"},
            {"ok", "all right"}, {"ugh", "I am sorry"}, {"oof", "I am sorry"}, {"gonna", "going to"}, {"wanna", "want to"},
            {"kinda", "rather"}, {"eh", ""}, {"hmm", ""}, {"ooh", ""}, {"aw", ""}, {"whoa", ""}, {"yay", ""}, {"woohoo", ""},
    };
    private static final String[][] CASUAL_WORDS = {
            {"hello", "Hey"}, {"certainly", "sure"}, {"all right", "okay"}, {"alright", "okay"}, {"very well", "okay"},
            {"i am", "I'm"}, {"you are", "you're"}, {"do not", "don't"}, {"cannot", "can't"}, {"i will", "I'll"},
            {"it is", "it's"}, {"that is", "that's"}, {"let us", "let's"}, {"will not", "won't"}, {"i have", "I've"},
    };

    /** The reply in the given tone. NORMAL returns it untouched. */
    public static String apply(String english, Level level) {
        if (english == null || english.isEmpty() || level == null || level == Level.NORMAL) return english;
        String s = english;
        if (level == Level.FORMAL) {
            for (String[] w : EXPAND) s = swap(s, w[0], w[1]);
            for (String[] w : FORMAL_WORDS) s = swap(s, w[0], w[1]);
            s = s.replaceAll("!+", ".");
        } else {
            for (String[] w : CASUAL_WORDS) s = swap(s, w[0], w[1]);
        }
        return tidy(s);
    }

    /** Whole-word, case-insensitive swap that keeps a capital at the start of a sentence. */
    private static String swap(String text, String from, String to) {
        Matcher m = Pattern.compile("(?i)(?<![\\p{L}'])" + Pattern.quote(from) + "(?![\\p{L}'])").matcher(text);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            // "I've saved it" must stay; only the helping verb before a past participle would be wrong to merge.
            if (from.equals("i have") && !text.substring(m.end()).matches("^ (?:been|got|saved|noted|kept|set|added|done|put|made) .*")) continue;
            boolean capital = Character.isUpperCase(text.charAt(m.start())) || sentenceStart(text, m.start());
            String r = to.isEmpty() || !capital ? to : Character.toUpperCase(to.charAt(0)) + to.substring(1);
            if (!capital && !to.isEmpty() && !to.startsWith("I")) r = Character.toLowerCase(to.charAt(0)) + to.substring(1);
            m.appendReplacement(sb, Matcher.quoteReplacement(r));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private static boolean sentenceStart(String text, int at) {
        int i = at - 1;
        while (i >= 0 && text.charAt(i) == ' ') i--;
        return i < 0 || ".!?".indexOf(text.charAt(i)) >= 0;
    }

    /** Cleans up what dropped interjections leave behind ("Hmm, that is hard" -> "That is hard"). */
    private static String tidy(String s) {
        s = s.replaceAll("\\s+", " ").replaceAll("^[\\s,.;:!?]+", "").replaceAll("([.!?]) ?[,;:]+ ?", "$1 ")
                .replaceAll(" ([,.!?])", "$1").replaceAll("([.!?])[.,]+", "$1").replaceAll(", ?,", ",").trim();
        StringBuilder sb = new StringBuilder(s);
        boolean start = true;
        for (int i = 0; i < sb.length(); i++) {
            char ch = sb.charAt(i);
            if (start && Character.isLetter(ch)) {
                sb.setCharAt(i, Character.toUpperCase(ch));
                start = false;
            } else if (".!?".indexOf(ch) >= 0 && (i + 1 == sb.length() || sb.charAt(i + 1) == ' ')) {
                start = true;
            } else if (ch != ' ') {
                start = false;
            }
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ what to call the user

    private static final Pattern NICK_OK = Pattern.compile("^[\\p{L}][\\p{L}\\p{M}' .-]{0,23}$");
    /** Words that are part of the sentence, not a name ("call me later", "call me when you're free"). */
    private static final Pattern NOT_A_NICK = Pattern.compile("^(?:later|back|now|again|tomorrow|today|tonight|when|if|at|on|in|"
            + "after|before|once|a|an|the|maybe|please|soon|anytime|any time|whenever|by|to|for|from|and|or|that|this|it|"
            + "up|out|names?|something|anything|whatever|what)\\b.*");
    /** Never said, whatever the user asks: the app's standing rule. */
    private static final Pattern BANNED = Pattern.compile("^(?:sir|madam|ma'am|maam|master|lord|god)$");

    /**
     * The nickname in "call me Chief" / "you can call me AK" / "my nickname is Kutty", capitalised,
     * or null when the words aren't a usable name. {@code text} is what followed "call me".
     */
    public static String nick(String text) {
        if (text == null) return null;
        String t = text.trim().replaceAll("[.!?]+$", "").replaceAll("(?i)\\s+(?:from now on|from now|hereafter|please|always|instead)$", "").trim();
        if (t.isEmpty() || t.split("\\s+").length > 2 || !NICK_OK.matcher(t).matches()) return null;
        String low = t.toLowerCase(Locale.ROOT);
        if (NOT_A_NICK.matcher(low).matches() || BANNED.matcher(low).matches()) return null;
        StringBuilder sb = new StringBuilder();
        for (String w : t.split("\\s+")) {
            if (sb.length() > 0) sb.append(' ');
            // "AK" stays "AK"; "chief" becomes "Chief".
            sb.append(w.length() <= 3 && w.equals(w.toUpperCase(Locale.ROOT)) ? w : Character.toUpperCase(w.charAt(0)) + w.substring(1));
        }
        return sb.toString();
    }

    /** True for the one word the app never calls anyone. */
    public static boolean banned(String nick) {
        return nick != null && BANNED.matcher(nick.trim().toLowerCase(Locale.ROOT)).matches();
    }
}
