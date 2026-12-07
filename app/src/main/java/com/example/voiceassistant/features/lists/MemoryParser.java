package com.example.voiceassistant.features.lists;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Personal-memory phrasings. Only specific ones match: "remember that ...", "remember my ...",
 * "remember where ...", "where did I park", "what is my ...", "what do you remember (about ...)",
 * "forget my ...". Note phrasings ("note down", "take a note") stay with the built-in notes.
 */
public final class MemoryParser {
    public enum Kind {
        /** Store {@code text}. */
        STORE,
        /** "remember where I parked" with no place given: ask where. {@code text} = "where I parked". */
        STORE_ASK,
        /** Find the fact best matching {@code text}. */
        RECALL,
        /** "where did I park": always ours, even with nothing stored. */
        RECALL_PARKING,
        /** Same as RECALL but only if something stored matches (else let other commands have it). */
        RECALL_IF_KNOWN,
        /** List everything (text empty) or everything about {@code text}. */
        LIST,
        FORGET,
        FORGET_ALL
    }

    public static final class Parsed {
        public final Kind kind;
        public final String text;

        Parsed(Kind kind, String text) {
            this.kind = kind;
            this.text = text;
        }

        @Override
        public String toString() {
            return kind + ":" + text;
        }
    }

    private static final String LEAD = "^(?:(?:hey |ok |okay )?jarvis )?(?:please |can you |could you |kindly )?";
    private static final String TAIL = "(?: please| sir| for me)*$";

    private static final Pattern REMEMBER_THAT = Pattern.compile(LEAD + "(?:remember|memorize|memorise) that (.+?)" + TAIL);
    private static final Pattern REMEMBER_MY = Pattern.compile(LEAD + "(?:remember|memorize|memorise) (my .+?)" + TAIL);
    private static final Pattern REMEMBER_I = Pattern.compile(LEAD
            + "(?:remember|memorize|memorise) (?:that )?(i (?:parked|kept|put|left|have|am|keep) .+?)" + TAIL);
    private static final Pattern REMEMBER_WHERE = Pattern.compile(LEAD + "remember where (.+?)" + TAIL);
    /** "remember where I parked" followed by the place: "... is level 2" / "... on level 2". */
    private static final Pattern WHERE_WITH_PLACE = Pattern.compile(
            "^(i (?:parked|kept|put|left)(?: (?:my|the) [\\p{L}\\p{N}' ]+?)?|(?:my|the) [\\p{L}\\p{N}' ]+? (?:is|are)) "
                    + "((?:is |was |it's |its )?(?:on|in|at|near|under|inside|behind|beside|next to|opposite|level|floor|slot|bay) .+)$");

    private static final Pattern PARKING = Pattern.compile(LEAD
            + "(?:where (?:did|have) i parked|where did i park(?: (?:my|the) (?:car|bike|scooter|scooty|vehicle|two wheeler))?|"
            + "where is my (?:car|bike|scooter|scooty|vehicle|two wheeler) parked|where(?:'s| is) my parking(?: spot| slot)?|"
            + "where did i leave (?:my|the) (?:car|bike|scooter|scooty|vehicle))" + TAIL);
    private static final Pattern WHAT_IS_MY = Pattern.compile(LEAD
            + "(?:what is|what's|whats|what was|what are|tell me) my (.+?)" + TAIL);
    private static final Pattern WHERE_IS_MY = Pattern.compile(LEAD
            + "(?:where (?:is|are|was|were)|where's|where did i (?:put|keep|leave|park)|where have i (?:put|kept|left)) "
            + "(?:my|the) (.+?)" + TAIL);
    private static final Pattern DO_YOU_REMEMBER = Pattern.compile(LEAD
            + "do you remember ((?:my|where i|where my|what my) .+?)" + TAIL);
    /** "Do you know my name" may be for another command: only ours when a stored fact matches. */
    private static final Pattern DO_YOU_KNOW = Pattern.compile(LEAD
            + "do you know ((?:my|where i|where my|what my) .+?)" + TAIL);
    private static final Pattern LIST_ALL = Pattern.compile(LEAD
            + "(?:what (?:do|did) you remember|what have you remembered|what (?:things )?do you know about me|"
            + "what have i asked you to remember|what did i ask you to remember|what are you remembering)"
            + "(?: (?:for|about) me)?" + TAIL);
    private static final Pattern LIST_ABOUT = Pattern.compile(LEAD
            + "(?:what (?:do|did) you remember|what have you remembered) about (?:my |the )?(.+?)" + TAIL);
    /** "What do you know about X" is a general question unless X is the user's own ("about my car"). */
    private static final Pattern KNOW_ABOUT_MY = Pattern.compile(LEAD + "what do you know about my (.+?)" + TAIL);
    private static final Pattern FORGET_ALL = Pattern.compile(LEAD
            + "forget (?:everything|all|all of it|all that|all memories|everything i told you)(?: i told you| you remember)?" + TAIL);
    private static final Pattern FORGET = Pattern.compile(LEAD
            + "(?:forget|unremember) (?:about )?(?:that )?((?:my|where i|what i|about my) .+?)" + TAIL);

