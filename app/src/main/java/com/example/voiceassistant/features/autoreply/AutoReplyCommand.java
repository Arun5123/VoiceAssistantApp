package com.example.voiceassistant.features.autoreply;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Understands the auto-reply phrasings (input: the normalised English command). Every pattern is
 * anchored to the whole sentence so "reply to Ravi" (a normal reply) and "I'm driving" (driving
 * mode for everyone, features.comms) are left alone.
 *
 * <ul>
 *   <li>START: "auto reply to Amma and Ravi while I'm driving", "I'm busy for 2 hours, reply to my
 *       family", "turn on auto reply for Ravi until 6 pm", "reply to Amma automatically while I'm in a meeting"</li>
 *   <li>STOP: "stop auto reply", "turn off auto reply", "no more auto replies"</li>
 *   <li>STATUS: "who did you reply to?", "who got an auto reply", "is auto reply on"</li>
 *   <li>SET_TEXT: "change the auto reply message to I'm on the road, will call you back"</li>
 *   <li>TAMIL / ENGLISH: "auto reply in Tamil", "send the auto replies in English"</li>
 *   <li>LIST_SHOW / LIST_ADD / LIST_REMOVE: "who is on my auto reply list", "add Priya to auto reply",
 *       "remove Ravi from the auto reply list"</li>
 *   <li>GROUP_SET: "set my family to Amma, Appa and Priya"</li>
 * </ul>
 */
final class AutoReplyCommand {
    enum Kind { START, STOP, STATUS, SET_TEXT, TAMIL, ENGLISH, LIST_SHOW, LIST_ADD, LIST_REMOVE, GROUP_SET }

    final Kind kind;
    /** Names as spoken ("amma", "ravi", "my family"); empty when none were said. */
    final List<String> people;
    /** "driving", "busy", "meeting", "class", "call" or "" (START). */
    final String state;
    /** The time phrase after for/until ("2 hours", "6 pm"), or "". */
    final String until;
    /** SET_TEXT: the new text, or "" to ask for it; GROUP_SET: the group name. */
    final String text;

    private AutoReplyCommand(Kind kind, List<String> people, String state, String until, String text) {
        this.kind = kind;
        this.people = people;
        this.state = state;
        this.until = until;
        this.text = text;
    }

    private static AutoReplyCommand of(Kind kind) {
        return new AutoReplyCommand(kind, Collections.emptyList(), "", "", "");
    }

    private static Pattern p(String regex) {
        return Pattern.compile("^" + regex + "$");
    }

    private static final String AR = "(?:auto ?-?reply|autoreply|auto ?-?replies|automatic repl(?:y|ies))";
    private static final String STATE = "(?:i'?m|i am|im|i will be|i'll be) (driving|on the road|in the car|busy|in a meeting|in the meeting"
            + "|in a class|in class|on a call|sleeping|at work|out)";
    private static final String NUMBER = "(?:\\d+|an?|one|two|three|four|five|six|seven|eight|nine|ten|twelve|a couple of|couple of|half an?)";
    private static final Pattern TIME = Pattern.compile("(?:^|,? )(?:for|for the next|for another|the next) ((?:" + NUMBER
            + " )?(?:hours?|hrs?|minutes?|mins?))|(?:^|,? )(?:until|till|untill|up to|upto) ((?:about |around )?\\d{1,2}(?:[:.]\\d{2})?(?: ?[ap]\\.? ?m\\.?)?"
            + "(?: o'?clock)?|(?:the )?evening|(?:the )?afternoon|tonight|(?:the )?night|lunch(?: time)?)");

