package com.example.voiceassistant.features.followups;

import com.example.voiceassistant.features.followups.Promise.Kind;
import com.example.voiceassistant.features.followups.Promise.Side;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What the user says about follow-ups (English; Tamil speech arrives translated). Pure Java.
 *
 * <ul>
 *   <li>Watch: "remind me if Ravi doesn't send the document by Friday", "remind me if I don't hear from
 *       Ravi by tomorrow", "Ravi said he'll pay me by the 5th", "Ravi promised to call me tomorrow".</li>
 *   <li>My promises: "I promised Ravi I'd send the report by Monday", "I told Amma I'll call her tonight".</li>
 *   <li>List: "what am I waiting for", "any pending follow-ups", "who owes me", "what did I promise".</li>
 *   <li>Done: "Ravi sent it", "Ravi paid", "I got the document from Ravi", "I called Amma".</li>
 *   <li>Forget: "forget that", "forget the Ravi one", "stop tracking Ravi".</li>
 *   <li>Switch: "stop tracking promises in my messages", "turn on follow-up tracking".</li>
 * </ul>
 */
public final class VoiceCommand {
    private VoiceCommand() {}

    public enum Type { WATCH, LIST, DONE, FORGET, OFF, ON }

    /** A parsed command. {@code who} is "" when none was named ("forget that", "what am I waiting for"). */
    public static final class Parsed {
        public final Type type;
        public final String who;
        public final Side side;
        public final Kind kind;
        public final String what;
        public final String thing;
        public final Due due;
        /** The command as said, kept as the promise's quote. */
        public final String said;

        Parsed(Type type, String who, Side side, Kind kind, String what, String thing, Due due, String said) {
            this.type = type;
            this.who = who;
            this.side = side;
            this.kind = kind;
            this.what = what;
            this.thing = thing;
            this.due = due;
            this.said = said;
        }

        static Parsed simple(Type type, String who, Side side) {
            return new Parsed(type, who, side, null, "", "", null, "");
        }

        @Override
        public String toString() {
            return type + " " + who + " " + side + " " + kind + " '" + what + "' [" + thing + "] " + due;
        }
    }

    private static final String NAME = "([a-z][a-z.'-]*(?: [a-z][a-z.'-]*){0,2}?)";
    private static final String NEG = "(?:doesn't|doesnt|does not|didn't|didnt|did not|hasn't|hasnt|has not|won't|wont|"
            + "will not|don't|dont|do not|haven't|havent|have not|fails to|forgets to)";

    private static final Pattern REMIND_IF = Pattern.compile("^(?:please )?(?:remind me|tell me|let me know|alert me|warn me)"
            + " (?:if|in case|when) " + NAME + " " + NEG + " (.+)$");
    private static final Pattern HEAR_FROM = Pattern.compile("^(?:please )?(?:remind me|tell me|let me know|alert me)"
            + " (?:if|in case) i " + NEG + " (?:hear|get a reply|get an answer|get a response)(?: back)? from " + NAME
            + "(?: (.+))?$");
    private static final Pattern SAID = Pattern.compile("^" + NAME + " (?:said|says|told me|has told me|promised(?: me)?|has promised(?: me)?)"
            + "(?: that)?(?: (?:he|she|they|he'll|she'll|they'll|he'd|she'd|they'd))?"
            + "(?: (?:will|would|would be|is going to|was going to|shall|is gonna|to))? (.+?)"
            + "(?:,? (?:so )?(?:remind me|keep track|track it|follow up|let me know)(?: if (?:he|she|they) (?:doesn't|don't|does not|do not|didn't))?.*)?$");
    private static final Pattern MINE = Pattern.compile("^i (?:promised|told|have promised|had promised|assured)(?: to)? " + NAME
            + "(?: that)? (?:i'll|i will|i'd|i would|i shall|i am going to|i'm going to|im going to|i am gonna|i'm gonna|to) (.+)$");
    private static final Pattern MINE_TO = Pattern.compile("^i (?:promised|have promised|said i would|said i'd) (?:to )?"
            + "(call|ring|pay|send|text|message|email|mail|ping|reply to|get back to|meet|visit|help) " + NAME + "(?: (.+))?$");

    private static final Pattern LIST_THEIRS = Pattern.compile("^(?:so )?(?:what|whom|who) (?:am i|are we) (?:still )?waiting (?:for|on)"
            + "|^(?:what|who) (?:all )?(?:is|are) (?:still )?pending(?: from (?:people|anyone|others))?$"
            + "|^who owes me(?: anything)?$|^what (?:did|have) (?:people|everyone|they|others) promised?(?: me)?"
            + "|^(?:any|anything) pending from (?:people|anyone|others)"
            + "|^(?:what (?:are|is)|any|list|show|read|tell me|read out|check) (?:all |out )?(?:my |the )?(?:pending )?"
            + "(?:follow ?ups|follow-ups|promises|pending promises)(?: (?:pending|left|today|for me))?$"
            + "|^(?:do i have|have i got) (?:any )?(?:pending )?(?:follow ?ups|follow-ups|promises)(?: pending)?$");
    private static final Pattern LIST_MINE = Pattern.compile("^what (?:did|have) i promised?(?: (?:anyone|people|to anyone|them))?$"
            + "|^(?:what are |list |read |tell me )?my (?:own )?promises$|^what do i owe(?: anyone| people)?$"
            + "|^(?:who|whom) (?:did|have) i promised?(?: anything)?$");
    private static final Pattern LIST_WHO = Pattern.compile("^what (?:did|has) " + NAME + " promised?(?: me| to send| to do)?$"
            + "|^what (?:is|was) " + NAME + " (?:supposed|meant) to (?:send|do|give)(?: me)?$"
            + "|^(?:am i|are we) (?:still )?waiting (?:for|on) " + NAME + "$");

