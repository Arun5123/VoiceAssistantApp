package com.example.voiceassistant.features.callanswer;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Voice phrases for call answering:
 * "turn on call answering", "stop answering calls", "is call answering on", "answer unknown calls for me after 20 seconds",
 * "answer everyone except favourites", "answer all calls", "wait 15 seconds before answering calls",
 * "can you answer calls for me" (explained, not switched on), "how did the last answered call go", "what did the last caller say".
 * Only the plural "calls" is taken: "answer the call" stays with the built-in call answering.
 */
final class AnswerCommand {
    private AnswerCommand() {}

    enum Kind { ON, OFF, STATUS, EXPLAIN, SET, LAST_DIAG, LAST_SAID, TEXT_ALWAYS, SMART, VOICE_OFF }

    static final class Parsed {
        final Kind kind;
        /** For SET: null keeps the current choice. */
        final AnswerWho who;
        /** For SET: 0 keeps the current delay. */
        final int delaySec;

        Parsed(Kind kind, AnswerWho who, int delaySec) {
            this.kind = kind;
            this.who = who;
            this.delaySec = delaySec;
        }
    }

    private static Pattern p(String re) {
        return Pattern.compile("^(?:" + re + ")$");
    }

    private static final String NUM = "(\\d{1,2}|[a-z]+(?: [a-z]+)?)";
    private static final String AFTER = "(?: after " + NUM + " (?:seconds?|secs?))?";

    private static final Pattern ON = p("(?:turn on|enable|switch on|activate|start) (?:the |my )?(?:auto ?)?(?:call answering(?: mode)?|answering (?:my )?calls|call answer(?: mode)?|auto answer)"
            + "|call answering on|call answering please");
    private static final Pattern OFF = p("(?:turn off|disable|switch off|deactivate) (?:the |my )?(?:auto ?)?(?:call answering(?: mode)?|call answer(?: mode)?|auto answer)"
            + "|(?:stop|quit) answering (?:my |the )?calls|stop call answering|call answering off|(?:dont|do not) answer my calls");
    private static final Pattern STATUS = p("is (?:the )?(?:auto )?call answering (?:on|enabled|active|working|running|turned on)|are you answering (?:my )?calls"
            + "|call answering status|is call answering switched on");
    private static final Pattern EXPLAIN = p("(?:can|could|will|would) you (?:please )?(?:answer|pick up|attend|handle) (?:all |my |the |incoming |unknown )*calls(?: for me)?(?: when i(?:m| am) (?:busy|not available|away|unavailable))?"
            + "|do you answer (?:my )?calls|(?:can|could) you talk to (?:the )?(?:callers?|people who call) for me|how does call answering work");
    /** "answer calls for me", "answer all my calls": Jarvis strips "can you" before features see a question, so a bare request only EXPLAINS;
     *  switching on needs "turn on call answering", a delay ("... after 20 seconds") or an explicit who ("unknown", "everyone except favourites"). */
    private static final Pattern BARE = p("(?:answer|pick up|attend|handle) (?:all |my |the |incoming )*calls(?: for me)?(?: when i(?:m| am) (?:busy|not available|away|unavailable))?");
    private static final Pattern EXCEPT_FAV = p("(?:answer|pick up|attend) (?:calls from )?(?:everyone|everybody|all calls|every call|all callers|anyone) except (?:my )?(?:favou?rites?|starred|favou?rite contacts|starred contacts|starred callers)"
            + AFTER);
    private static final Pattern EVERYONE = p("(?:answer|pick up|attend) (?:calls from )?(?:everyone|everybody|all calls|every call|all callers|anyone|all my calls)(?: for me)?" + AFTER);
    private static final Pattern UNKNOWN_ONLY = p("(?:only answer|answer only) (?:unknown|unsaved|new) (?:calls|numbers|callers)(?: for me)?" + AFTER
            + "|(?:answer )?(?:unknown|unsaved) numbers only");
    private static final Pattern SET_CALLS = p("(?:answer|pick up|attend) (?:all |my |the |incoming )*(unknown |unsaved |new )?(?:calls|numbers|callers)(?: for me)?" + AFTER);
    private static final Pattern DELAY = p("(?:set )?(?:the )?(?:call answering )?(?:delay|wait) (?:to |for )?" + NUM + " (?:seconds?|secs?)(?: before answering(?: calls| my calls)?)?"
            + "|wait " + NUM + " (?:seconds?|secs?) before answering (?:my |the )?calls");
    private static final Pattern LAST_DIAG = p("how did (?:the )?(?:last|latest|previous) (?:answered|auto ?answered) call go|how did call answering go"
            + "|did call answering work|call answering report|what happened (?:with|on) the last answered call");
    private static final Pattern LAST_SAID = p("what did (?:the )?(?:last|latest|previous) (?:caller|unknown caller|answered caller|person who called) (?:say|want|tell (?:me|you))"
            + "|what did the caller say|what did (?:the )?(?:last|latest) answered call say");