    private static final Pattern START_A = p("(?:please )?(?:(?:turn on|switch on|start|enable|set up|use) )?(?:an? )?" + AR
            + "(?: mode)?(?: on)?(?: (?:to|for) (.+?))?(?:,? (?:while|when|as|since|because) " + STATE + ")?(?: automatically)?");
    private static final Pattern START_B = p("(?:reply|respond|text back|send a reply|send replies) (?:to )?(.+?) automatically"
            + "(?:,? (?:while|when|as|since|because) " + STATE + ")?");
    private static final Pattern START_C = p("(?:automatically |auto )?(?:reply|respond|text back|answer) (?:to )?(.+?)(?: automatically)?,? (?:while|when|as|since|because) "
            + STATE);
    private static final Pattern START_D = p(STATE + "(?: now| right now)?,? (?:so |and |please )?(?:auto ?-?reply|automatically reply|reply|respond|text back|send an auto ?-?reply)"
            + " (?:to )?(.+?)(?: automatically| for me)?");
    private static final Pattern STOP = p("(?:stop|turn off|switch off|end|cancel|disable|pause) (?:the |my |all )?" + AR + "(?: mode)?(?: now)?"
            + "|" + AR + "(?: mode)? off|no more " + AR + "|stop (?:replying|answering) (?:to people |for me )?(?:automatically|for me)");
    private static final Pattern STATUS = p("who (?:did|have) you (?:auto ?-?)?(?:reply|replied|respond|responded|answer|answered|text|texted) (?:to|back)?(?: so far| today)?"
            + "|who (?:got|received|has got) (?:an |my |the )?" + AR + "(?: so far| today)?"
            + "|(?:is|was) " + AR + " (?:on|still on|active|running)|" + AR + " status|did you (?:auto ?-?)?reply to anyone(?: so far| today)?");
    private static final Pattern SET_TEXT = p("(?:set|change|make|update|edit) (?:the |my )?" + AR + " (?:message|text|wording)(?: (?:to|as|into) (.+))?");
    private static final Pattern LANG = p("(?:send |make |do |write )?(?:the |my )?" + AR + "(?: message| text)? in (tamil|english)");
    private static final Pattern LIST_SHOW = p("who(?:'s| is| are| all are)? (?:on|in) (?:my |the )?" + AR + " list|(?:show|read|tell me|what is|whats|what's) (?:me )?(?:my |the )?" + AR + " list");
    private static final Pattern LIST_ADD = p("add (.+?) to (?:my |the )?" + AR + "(?: list)?");
    private static final Pattern LIST_REMOVE = p("(?:remove|delete|take) (.+?) (?:from|off|out of) (?:my |the )?" + AR + "(?: list)?");
    private static final Pattern GROUP_SET = p("(?:set|change|update|save) my (family|friends|close friends|team) (?:list |group )?(?:for " + AR + " )?(?:to|as) (.+)");

    private static final String[] FILLER = {"hey jarvis ", "ok jarvis ", "jarvis ", "please ", "can you ", "could you ", "would you ", "kindly "};

    /** The command, or null when this isn't an auto-reply phrasing. */
    static AutoReplyCommand parse(String command) {
        if (command == null) return null;
        String c = clean(command);
        if (c.isEmpty()) return null;
        if (STOP.matcher(c).matches()) return of(Kind.STOP);
        if (STATUS.matcher(c).matches()) return of(Kind.STATUS);
        if (LIST_SHOW.matcher(c).matches()) return of(Kind.LIST_SHOW);
        Matcher m = LANG.matcher(c);
        if (m.matches()) return of("tamil".equals(m.group(1)) ? Kind.TAMIL : Kind.ENGLISH);
        m = SET_TEXT.matcher(c);
        if (m.matches()) return new AutoReplyCommand(Kind.SET_TEXT, Collections.emptyList(), "", "", m.group(1) == null ? "" : m.group(1).trim());
        m = LIST_ADD.matcher(c);
        if (m.matches()) return withPeople(Kind.LIST_ADD, m.group(1), "", "");
        m = LIST_REMOVE.matcher(c);
        if (m.matches()) return withPeople(Kind.LIST_REMOVE, m.group(1), "", "");
        m = GROUP_SET.matcher(c);
        if (m.matches()) {
            List<String> people = splitPeople(m.group(2));
            if (people.isEmpty()) return null;
            return new AutoReplyCommand(Kind.GROUP_SET, people, "", "", m.group(1));
        }

        // START: pull the time phrase out first so "busy for 2 hours, reply to my family" reads simply.
        String until = "";
        Matcher t = TIME.matcher(c);
        String rest = c;
        if (t.find()) {
            until = t.group(1) != null ? t.group(1) : t.group(2);
            rest = (c.substring(0, t.start()) + " " + c.substring(t.end())).replaceAll("\\s+", " ").replaceAll(" ,", ",").trim();
        }
        if (!rest.matches(".*\\b(?:auto ?-?repl|autorepl|automatic|automatically|reply|respond|text back|answer)\\w*\\b.*")) return null;
        m = START_A.matcher(rest);
        if (m.matches()) return start(m.group(1), m.group(2), until, true);
        m = START_B.matcher(rest);
        if (m.matches()) return start(m.group(1), m.group(2), until, false);
        m = START_C.matcher(rest);
        if (m.matches()) return start(m.group(1), m.group(2), until, false);
        m = START_D.matcher(rest);
        if (m.matches()) return start(m.group(2), m.group(1), until, false);
        return null;
    }