    private MemoryParser() {}

    public static Parsed parse(String command) {
        if (command == null) return null;
        String c = command.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+", " ");
        Matcher m;
        if ((m = REMEMBER_WHERE.matcher(c)).matches()) {
            String rest = m.group(1);
            Matcher p = WHERE_WITH_PLACE.matcher(rest);
            if (p.matches()) return new Parsed(Kind.STORE, rest);
            return new Parsed(Kind.STORE_ASK, rest);
        }
        if ((m = REMEMBER_THAT.matcher(c)).matches()) return new Parsed(Kind.STORE, m.group(1));
        if ((m = REMEMBER_I.matcher(c)).matches()) return new Parsed(Kind.STORE, m.group(1));
        if ((m = REMEMBER_MY.matcher(c)).matches()) return new Parsed(Kind.STORE, m.group(1));
        if (PARKING.matcher(c).matches()) return new Parsed(Kind.RECALL_PARKING, "where i parked car");
        if (LIST_ALL.matcher(c).matches()) return new Parsed(Kind.LIST, "");
        if ((m = LIST_ABOUT.matcher(c)).matches()) return new Parsed(Kind.LIST, m.group(1));
        if ((m = KNOW_ABOUT_MY.matcher(c)).matches()) return new Parsed(Kind.LIST, m.group(1));
        if (FORGET_ALL.matcher(c).matches()) return new Parsed(Kind.FORGET_ALL, "");
        if ((m = FORGET.matcher(c)).matches()) return new Parsed(Kind.FORGET, m.group(1));
        if ((m = DO_YOU_REMEMBER.matcher(c)).matches()) return new Parsed(Kind.RECALL, m.group(1));
        if ((m = DO_YOU_KNOW.matcher(c)).matches()) return new Parsed(Kind.RECALL_IF_KNOWN, m.group(1));
        if ((m = WHERE_IS_MY.matcher(c)).matches()) return new Parsed(Kind.RECALL_IF_KNOWN, "where " + m.group(1));
        if ((m = WHAT_IS_MY.matcher(c)).matches()) return new Parsed(Kind.RECALL_IF_KNOWN, m.group(1));
        return null;
    }

    /** Joins "remember where I parked" with the answer "level 2 slot 14". */
    public static String combineWhere(String what, String answer) {
        String a = answer.trim().replaceAll("^(?:it's|its|it is|they are|they're|that's|thats)\\s+", "");
        boolean hasPrep = a.matches("^(?:on|in|at|near|under|inside|behind|beside|next to|opposite|by|outside)\\b.*");
        return what.trim() + (hasPrep ? " " : " at ") + a;
    }

    /** The follow-up for "remember where I parked": "Where did you park?" / "Where are your keys?". */
    public static String whereQuestion(String what) {
        String w = what.trim().toLowerCase(Locale.ROOT);
        Matcher m = Pattern.compile("^i (parked|kept|put|left|keep|hid)(.*)$").matcher(w);
        if (m.matches()) {
            String verb;
            switch (m.group(1)) {
                case "parked": verb = "park"; break;
                case "kept": case "keep": verb = "keep"; break;
                case "left": verb = "leave"; break;
                case "hid": verb = "hide"; break;
                default: verb = "put";
            }
            String rest = m.group(2).trim();
            return "Where did you " + verb + (rest.isEmpty() ? "" : " " + MemoryBook.secondPerson(rest).toLowerCase(Locale.ROOT)) + "?";
        }
        m = Pattern.compile("^(?:my|the) (.+?) (is|are)$").matcher(w);
        if (m.matches()) return "Where " + m.group(2) + " your " + m.group(1) + "?";
        return "Where is it?";
    }

    /** Whether a recall reply says "I don't know" rather than an answer ("no", "nothing"). */
    public static boolean isEmptyAnswer(String reply) {
        return reply == null || reply.trim().isEmpty()
                || reply.trim().toLowerCase(Locale.ROOT).matches("(?:no|nothing|never mind|nevermind|cancel|forget it|leave it)");
    }

    /**
     * An answer to "Where did you keep it?" that is really a new request ("what's the weather", "call amma",
     * "set an alarm for 6"): it must run as a command, not be saved as the place.
     */
    public static boolean isNewCommand(String reply) {
        if (reply == null) return false;
        String r = reply.trim().toLowerCase(Locale.ROOT);
        return r.matches("^(?:(?:hey |ok |okay )?jarvis )?(?:what|what's|whats|who|why|how|when|which|is|are|can|could|will|would|do|does"
                + "|call|text|message|send|open|play|pause|stop|set|remind|tell|read|turn|switch|show|search|navigate|take me|book"
                + "|order|pay|translate|define)\\b.*")
                // "in the drawer, can you remember that": still an answer when it starts with a place word
                && !r.matches("^(?:in|on|under|inside|near|behind|at|with)\\b.*");
    }
}
