package com.example.voiceassistant.features.schedmsg;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Understands the scheduled-message phrasings (input: the normalised English command).
 * <ul>
 *   <li>SCHEDULE: "remind Ravi in 3 days about the payment", "send Amma a message tomorrow at 9 saying
 *       good morning", "message Ravi on Friday to follow up on the document", "WhatsApp Priya tonight
 *       that I'll be late", "schedule a message to Ravi" (asks when and what)</li>
 *   <li>LIST: "what messages are scheduled?", "show my scheduled messages"</li>
 *   <li>CANCEL: "cancel the message to Ravi", "don't send the message to Amma", "cancel all scheduled messages"</li>
 * </ul>
 * A send without a time ("message Ravi saying hi") is a normal message and is left alone, as is
 * "remind me ..." (a reminder for the user).
 */
final class SchedMsgCommand {
    enum Kind { SCHEDULE, LIST, CANCEL }

    /** How the message content was given. */
    enum Content { NONE, SAY, ABOUT, TO }

    final Kind kind;
    /** The person as spoken ("ravi", "amma"); "" for LIST and "cancel all". */
    final String person;
    /** The time phrase ("in 3 days", "tomorrow at 9"), or "". */
    final String when;
    final Content content;
    /** The words after "saying"/"about"/"to", or "". */
    final String text;
    /** "whatsapp", "telegram", "sms", "signal" or "" when not said. */
    final String app;

    SchedMsgCommand(Kind kind, String person, String when, Content content, String text, String app) {
        this.kind = kind;
        this.person = person == null ? "" : person;
        this.when = when == null ? "" : when;
        this.content = content;
        this.text = text == null ? "" : text;
        this.app = app == null ? "" : app;
    }

    private static final Pattern LIST = Pattern.compile("^(?:(?:what|which) (?:messages|texts|msgs)(?: do i have| have i got)? (?:are |have i |did i )?(?:scheduled|planned|lined up|queued|pending)(?: to go| to send)?"
            + "|(?:show|list|read|tell)(?: me)?(?: out)? (?:my |the |all )?(?:all )?(?:scheduled|pending|upcoming|planned) (?:messages|texts|msgs)"
            + "|(?:do i have |are there |have i got )?any (?:scheduled|pending|upcoming) (?:messages|texts)"
            + "|(?:my )?scheduled messages"
            + "|what (?:messages )?(?:will|are) you (?:going to )?send(?:ing)?(?: later| for me)?)$");

    private static final Pattern CANCEL_ALL = Pattern.compile("^(?:cancel|delete|remove|clear|stop) (?:all )?(?:of )?(?:my |the )?(?:all )?(?:scheduled|pending|upcoming) (?:messages|texts)$");
    private static final Pattern CANCEL = Pattern.compile("^(?:cancel|delete|remove|unschedule|stop|don'?t send|do not send|never mind)"
            + "(?: the| my| that)?( scheduled| pending)? (?:message|text|msg|whatsapp|sms)(?: (?:to|for) (.+?))?(?: (?:on|for|at|tomorrow|today|in) .*)?$");
    private static final Pattern DONT_SEND = Pattern.compile("^(?:don'?t|do not) send (.+?) (?:the|that|my) (?:scheduled )?(?:message|text)(?: .*)?$");

    private static final Pattern VERB = Pattern.compile("^(remind|schedule(?: sending)?|send|message|text|msg|whatsapp|telegram|sms|ping) (.+)$");
    /** "a message to", "a whatsapp message for", "a reminder to": the recipient follows. */
    private static final Pattern PREFIX = Pattern.compile("^(?:an? )?(?:scheduled )?(?:(whatsapp|telegram|sms|signal|text) )?(?:message|text|msg|reminder|note|whatsapp|sms)s? (?:to|for) (.+)$");
    /** "Amma a message ...": the recipient comes first. */
    private static final Pattern RECIPIENT_FIRST = Pattern.compile("^(.+?) (?:an? )?(?:(whatsapp|telegram|sms|signal|text) )?(?:message|text|msg|reminder|note|whatsapp|sms)\\b ?(.*)$");
    private static final Pattern APP = Pattern.compile("\\b(?:on|via|by|through|in|using|over) (whatsapp|telegram|sms|signal|text message|text)\\b");
    private static final Pattern MARKER = Pattern.compile(" (saying|that says|which says|to say|and say|and tell (?:him|her|them)(?: that)?|telling (?:him|her|them)(?: that)?"
            + "|that|about|regarding|re|to)(?: |$)|: ");

