package com.example.voiceassistant.features.inbox;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * What starts the inbox walk. The user can say "go through my Telegram messages", "go through my
 * Gmail", "sort out my Outlook inbox", "go through my Instagram DMs", "go through my Teams chats",
 * "go through my text messages", "open WhatsApp and go through my chats", "check my WhatsApp chats I
 * haven't replied to", "go through my unreplied Gmail emails and suggest replies", or without an app
 * "go through all my messages" (Jarvis then asks which app). "Read my emails" and "check my Gmail"
 * stay with the email reader; a plain "go through my WhatsApp messages" stays with the WhatsApp
 * notification round-up (listed before this feature), so WhatsApp here means the phrases it doesn't take.
 */
final class InboxCommand {
    private InboxCommand() {}

    private static final String PREFIX = "(?:(?:jarvis|please|can you|could you|will you|would you|now|ok|okay|hey|just|kindly"
            + "|i want you to|help me|let's|lets)\\s+)*";
    private static final String APP_NAMES = "(?:whatsapp business|whatsapp|telegram|gmail|google mail|outlook|instagram|insta"
            + "|microsoft teams|teams|google messages|samsung messages|sms|text messages|messages app|message app)";
    private static final String OPEN = "(?:(?:open|launch|go to|go into)\\s+(?:my\\s+|the\\s+)?" + APP_NAMES + "(?:\\s+app)?\\s+and\\s+)?";
    /** Verbs that only mean "work through them". */
    private static final String WALK = "(?:go through|run through|look through|work through|read through|sort out|sort through"
            + "|clean up|triage|catch me up on|catch up on|deal with|handle|review|walk me through|take me through)";
    /** Verbs other features own unless the user says "unreplied" / "suggest replies". */
    private static final String SOFT = "(?:check|read|reply to|answer|respond to|go over|look at|see)";
    private static final String QUAL = "(?:(?:unread|unreplied|unanswered|pending|new|latest|recent|today's|todays|all|every|the"
            + "|my|of|personal|important)\\s+)*";
    private static final String NOUN = "(?:messages|message|msgs|chats|chat|conversations|emails|email|mails|mail|inbox|dms|dm"
            + "|direct messages|texts)";
    private static final String TAIL = "(?:\\s+(?:"
            + "(?:that |which )?(?:i |i've |ive )?(?:haven't|have not|havent|didn't|did not|didnt|never|not)\\s+(?:yet\\s+)?(?:replied|reply"
            + "|responded|respond|answered|answer)(?:\\s+to)?(?:\\s+(?:them|yet))*"
            + "|(?:and|then)\\s+(?:suggest|give me|write|draft|help me with|help me write)\\s+(?:some\\s+)?(?:replies|answers|responses)"
            + "|(?:and|then)\\s+(?:help me\\s+)?(?:reply|answer|respond)(?:\\s+to\\s+(?:them|each|each one|people))?"
            + "|one by one|for me|today|now|please|right now|this morning|tonight|so far"
            + "))*";
    private static final Pattern UNREPLIED = Pattern.compile(
            "\\b(?:unreplied|unanswered|haven't replied|have not replied|havent replied|didn't reply|did not reply|didnt reply"
                    + "|not replied|haven't answered|didn't answer|haven't responded|suggest (?:some )?(?:replies|answers|responses)"
                    + "|help me reply|and reply)\\b");
    private static final Pattern WALK_ASK = Pattern.compile(
            "^" + PREFIX + OPEN + WALK + "\\s+" + QUAL + "(?:" + APP_NAMES + "(?:\\s+" + NOUN + ")?|" + NOUN
                    + "(?:\\s+(?:on|in|from)\\s+(?:my\\s+)?" + APP_NAMES + ")?)" + TAIL + "$");
    private static final Pattern SOFT_ASK = Pattern.compile(
            "^" + PREFIX + OPEN + SOFT + "\\s+" + QUAL + "(?:" + APP_NAMES + "\\s+)?" + NOUN
                    + "(?:\\s+(?:on|in|from)\\s+(?:my\\s+)?" + APP_NAMES + ")?" + TAIL + "$");
    /** Tamil: an app's name, "messages/mails" and "go through / reply". */
    private static final Pattern TAMIL_WALK = Pattern.compile("(?:மெசேஜ்|செய்தி|மெயில்|அரட்டை|சாட்)[^ ]*.*(?:பார்|படி|பதில்)");

    /** What the user asked for: the app (null when they didn't name one). */
    static final class Request {
        final InboxApp app;

        Request(InboxApp app) {
            this.app = app;
        }
    }

    static boolean matches(String command) {
        return parse(command) != null;
    }

    /** The request in the (lower-case English) command, or null when it isn't one. */
    static Request parse(String command) {
        if (command == null) return null;
        String raw = command.toLowerCase(Locale.ROOT);
        InboxApp app = InboxApp.find(raw);
        if (TAMIL_WALK.matcher(raw).find() && app != null && raw.matches(".*[\\u0B80-\\u0BFF].*")) return new Request(app);
        String s = normalize(raw);
        boolean walk = WALK_ASK.matcher(s).matches();
        boolean soft = !walk && SOFT_ASK.matcher(s).matches() && UNREPLIED.matcher(s).find();
        if (!walk && !soft) return null;
        if (app == null) {
            // Without an app only the whole-inbox phrases: "go through all my messages", not "check my email".
            return s.matches(".*\\b(?:messages|chats|dms|direct messages|conversations|inbox)\\b.*")
                    && !s.matches(".*\\b(?:emails?|mails?|texts)\\b.*") ? new Request(null) : null;
        }
        return new Request(app);
    }

    /** Lower case, no punctuation, one spelling per app ("whats app" -> "whatsapp"). */
    static String normalize(String command) {
        return (" " + command.toLowerCase(Locale.ROOT).replaceAll("[?!,.]", " ") + " ")
                .replaceAll("\\b(?:whats app|wats ?app|whatsap|whatsapps)\\b", "whatsapp")
                .replaceAll("\\bg mail\\b", "gmail")
                .replaceAll("\\bout look\\b", "outlook")
                .replaceAll("\\s+", " ").trim();
    }
}