    private static final Pattern DONE_THEIRS = Pattern.compile("^" + NAME + " (?:has |have |already |finally |just )*"
            + "(?:sent|send|paid|called|called me|replied|replied me|got back(?: to me)?|did it|has done it|done it|delivered|shared|"
            + "transferred|gave|returned|messaged|texted|responded|emailed|mailed|forwarded|kept (?:his|her|their) (?:word|promise))"
            + "(?: (?:it|that|them|me|the [a-z ]+|my [a-z ]+|back|the money|the payment))?(?: already| now| today| finally)?$");
    private static final Pattern GOT_FROM = Pattern.compile("^i (?:got|received|have got|have received|already got) "
            + "(?:it|that|them|the [a-z ]+|my [a-z ]+|the money|the payment|a call|the call|a reply) from " + NAME + "(?: already| now)?$");
    private static final Pattern DONE_MINE = Pattern.compile("^i (?:have |already |just )*(?:called|rang|paid|sent|texted|messaged|emailed|"
            + "mailed|replied to|got back to|met|visited|helped) " + NAME + "(?: (?:the [a-z ]+|it|back|already|now|today))*$");
    private static final Pattern MARK_DONE = Pattern.compile("^mark (?:the )?" + NAME + "(?:'s)? (?:one|follow ?up|follow-up|promise)"
            + " (?:as )?(?:done|complete|completed|kept)$");

    private static final Pattern FORGET_THAT = Pattern.compile("^(?:ok |okay )?(?:forget|drop|cancel|ignore|delete|remove) "
            + "(?:that|it|this|that one|this one|that promise|this follow ?up|that follow ?up|about it)$|^never mind that$");
    private static final Pattern FORGET_WHO = Pattern.compile("^(?:forget|drop|cancel|ignore|delete|remove) (?:about )?(?:the )?"
            + "(?:follow ?up |follow-up |promise |reminder )?(?:with |from |for |about )?" + NAME
            + "(?:'s)?(?: one| follow ?up| follow-up| promise| thing)?$"
            + "|^forget what " + NAME + " (?:said|promised)$"
            + "|^(?:stop|don't|dont) (?:tracking|watching|following up(?: with)?|follow up with|remind me about) " + NAME + "$");
    private static final Pattern OFF = Pattern.compile("^(?:stop|turn off|disable|switch off|pause) (?:tracking|watching|noticing) "
            + "(?:promises|follow ?ups|follow-ups)(?: in (?:my )?messages)?$"
            + "|^(?:turn off|disable|switch off|stop) (?:the )?(?:follow ?up|follow-up|promise) (?:tracker|tracking|reminders)$");
    private static final Pattern ON = Pattern.compile("^(?:start|turn on|enable|switch on|resume) (?:tracking|watching|noticing) "
            + "(?:promises|follow ?ups|follow-ups)(?: in (?:my )?messages)?$"
            + "|^(?:turn on|enable|switch on|start) (?:the )?(?:follow ?up|follow-up|promise) (?:tracker|tracking|reminders)$");

    /** Words that are never a person's name here. */
    private static final Set<String> NOT_NAMES = new HashSet<>(Arrays.asList("i", "me", "you", "he", "she", "they", "we", "it",
            "that", "this", "someone", "somebody", "anyone", "anybody", "everyone", "people", "the", "my", "a", "an", "what",
            "who", "there", "here", "one", "nobody", "something", "everything", "all", "to", "and", "so", "then", "if", "when",
            "she's", "he's", "it's", "i'm", "jarvis", "google", "alexa", "siri", "phone", "mom's", "remind", "tell", "please"));