    private static final Pattern TEXT_ALWAYS = p("(?:always )?text (?:them |callers |the callers |people )?instead of answering(?: (?:my |the )?calls)?(?: always)?"
            + "|always text (?:the )?(?:callers|people|them)(?: instead)?|never speak (?:to callers )?on (?:my )?calls(?:,? always text)?|(?:dont|do not) speak (?:to|with) (?:the )?callers(?:,? always text)?"
            + "|never speak on calls always text|call answering (?:by )?text only");
    private static final Pattern SMART = p("answer (?:calls )?by voice when (?:its|it is) quiet|answer (?:my )?calls (?:by voice )?(?:smartly|smart)|(?:go back to|use) smart call answering"
            + "|speak on calls when (?:its|it is) quiet|turn on (?:voice call answering|call answering by voice|answering (?:calls )?by voice)");
    /** Back to the batch-15 default: unknown numbers get a text until voice answering is phone-tested. */
    private static final Pattern VOICE_OFF = p("(?:stop|dont|do not|never) answer(?:ing)? (?:calls |unknown calls |unknown numbers )?by voice"
            + "|turn off (?:voice call answering|call answering by voice|answering (?:calls )?by voice)|hold (?:off )?voice (?:call )?answering");

    private static final Map<String, Integer> WORDS = new HashMap<>();

    static {
        String[] w = {"eight", "nine", "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen", "twenty"};
        for (int i = 0; i < w.length; i++) WORDS.put(w[i], 8 + i);
        WORDS.put("twenty five", 25);
        WORDS.put("thirty", 30);
        WORDS.put("thirty five", 35);
        WORDS.put("forty", 40);
        WORDS.put("five", 5);
        WORDS.put("six", 6);
        WORDS.put("seven", 7);
        WORDS.put("forty five", 45);
        WORDS.put("fifty", 50);
        WORDS.put("sixty", 60);
    }

    static String norm(String s) {
        if (s == null) return "";
        String c = s.toLowerCase(Locale.ROOT).replace("'", "").replace("’", "").replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ").trim();
        c = c.replaceFirst("^(?:hey |ok |okay )?jarvis ", "").replaceFirst("^please ", "");
        return c;
    }

    /** Seconds from "20" or "twenty" or "twenty five"; 0 when not a number. Not clamped here. */
    static int seconds(String s) {
        if (s == null) return 0;
        String t = s.trim();
        if (t.matches("\\d{1,2}")) return Integer.parseInt(t);
        Integer v = WORDS.get(t);
        return v == null ? 0 : v;
    }

    static Parsed parse(String command) {
        String c = norm(command);
        if (c.isEmpty()) return null;
        if (LAST_DIAG.matcher(c).matches()) return new Parsed(Kind.LAST_DIAG, null, 0);
        if (LAST_SAID.matcher(c).matches()) return new Parsed(Kind.LAST_SAID, null, 0);
        if (TEXT_ALWAYS.matcher(c).matches()) return new Parsed(Kind.TEXT_ALWAYS, null, 0);
        if (SMART.matcher(c).matches()) return new Parsed(Kind.SMART, null, 0);
        if (VOICE_OFF.matcher(c).matches()) return new Parsed(Kind.VOICE_OFF, null, 0);
        if (STATUS.matcher(c).matches()) return new Parsed(Kind.STATUS, null, 0);
        if (EXPLAIN.matcher(c).matches()) return new Parsed(Kind.EXPLAIN, null, 0);
        if (BARE.matcher(c).matches()) return new Parsed(Kind.EXPLAIN, null, 0);
        if (OFF.matcher(c).matches()) return new Parsed(Kind.OFF, null, 0);
        if (ON.matcher(c).matches()) return new Parsed(Kind.ON, null, 0);
        Matcher m = EXCEPT_FAV.matcher(c);
        if (m.matches()) return set(AnswerWho.EXCEPT_FAVOURITES, m.group(1));
        m = EVERYONE.matcher(c);
        if (m.matches()) return set(AnswerWho.EVERYONE, m.group(1));
        m = UNKNOWN_ONLY.matcher(c);
        if (m.matches()) return set(AnswerWho.UNKNOWN_ONLY, m.groupCount() >= 1 ? m.group(1) : null);
        m = SET_CALLS.matcher(c);
        if (m.matches()) {
            AnswerWho who = m.group(1) != null ? AnswerWho.UNKNOWN_ONLY : null;
            return set(who, m.group(2));
        }
        m = DELAY.matcher(c);
        if (m.matches()) {
            String n = m.group(1) != null ? m.group(1) : m.group(2);
            int sec = seconds(n);
            return sec > 0 ? new Parsed(Kind.SET, null, sec) : null;
        }
        return null;
    }

    private static Parsed set(AnswerWho who, String n) {
        if (n != null && !n.isEmpty()) {
            int sec = seconds(n);
            if (sec <= 0) return null; // "after a while": not ours
            return new Parsed(Kind.SET, who, sec);
        }
        return new Parsed(Kind.SET, who, 0);
    }
}