    private static final Pattern TAIL = Pattern.compile("(?:^|,? )(" + SchedWhen.TOKEN + "(?:,? (?:and )?" + SchedWhen.TOKEN + ")*)$");

    private static final Pattern RECURRING = Pattern.compile("\\b(?:every ?(?:day|night|morning|evening|week|month|monday|tuesday|wednesday|thursday|friday|saturday|sunday)|daily|weekly|monthly)\\b");
    private static final Pattern GREETING = Pattern.compile("\\bgood (morning|afternoon|evening|night)\\b");
    private static final Pattern UNGREET = Pattern.compile("\\bgood(morning|afternoon|evening|night)\\b");

    private static final String[] FILLER = {"hey jarvis ", "ok jarvis ", "jarvis ", "please ", "can you ", "could you ", "would you ", "kindly ",
            "i want you to ", "i want to ", "i'd like to ", "can i "};

    /** The command, or null when this isn't a scheduled-message phrasing. */
    static SchedMsgCommand parse(String command) {
        if (command == null) return null;
        String c = clean(command);
        if (c.isEmpty()) return null;
        if (LIST.matcher(c).matches()) return new SchedMsgCommand(Kind.LIST, "", "", Content.NONE, "", "");
        if (CANCEL_ALL.matcher(c).matches()) return new SchedMsgCommand(Kind.CANCEL, "", "", Content.NONE, "", "");
        Matcher m = CANCEL.matcher(c);
        if (m.matches()) {
            boolean scheduled = m.group(1) != null;
            String who = m.group(2) == null ? "" : m.group(2).trim();
            if (!who.isEmpty() && !isPerson(who)) return null;
            // A bare "cancel the message" belongs to whatever message is being written.
            if (who.isEmpty() && !scheduled) return null;
            return new SchedMsgCommand(Kind.CANCEL, who, "", Content.NONE, "", "");
        }
        m = DONT_SEND.matcher(c);
        if (m.matches() && isPerson(m.group(1).trim())) {
            return new SchedMsgCommand(Kind.CANCEL, m.group(1).trim(), "", Content.NONE, "", "");
        }
        return schedule(c);
    }

