package com.example.voiceassistant.features.callnotes;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The call-note voice commands. Pure Java. Input is the router's English command (lower case, no
 * punctuation); apostrophes may or may not be there, so they are dropped first.
 */
final class CallNoteCommand {
    enum Kind { STOP_ASKING, START_ASKING, ADD, SEARCH, LIST, LAST }

    final Kind kind;
    /** The person ("ravi", "amma"), or "" when none was said. */
    final String person;

    private CallNoteCommand(Kind kind, String person) {
        this.kind = kind;
        this.person = person == null ? "" : person.trim();
    }

    private static Pattern p(String regex) {
        return Pattern.compile("^(?:hey jarvis |jarvis |ok |okay |please |can you |could you )*" + regex + "(?: please| jarvis)?$");
    }

    private static final String CALL = "(?:phone |last |recent )*call";
    private static final String PERSON = "(?:my )?([\\p{L}\\p{M}][\\p{L}\\p{M}\\p{N} .]{0,40}?)";

    private static final Pattern START = p("(?:start|resume|keep|turn on|switch on) (?:asking|the call (?:notes?|summary|summaries))(?: me)?"
            + "(?: (?:again|after (?:my |the |every |each )?(?:phone )?calls?))*"
            + "|(?:you can |please )?ask me (?:again )?(?:after|at the end of) (?:my |the |every |each )?(?:phone )?calls?(?: again)?"
            + "|turn (?:the )?call (?:notes?|summary|summaries) (?:back )?on");
    private static final Pattern ADD = p("(?:add|make|take|save|write) (?:a |some )?(?:call )?notes? (?:for|from|on|about|of) (?:my |the |that )?" + CALL
            + "(?: (?:with|to|from) " + PERSON + ")?"
            + "|(?:add|make|take|save|write) (?:a )?call notes? (?:for|with|about) " + PERSON
            + "|(?:add|make|take|save|write) (?:a )?call notes?"
            + "|(?:i want to |let me )?(?:note|remember) something (?:from|about) (?:my |the |that )?" + CALL
            + "(?: (?:with|to|from) " + PERSON + ")?");
    private static final Pattern SEARCH = p("what did " + PERSON + " (?:say|tell me|talk about|discuss|want|ask)(?: about)? (?:on|in|during|over) "
            + "(?:the |our |my |that |a )?(?:phone )?call(?: with me)?(?: last time| today| yesterday)?"
            + "|what did (?:i|we) (?:note|save|discuss|talk about|say|write down) (?:from|about|on|in|during) (?:my |the |our |that )?"
            + CALL + " (?:with|to|from) " + PERSON
            + "|(?:read |show |tell me |give me )?(?:me )?(?:my |the |any )?call notes? (?:for|with|about|from|of) " + PERSON
            + "|(?:read |show |tell me |give me )?(?:me )?(?:my |the |any )?notes? (?:from|about|of|on) (?:my |the |our )?" + CALL + "s? (?:with|to|from) " + PERSON
            + "|(?:do i have |are there )?any (?:call )?notes? (?:from|about|for|on) (?:my |the )?" + CALL + "s? with " + PERSON);
    private static final Pattern LAST = p("what did (?:i|we) (?:note|save|write down|say|discuss|talk about) (?:from|about|on|in|during) (?:my |the |that )?last call"
            + "|(?:read |show |tell me )?(?:me )?(?:my |the )?(?:notes? from (?:my |the )?last call|last call notes?)");
    private static final Pattern LIST = p("(?:read |show |list |tell me |give me |open )?(?:me )?(?:all )?(?:my |the )?(?:recent )?call notes"
            + "|what are my call notes|(?:read |show )?(?:me )?(?:my )?notes from (?:my )?(?:recent )?calls");

    /** The command, or null when this isn't a call-note command. */
    static CallNoteCommand parse(String command) {
        if (command == null) return null;
        String c = CallNoteParser.norm(command);
        if (c.isEmpty()) return null;
        if (CallNoteParser.isStopAsking(c) && c.contains("call")) return new CallNoteCommand(Kind.STOP_ASKING, "");
        if (START.matcher(c).matches()) return new CallNoteCommand(Kind.START_ASKING, "");
        if (LAST.matcher(c).matches()) return new CallNoteCommand(Kind.LAST, "");
        if (LIST.matcher(c).matches()) return new CallNoteCommand(Kind.LIST, "");
        Matcher m = SEARCH.matcher(c);
        if (m.matches()) return new CallNoteCommand(Kind.SEARCH, first(m));
        m = ADD.matcher(c);
        if (m.matches()) return new CallNoteCommand(Kind.ADD, first(m));
        return null;
    }

    private static String first(Matcher m) {
        for (int g = 1; g <= m.groupCount(); g++) {
            String s = m.group(g);
            if (s != null && !s.trim().isEmpty()) return clean(s);
        }
        return "";
    }

    /** "ravi on the phone" -> "ravi". */
    private static String clean(String s) {
        return s.replaceAll("\\b(?:on the phone|today|yesterday|last time|earlier)$", "").trim();
    }
}