    private static AutoReplyCommand start(String who, String rawState, String until, boolean saidAutoReply) {
        List<String> people = who == null ? new ArrayList<>() : splitPeople(who);
        if (who != null && people.isEmpty()) return null;
        // "reply to Ravi while I'm driving" is clear; "reply to Ravi" alone is a normal reply (no match above).
        if (!saidAutoReply && people.isEmpty()) return null;
        return new AutoReplyCommand(Kind.START, people, state(rawState), until == null ? "" : until.trim(), "");
    }

    private static AutoReplyCommand withPeople(Kind kind, String who, String state, String until) {
        List<String> people = splitPeople(who);
        return people.isEmpty() ? null : new AutoReplyCommand(kind, people, state, until, "");
    }

    static String state(String raw) {
        if (raw == null) return "";
        if (raw.matches("driving|on the road|in the car")) return "driving";
        if (raw.matches("in (?:a |the )?meeting")) return "meeting";
        if (raw.matches("in (?:a )?class")) return "class";
        if (raw.equals("on a call")) return "call";
        return "busy";
    }

    private static final Pattern NOT_PERSON = Pattern.compile(
            "(?:me|myself|us|you|yourself|him|her|them|it|this|that|everyone|everybody|anyone|anybody|all|people|messages?"
                    + "|this message|the message|whatsapp|telegram|sms|email|emails|mails?|the|a|an)");

    /** "Amma, Appa and Ravi" -> [amma, appa, ravi]; "only my family" -> [my family]; empty when a part isn't a person. */
    static List<String> splitPeople(String raw) {
        List<String> out = new ArrayList<>();
        if (raw == null) return out;
        String s = raw.trim().replaceAll("^(?:only|just|to) ", "").replaceAll(" (?:only|alone)$", "");
        for (String part : s.split("\\s*,\\s*|\\s+and\\s+|\\s*&\\s*|\\s+or\\s+")) {
            String n = part.trim().replaceAll("^(?:and|only|just|to) ", "").trim();
            if (n.isEmpty()) continue;
            if (NOT_PERSON.matcher(n).matches() || n.matches("(?:the|this|that|a|an|your) .*") || n.split(" ").length > 4 || n.matches(".*\\d.*")
                    || !n.matches("[\\p{L}' .]+")) {
                return new ArrayList<>();
            }
            if (!out.contains(n)) out.add(n);
        }
        return out;
    }

    static String clean(String command) {
        String c = command.toLowerCase(Locale.ROOT).replaceAll("[?!.]+", " ").trim().replaceAll("\\s+", " ");
        boolean changed = true;
        while (changed) {
            changed = false;
            for (String f : FILLER) {
                if (c.startsWith(f)) {
                    c = c.substring(f.length()).trim();
                    changed = true;
                }
            }
        }
        return c.replaceAll("(?: please| jarvis| for me please)+$", "").trim();
    }
}
