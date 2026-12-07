package com.example.voiceassistant.features.callguard;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Call-screening commands (pure parsing of the lower-case English command):
 * <ul>
 *   <li>ON / OFF: "turn on call screening", "screen unknown calls", "stop screening my calls"</li>
 *   <li>SPAM_ON / SPAM_OFF: "silence spam calls", "block telemarketers", "stop silencing spam calls"</li>
 *   <li>STATUS: "is call screening on"</li>
 *   <li>CANT_TALK: "can you answer calls for me", "ask the caller who it is", "talk to the caller" — the honest no</li>
 *   <li>MARK_SPAM: "that was spam", "mark the last call as spam"</li>
 *   <li>ASK_WHO: "text the last unknown caller who is this", "ask that number who they are"</li>
 * </ul>
 */
final class ScreenCommand {
    enum Kind { ON, OFF, SPAM_ON, SPAM_OFF, STATUS, CANT_TALK, MARK_SPAM, ASK_WHO }

    private ScreenCommand() {}

    private static final String LEAD = "^(?:hey jarvis |jarvis |ok |okay |please |can you |could you |would you |will you )*";
    private static final String END = "(?: for me)?(?: please| jarvis)?$";

    private static Pattern p(String regex) {
        return Pattern.compile(LEAD + "(?:" + regex + ")" + END);
    }

    private static final Pattern ON = p("(?:turn on|switch on|enable|start|activate|set up) (?:the )?call screening(?: mode)?"
            + "|screen (?:my |unknown |all |incoming |spam )*(?:calls|callers|numbers)(?: from unknown numbers)?"
            + "|tell me (?:who'?s|who is) calling (?:from|when it'?s) (?:an? )?unknown numbers?|call screening on");
    private static final Pattern OFF = p("(?:turn off|switch off|disable|stop) (?:the )?call screening(?: mode)?"
            + "|stop screening (?:my |unknown |incoming )*calls|call screening off|don'?t screen (?:my )?calls");
    private static final Pattern SPAM_ON = p("(?:silence|mute|block|quiet|hush) (?:all )?(?:the )?(?:spam|spammy|spam looking|telemarketing|telemarketer|marketing|scam)(?: calls| callers| numbers)?"
            + "|(?:silence|mute|block) telemarketers|(?:turn on|enable) spam (?:call )?(?:silencing|blocking|filter|protection)");
    private static final Pattern SPAM_OFF = p("(?:stop|don'?t|do not) (?:silencing|muting|blocking) (?:the )?(?:spam|telemarketing|scam)(?: calls| callers| numbers)?"
            + "|(?:turn off|disable) spam (?:call )?(?:silencing|blocking|filter|protection)|let spam calls ring|unmute spam calls");
    private static final Pattern STATUS = p("is (?:the )?call screening (?:on|active|working|enabled)|are you screening (?:my )?calls"
            + "|is spam (?:silencing|blocking) on");
    private static final Pattern CANT_TALK = p("(?:answer|pick up|take|attend|handle) (?:my |the |incoming |unknown )*calls"
            + "|(?:ask|find out from) (?:the |that )?caller (?:who (?:it is|they are|is calling)|what they want|why they(?:'re| are)? calling)(?: and why)?"
            + "|(?:talk|speak) to (?:the |that )?(?:caller|person calling|unknown caller)"
            + "|(?:find out|ask) who(?:'s| is) calling(?: and why)?|screen (?:this|the|that) call"
            + "|ask (?:them|the caller|him|her) who (?:they are|it is|is calling)(?: and why(?: they(?:'re| are)? calling)?)?(?: on the call)?");
    private static final Pattern MARK_SPAM = p("(?:that|it|this|that call|the last call|that number|the last number|that caller) (?:was|is) (?:a )?(?:spam|scam|telemarketing|marketing)(?: call| caller| number)?"
            + "|mark (?:that|the last|this) (?:call|number|caller) as (?:spam|scam)|(?:block|report) (?:that|the last) (?:number|caller) as spam");
    private static final Pattern ASK_WHO = p("(?:(?:text|message|sms) (?:the |that )?(?:last )?(?:unknown |missed )?|ask (?:the |that )?(?:last (?:unknown |missed )?|unknown |missed ))(?:caller|number) "
            + "(?:who (?:it is|they are|this is|is this)|who(?:'s| is) this)");

    static Kind parse(String command) {
        if (command == null) return null;
        String c = command.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        if (STATUS.matcher(c).matches()) return Kind.STATUS;
        if (SPAM_OFF.matcher(c).matches()) return Kind.SPAM_OFF;
        if (SPAM_ON.matcher(c).matches()) return Kind.SPAM_ON;
        if (OFF.matcher(c).matches()) return Kind.OFF;
        if (ON.matcher(c).matches()) return Kind.ON;
        if (MARK_SPAM.matcher(c).matches()) return Kind.MARK_SPAM;
        if (ASK_WHO.matcher(c).matches()) return Kind.ASK_WHO;
        // "Answer calls for me" only with "for me" or "calls" in plural: "answer the call" stays with the call built-in.
        if (CANT_TALK.matcher(c).matches() && !c.matches(".*\\b(?:answer|pick up|take|attend) (?:the |this )?call$")) return Kind.CANT_TALK;
        return null;
    }
}
