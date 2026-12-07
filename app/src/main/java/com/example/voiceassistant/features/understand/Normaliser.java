package com.example.voiceassistant.features.understand;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns the many ways of saying a thing into the words the existing parsers expect ("ring up Ravi" -> "call ravi",
 * "what's TCS trading at" -> "tcs share price"). Pure, anchored and conservative: only the head of a sentence is rewritten,
 * dictated text after "saying", "that says" or a colon is never touched, names and numbers pass through unchanged, and
 * {@link Understand#prepare} only uses a rewrite when the sentence as spoken was not already understood.
 */
public final class Normaliser {
    private Normaliser() {}

    /** Where dictated words begin: the head before it may be rewritten, everything from it on stays exactly as spoken. */
    private static final Pattern DICTATION = Pattern.compile("\\b(?:saying|that says|which says|says|with the message|message is|note that|with text)\\b|:");

    private static final String NOT_A_NAME = "(?!you\\b|me\\b|jarvis\\b|someone\\b|somebody\\b|anyone\\b|us\\b|number\\b|health\\b|storage\\b|battery\\b|settings?\\b|"
            + "bill\\b|book\\b|is\\b|status\\b|volume\\b|screen\\b|call\\b)";

    private static final String CLAUSE_START = "(?:i|i'm|im|i'll|we|we're|we'll|am|will|can't|cant|don't|dont|please|call|come|reach|bring|meet|pick|wait|"
            + "the|my|it|there|do|are|is|let|reply|send|buy|take|check|remember|start|stop)";

    private static final Object[][] RULES = {
            // ---- calls
            {"^(?:ring up|phone|buzz|dial up|call up) " + NOT_A_NAME + "(.+)$", "call $1"},
            {"^give (.+?) a (?:call|ring|buzz|missed call)$", "call $1"},
            {"^make a (?:phone )?call to (.+)$", "call $1"},
            // ---- messages
            {"^(?:text|ping|sms|msg) (?!message\\b|messages\\b|me\\b|my\\b|size\\b|book\\b|to\\b|editor\\b|file\\b|\\S+ (?:that|saying|says)\\b)(.+)$", "message $1"},
            {"^(?:drop|shoot) (?:a |an )?(?:quick )?(?:message|msg|line|text|note) to (.+)$", "send a message to $1"},
            {"^send (?:a |an )?(?:quick )?(?:text|sms|msg) to (.+)$", "send a message to $1"},
            {"^send (\\w+) (?:a )?(?:message|text|msg) (?!saying)(" + CLAUSE_START + "\\b.*)$", "send a message to $1 saying $2"},
            // ---- reminders, timers
            {"^(?:do not|don't|dont) let me forget (?:to )?(.+)$", "remind me to $1"},
            {"^(?:count ?down|countdown) (?:for |from |of )?(.+)$", "set a timer for $1"},
            {"^(remind me) about (.+?) when i (?:get|come|am|reach|arrive)(?: back)?(?: to| at)? home$", "$1 to $2 when i reach home"},
            {"^(remind me to .+?) when i (?:get|come|am|arrive)(?: back)?(?: to| at)? home$", "$1 when i reach home"},
            {"^when i (?:get|reach|come|arrive|am)(?: back)?(?: to| at)? home,? (remind me to .+)$", "$1 when i reach home"},
            {"^in (\\d+ (?:minutes?|hours?|days?|weeks?)) remind (\\w+) (about .+)$", "remind $2 in $1 $3"},
            // ---- stocks
            {"^what(?:'s| is) (?:the )?(.+?) trading at(?: now| today| right now)?$", "$1 share price"},
            {"^(.+?) (?:stock|share) (?:status|update|rate|value|quote)$", "$1 share price"},
            {"^how(?:'s| is) (.+?) (?:stock|share|shares|stocks)(?: doing| today| now)?$", "how is $1 doing"},
            // ---- money
            // BUG-35: a bare "dollar rate" fell to the matcher, which offered the international gold price.
            {"^(?:what(?:'s| is) )?(?:the )?(?:us |american )?dollar (?:rate|price|value|exchange rate)(?: today| now| in india)?$", "dollar to rupee"},
            {"^how much (?:cash|money) do i have(?: in (?:my )?(?:bank|account))?(?: now| right now)?$", "what's my balance"},
            {"^(?:check|tell me|show me|what is|what's|whats) my (?:bank |account |current )?balance$", "what's my balance"},
            {"^(\\d+) without gst$", "remove gst from $1"},
            {"^take out gst from (.+)$", "remove gst from $1"},
            {"^gst (\\d+) percent on (\\d+)$", "add $1 percent gst to $2"},
            {"^(\\d+) (?:plus|with|including) (\\d+) percent gst$", "add $2 percent gst to $1"},
            // ---- day, memory, phone
            {"^(?:morning|daily) (?:update|brief|briefing)$", "brief me"},
            {"^what(?:'s| is) coming up(?: next)?$", "what's next on my schedule"},
            {"^i forgot where i (?:parked|left my car|kept my car)$", "where did i park"},
            {"^which app (?:is )?(?:using|draining|eating|uses) (?:my |the |most )?battery$", "what's draining my battery"},
            {"^(?:flashlight|torch) on$", "turn on the flashlight"},
            {"^(?:flashlight|torch) off$", "turn off the flashlight"},
            {"^(?:switch|put) on (?:the )?(?:torch|flashlight)$", "turn on the flashlight"},
            {"^(?:switch|put) off (?:the )?(?:torch|flashlight)$", "turn off the flashlight"},
            {"^(?:switch|put|shut) off (?:the )?(tv|television)$", "turn off the tv"},
            {"^(tv|television) off$", "turn off the tv"},
            {"^take me to (.+)$", "navigate to $1"},
            {"^(?:directions|route) to (.+)$", "navigate to $1"},
            {"^(?:i want to go|let's go|lets go|navigate) home$", "take me home"},
            {"^is (?:github|git hub) (?:working|up|not working)$", "is github down"},
            // ---- speech-recogniser slips (whole words only)
    };

    private static final Pattern[] COMPILED = new Pattern[RULES.length];

    static {
        for (int i = 0; i < RULES.length; i++) COMPILED[i] = Pattern.compile((String) RULES[i][0]);
    }

    private static final String[][] SLIPS = {
            {"\\bcalender\\b|\\bcalandar\\b", "calendar"},
            {"\\balaram\\b|\\balarum\\b", "alarm"},
            {"\\bwether\\b|\\bweathre\\b|\\bwheather\\b", "weather"},
            {"\\bmesage\\b|\\bmessge\\b|\\bmassage\\b(?= (?:to|from) )", "message"},
            {"\\bflash light\\b|\\btorch light\\b|\\bflashlite\\b", "flashlight"},
            {"\\bwatsapp\\b|\\bwhatsap\\b|\\bwhats ap\\b|\\bwhatsup\\b(?= (?:message|chat))", "whatsapp"},
            {"\\btommorow\\b|\\btomorow\\b|\\btommorrow\\b", "tomorrow"},
            {"\\bremainder\\b(?= (?:me|at|for|to))", "reminder"},
            {"\\bstand up\\b(?= (?:report|update))", "standup"},
    };

    /** The sentence in the words the parsers expect, or the same sentence when no rule applies. Never empty. */
    public static String normalise(String sentence) {
        if (sentence == null) return "";
        String s = sentence.trim().replaceAll("\\s+", " ");
        if (s.isEmpty() || !s.equals(s.toLowerCase(Locale.ROOT))) return sentence;
        String head = s;
        String tail = "";
        Matcher d = DICTATION.matcher(s);
        if (d.find()) {
            head = s.substring(0, d.end());
            tail = s.substring(d.end());
        }
        String h = head;
        for (String[] slip : SLIPS) h = h.replaceAll(slip[0], slip[1]);
        // Rules look at the head only; the dictation marker and everything after it stay exactly as spoken.
        String marker = "";
        if (!tail.isEmpty()) {
            Matcher m = DICTATION.matcher(h);
            if (m.find()) {
                marker = h.substring(m.start());
                h = h.substring(0, m.start()).trim();
            }
        }
        boolean fired = !h.equals(marker.isEmpty() ? head : head.substring(0, head.length() - marker.length()).trim());
        for (int i = 0; i < COMPILED.length; i++) {
            Matcher m = COMPILED[i].matcher(h);
            if (m.matches()) {
                h = m.replaceFirst((String) RULES[i][1]);
                fired = true;
                break;
            }
        }
        if (!fired) return sentence;
        String joined = marker.isEmpty() ? h : (marker.startsWith(":") ? h + marker : h + " " + marker);
        String out = (joined + tail).replaceAll("\\s+", " ").trim();
        return out.isEmpty() ? sentence : out;
    }

    private static final String[][] CONTRACTIONS = {
            {"\\bwhat's\\b", "what is"}, {"\\bwhats\\b", "what is"}, {"\\bhow's\\b", "how is"}, {"\\bwhere's\\b", "where is"},
            {"\\bwho's\\b", "who is"}, {"\\bwhen's\\b", "when is"}, {"\\bthat's\\b", "that is"}, {"\\bi'm\\b", "i am"}, {"\\bim\\b", "i am"},
            {"\\bi've\\b", "i have"}, {"\\bi'll\\b", "i will"}, {"\\bdon't\\b", "do not"}, {"\\bdoesn't\\b", "does not"}, {"\\bdidn't\\b", "did not"},
            {"\\bhaven't\\b", "have not"}, {"\\bcan't\\b", "can not"}, {"\\bgonna\\b", "going to"}, {"\\bwanna\\b", "want to"}, {"\\bgotta\\b", "have to"},
            {"\\blemme\\b", "let me"}, {"\\bgimme\\b", "give me"}, {"\\bit's\\b", "it is"}, {"\\blet's\\b", "let us"},
    };

    /** The same sentence with contractions spelled out; equal to the input when there are none. */
    public static String expandContractions(String sentence) {
        String s = sentence;
        for (String[] c : CONTRACTIONS) s = s.replaceAll(c[0], c[1]);
        return s;
    }
}