    private static SchedMsgCommand schedule(String c) {
        // Scheduled messages are one-off: "remind me every day at 8 ..." is a recurring reminder.
        if (RECURRING.matcher(c).find()) return null;
        // "good morning" / "good night" is a greeting, not a time ("WhatsApp Amma good morning").
        c = GREETING.matcher(c).replaceAll("good$1");
        Matcher v = VERB.matcher(c);
        if (!v.matches()) return null;
        String verb = v.group(1);
        String rest = v.group(2).trim();
        boolean remind = verb.equals("remind");
        boolean explicit = verb.startsWith("schedule");
        String app = verb.matches("whatsapp|telegram|sms") ? verb : (verb.equals("text") ? "sms" : "");

        String person = null;
        Matcher pm = PREFIX.matcher(rest);
        if (!remind && pm.matches()) {
            if (pm.group(1) != null) app = appName(pm.group(1));
            rest = pm.group(2).trim();
        } else if (!remind && (verb.equals("send") || explicit)) {
            Matcher rf = RECIPIENT_FIRST.matcher(rest);
            if (!rf.matches()) return null;
            person = rf.group(1).trim();
            if (rf.group(2) != null) app = appName(rf.group(2));
            rest = rf.group(3).trim();
        }

        // The recipient: from the start up to the first time phrase, app phrase or content marker.
        if (person == null) {
            String padded = " " + rest + " ";
            int cut = padded.length();
            Matcher t = SchedWhen.PHRASE.matcher(padded);
            if (t.find()) cut = Math.min(cut, t.start());
            Matcher a = APP.matcher(padded);
            if (a.find()) cut = Math.min(cut, a.start());
            Matcher mk = MARKER.matcher(padded);
            if (mk.find(1)) cut = Math.min(cut, mk.start());
            person = padded.substring(0, cut).trim();
            rest = padded.substring(cut).trim();
        }
        person = person.replaceAll("^(?:to|for) ", "").trim();
        if (!isPerson(person)) return null;

        // Content: after the first marker; the time and app phrases sit before it.
        String head = rest;
        String body = "";
        Content content = Content.NONE;
        Matcher mk = MARKER.matcher(" " + rest + " ");
        if (mk.find()) {
            String padded = " " + rest + " ";
            head = padded.substring(0, mk.start()).trim();
            body = padded.substring(mk.end()).trim();
            String marker = mk.group(1) == null ? ":" : mk.group(1);
            if (marker.equals("about") || marker.equals("regarding") || marker.equals("re")) content = Content.ABOUT;
            else if (marker.equals("to")) content = Content.TO;
            else content = Content.SAY;
        }
        Matcher am = APP.matcher(head);
        if (am.find()) {
            app = appName(am.group(1));
            head = (head.substring(0, am.start()) + " " + head.substring(am.end())).trim();
        }
        String when = "";
        Matcher t = SchedWhen.PHRASE.matcher(head);
        if (t.find()) when = t.group().trim();
        if (when.isEmpty() && !body.isEmpty()) {
            // "remind Ravi about the payment in 3 days": the time came last.
            // Said inside a message ("saying the meeting is at 5 tomorrow"), a bare "at 5" belongs to the text.
            Matcher tail = TAIL.matcher(body);
            int from = 0;
            while (from < body.length() && tail.find(from)) {
                String found = tail.group(1).trim();
                if (content == Content.SAY && found.matches("(?:at|by|around|about) .*")) {
                    from = tail.start() + 1;
                    continue;
                }
                when = found;
                body = body.substring(0, tail.start()).trim();
                break;
            }
            Matcher bodyApp = Pattern.compile(",? " + APP.pattern() + "$").matcher(body);
            if (bodyApp.find()) {
                app = appName(bodyApp.group(1));
                body = body.substring(0, bodyApp.start()).trim();
            }
        }
        body = UNGREET.matcher(body.replaceAll("[,\\s]+$", "").trim()).replaceAll("good $1");
        if (body.isEmpty()) content = Content.NONE;
        // Without a time it's a normal message (or a normal reminder); "schedule ..." asks for the time.
        if (when.isEmpty() && !explicit) return null;
        if (remind && content == Content.NONE && when.isEmpty()) return null;
        return new SchedMsgCommand(Kind.SCHEDULE, person, when, content, body, app);
    }

    static String appName(String spoken) {
        if (spoken == null) return "";
        switch (spoken) {
            case "whatsapp": return "whatsapp";
            case "telegram": return "telegram";
            case "signal": return "signal";
            default: return "sms";
        }
    }

    private static final Pattern NOT_PERSON = Pattern.compile(
            "(?:me|myself|us|you|yourself|him|her|them|it|this|that|everyone|everybody|anyone|anybody|all|people|messages?|someone|somebody"
                    + "|whatsapp|telegram|sms|email|emails|mails?|the|a|an|my|to|i|we|the message|a message|reminder|reminders|alarm|timer)");

    /** A person's name or relation: 1-3 words of letters, not "me"/"everyone"/"the message". */
    static boolean isPerson(String s) {
        if (s == null) return false;
        String t = s.trim();
        if (t.isEmpty() || NOT_PERSON.matcher(t).matches()) return false;
        if (t.matches("(?:me|myself|us|you|him|her|them|i|we|it|my) .*")) return false;
        if (t.matches("(?:the|this|that|a|an|your|our|all) .*") || t.matches(".*\\b(?:and|or|everyone|all|the|a|message|text|voice|audio|birthday|wish)\\b.*")) return false;
        if (t.split(" ").length > 3 || t.contains("'s ")) return false;
        return t.matches("[\\p{L}' .]+");
    }

    static String clean(String command) {
        String c = command.toLowerCase(Locale.ROOT).replaceAll("[?!]+", " ").replaceAll("\\.(?=\\s|$)", " ").trim().replaceAll("\\s+", " ");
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
        return c.replaceAll("(?: please| jarvis| for me)+$", "").trim();
    }
}
