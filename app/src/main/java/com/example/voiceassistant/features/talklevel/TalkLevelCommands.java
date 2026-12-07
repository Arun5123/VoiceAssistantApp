package com.example.voiceassistant.features.talklevel;

import com.example.voiceassistant.utils.TextMatcher;

import java.util.regex.Pattern;

/**
 * Talk-level phrases. Whole utterances only, so "talk more about cricket" or "tell me less about it" are never taken.
 * Deliberately NOT matched: "be quiet", "quiet", "keep quiet", "shut up" (stop words: BargeInGuard, media, morning flow) and
 * "talk normally" / "speak normally" (built-in speed reset; the router also sets the talk level back to normal there).
 * Pure.
 */
public final class TalkLevelCommands {
    private TalkLevelCommands() {}

    public enum Kind { SET, STATUS, OPEN_SETTINGS }

    public static final class Parsed {
        public final Kind kind;
        public final TalkLevel level;

        Parsed(Kind kind, TalkLevel level) {
            this.kind = kind;
            this.level = level;
        }
    }

    private static final String LEAD = "^(?:(?:hey |ok |okay )?jarvis )?(?:please |can you |could you |will you |i want you to |i'd like you to )?";
    private static final String TAIL = "(?: please)?(?: jarvis)?(?: please)?$";
    private static final String LEVEL = "(?:talk|talking|chat|chatting|chattiness|speaking) (?:level|mode)";

    private static Pattern whole(String body) {
        return Pattern.compile(LEAD + "(?:" + body + ")" + TAIL, Pattern.UNICODE_CASE);
    }

    private static final Pattern QUIET = whole(
            "talk less|speak less|say less|talk a bit less|talk a little less|less talking|less talk"
                    + "|be less chatty|less chatty|be less talkative|don't talk so much|dont talk so much|stop talking so much"
                    + "|you talk too much|you're talking too much|youre talking too much"
                    + "|keep (?:your|the) answers short|give me short answers|short answers|just short answers"
                    + "|be brief|be concise|keep it brief"
                    + "|(?:set |change |switch |put )?(?:the |your |my )?" + LEVEL + " (?:to )?quiet"
                    + "|(?:use |switch to |go to )?(?:the )?quiet " + LEVEL
                    + "|குறைவாகப் பேசு|குறைவா பேசு|கம்மியா பேசு");
    private static final Pattern CHATTY = whole(
            "be (?:a bit |a little )?more chatty|be chatty|be (?:a bit |a little )?chattier|more chatty|be (?:more )?talkative"
                    + "|talk more|talk to me more|chat more|chat with me more|speak more|you can talk more"
                    + "|(?:set |change |switch |put )?(?:the |your |my )?" + LEVEL + " (?:to )?chatty"
                    + "|(?:use |switch to |go to )?(?:the )?chatty " + LEVEL
                    + "|(?:use |switch to |go to |turn on )?(?:the )?chatty mode"
                    + "|அதிகமாகப் பேசு|நிறைய பேசு");
    private static final Pattern NORMAL = whole(
            "(?:set |change |switch |put |reset )?(?:the |your |my )?" + LEVEL + " (?:to |back to )?(?:normal|default|usual)"
                    + "|(?:use |switch to |go to |go back to |back to )?(?:the )?(?:normal|default|usual) " + LEVEL
                    + "|reset (?:the |your |my )?" + LEVEL
                    + "|go back to normal talking|talk the usual amount|talk as usual|talk like usual");
    private static final Pattern STATUS = whole(
            "(?:what's|whats|what is|which is) (?:your|my|the) " + LEVEL + "|which " + LEVEL + " (?:are you on|is on|is set)"
                    + "|(?:the |your )?" + LEVEL + "|how much do you talk|are you on quiet|are you on chatty");
    private static final Pattern OPEN = whole(
            "(?:open|show)(?: me)? (?:the |your |my )?" + LEVEL + "(?: settings| setting)?|" + LEVEL + " settings");

    public static Parsed parse(String command) {
        if (command == null) return null;
        String c = TextMatcher.normalize(command);
        if (c.isEmpty()) return null;
        if (OPEN.matcher(c).find()) return new Parsed(Kind.OPEN_SETTINGS, null);
        if (STATUS.matcher(c).find()) return new Parsed(Kind.STATUS, null);
        if (QUIET.matcher(c).find()) return new Parsed(Kind.SET, TalkLevel.QUIET);
        if (CHATTY.matcher(c).find()) return new Parsed(Kind.SET, TalkLevel.CHATTY);
        if (NORMAL.matcher(c).find()) return new Parsed(Kind.SET, TalkLevel.NORMAL);
        return null;
    }
}