    /** The command, or null when it isn't about follow-ups. {@code c} is lower-case English, punctuation stripped. */
    public static Parsed parse(String command, LocalDateTime now) {
        if (command == null) return null;
        String c = command.trim().toLowerCase(Locale.ROOT).replace('’', '\'').replaceAll("\\s+", " ");
        if (c.isEmpty()) return null;
        Matcher m;
        if (OFF.matcher(c).find()) return Parsed.simple(Type.OFF, "", null);
        if (ON.matcher(c).find()) return Parsed.simple(Type.ON, "", null);
        if (LIST_MINE.matcher(c).find()) return Parsed.simple(Type.LIST, "", Side.MINE);
        if ((m = LIST_WHO.matcher(c)).find()) {
            String who = firstGroup(m);
            if (name(who)) return Parsed.simple(Type.LIST, who, null);
        }
        if (LIST_THEIRS.matcher(c).find()) return Parsed.simple(Type.LIST, "", Side.THEIRS);
        if (FORGET_THAT.matcher(c).find()) return Parsed.simple(Type.FORGET, "", null);
        if ((m = FORGET_WHO.matcher(c)).find()) {
            String who = firstGroup(m);
            if (name(who)) return Parsed.simple(Type.FORGET, who, null);
        }
        if ((m = MARK_DONE.matcher(c)).find() && name(m.group(1))) return Parsed.simple(Type.DONE, m.group(1), null);
        if ((m = GOT_FROM.matcher(c)).find() && name(m.group(1))) return Parsed.simple(Type.DONE, m.group(1), Side.THEIRS);
        if ((m = DONE_MINE.matcher(c)).find() && name(m.group(1))) return Parsed.simple(Type.DONE, m.group(1), Side.MINE);
        if ((m = DONE_THEIRS.matcher(c)).find() && name(m.group(1))) return Parsed.simple(Type.DONE, m.group(1), Side.THEIRS);

        if ((m = HEAR_FROM.matcher(c)).find() && name(m.group(1))) {
            String rest = m.group(2) == null ? "" : m.group(2);
            Due due = DueParser.parse(rest, now);
            if (due == null) due = PromiseExtractor.defaultDue(Kind.REPLY, now);
            return new Parsed(Type.WATCH, People.clean(capitalize(m.group(1))), Side.THEIRS, Kind.REPLY, "get back to you", "", due, command.trim());
        }
        if ((m = REMIND_IF.matcher(c)).find() && name(m.group(1))) return watch(m.group(1), m.group(2), Side.THEIRS, command, now);
        if ((m = MINE.matcher(c)).find() && name(m.group(1))) return watch(m.group(1), m.group(2), Side.MINE, command, now);
        if ((m = MINE_TO.matcher(c)).find() && name(m.group(2))) {
            String rest = m.group(1) + " " + m.group(2) + (m.group(3) == null ? "" : " " + m.group(3));
            return watch(m.group(2), rest, Side.MINE, command, now);
        }
        if ((m = SAID.matcher(c)).find() && name(m.group(1))) return watch(m.group(1), m.group(2), Side.THEIRS, command, now);
        return null;
    }

    /** "send the document by friday" said about {@code who}: what, kind and when, through the message extractor. */
    private static Parsed watch(String who, String rest, Side side, String said, LocalDateTime now) {
        String r = rest.trim().replaceAll("^(?:to |that )", "");
        // "pay me" means pay the user ("pay you" as Ravi would say it); the user's own "call him" stays as said.
        if (side == Side.THEIRS) r = (" " + r + " ").replace(" me ", " you ").replace(" my ", " your ").trim();
        PromiseExtractor.Found f = PromiseExtractor.extract("I'll " + r, now);
        if (f == null) {
            if (side == Side.THEIRS) f = PromiseExtractor.extract("I'll " + r + " tomorrow", now);
            if (f == null) return null;
            Due d = DueParser.parse(r, now);
            if (d == null) d = PromiseExtractor.defaultDue(f.kind, now);
            f = new PromiseExtractor.Found(f.kind, f.what, f.thing, d, false, false);
        }
        String what = f.what;
        if (side == Side.MINE) {
            String them = pronounFor(who);
            what = what.replaceAll("(?<![\\w'])(you|" + Pattern.quote(who) + ")(?![\\w'])", them);
        }
        return new Parsed(Type.WATCH, People.clean(capitalize(who)), side, f.kind, what, f.thing, f.due, said.trim());
    }

    /** "her" for Amma, Akka, Paati...; "him" for Appa, Anna...; else "them". */
    static String pronounFor(String who) {
        String w = who.toLowerCase(Locale.ROOT);
        if (w.matches("amma|mom|mum|mother|akka|thangachi|paati|patti|aunty|auntie|wife|sister|chithi|athai|mami|madam")) return "her";
        if (w.matches("appa|dad|father|anna|thambi|thatha|uncle|husband|brother|chithappa|mama|maama|sir")) return "him";
        return "them";
    }

    private static String firstGroup(Matcher m) {
        for (int i = 1; i <= m.groupCount(); i++) if (m.group(i) != null) return m.group(i);
        return "";
    }

    static boolean name(String who) {
        if (who == null || who.isEmpty()) return false;
        for (String w : who.split(" ")) if (NOT_NAMES.contains(w)) return false;
        return who.length() >= 2 && who.split(" ").length <= 3;
    }

    static String capitalize(String name) {
        StringBuilder b = new StringBuilder();
        for (String w : name.trim().split("\\s+")) {
            if (w.isEmpty()) continue;
            if (b.length() > 0) b.append(' ');
            b.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return b.toString();
    }
}
