package com.example.voiceassistant.features.chatread;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Understanding "read this chat", "read my WhatsApp chat with Ravi" and the answer to "Shall I reply?". */
final class ChatCommand {
    private ChatCommand() {}

    private static final String APP = "(whatsapp|whats app|telegram)";
    private static final Pattern THIS = Pattern.compile(
            "\\bread (?:out )?(?:(?:this|the|my|the current|this current) )?(?:" + APP + " )?(?:group )?(?:chat|conversation)(?: (?:aloud|out loud|for me|to me))?$"
                    + "|\\bread (?:out )?(?:the )?(?:(?:last|latest|recent) )?(?:few )?messages (?:in|on|of|from) (?:this|the) (?:chat|screen|conversation)\\b"
                    + "|\\bwhat (?:does|do) (?:this|the) (?:chat|conversation) say\\b");
    /** "with Ravi" for chats and messages; "from Ravi" only for chats, so "read my messages from Ravi" stays a notification read. */
    private static final Pattern WITH = Pattern.compile(
            "\\b(?:read|check|open and read|read out)\\b (?:out )?(?:me )?(?:my |the )?(?:" + APP + " )?"
                    + "(?:(?:chat|chats|conversation|messages) with|(?:chat|conversation) from) (.+?)(?: (?:on|in) " + APP + ")?$");
    /** "read Ravi's WhatsApp chat". */
    private static final Pattern POSSESSIVE = Pattern.compile(
            "\\bread (?:out )?(?:me )?([a-z][a-z .]{0,40}?)'s (?:" + APP + " )?(?:chat|conversation)(?: (?:on|in) " + APP + ")?$");
    private static final Pattern SAID = Pattern.compile(
            "\\bwhat (?:did|has) (.+?) (?:say|said|sent|send|written|write|wrote)(?: to me| me)? (?:on|in) " + APP + "\\b");
    private static final Pattern NAME_TAIL = Pattern.compile("\\s+(?:please|aloud|out loud|for me|to me|now)$");
    /** "what did she say on WhatsApp": the person whose chat is on screen. */
    private static final Set<String> THIRD_PERSON = new HashSet<>(Arrays.asList("he", "she", "they", "him", "her", "them"));
    /** Not a contact: "what did you say on WhatsApp", "what did I send on WhatsApp". */
    private static final Set<String> NOT_A_NAME = new HashSet<>(Arrays.asList("i", "me", "you", "we", "us", "it", "this", "that",
            "everyone", "everybody", "someone", "somebody", "anyone", "anybody", "today", "yesterday", "tonight", "last night",
            "this week", "last week", "group", "family group", "whatsapp", "telegram"));

    /** What the user asked for. */
    static final class Request {
        /** "read this chat": the chat already on screen. */
        final boolean thisChat;
        /** The contact to open, or null for {@link #thisChat}. */
        final String name;
        final ChatScreen.App app;

        Request(boolean thisChat, String name, ChatScreen.App app) {
            this.thisChat = thisChat;
            this.name = name;
            this.app = app;
        }
    }

    static boolean matches(String command) {
        return parse(command) != null;
    }

    /** The request, or null when this isn't a chat-reading command. */
    static Request parse(String command) {
        if (command == null) return null;
        String c = command.trim();
        Matcher m = THIS.matcher(c);
        if (m.find()) return new Request(true, null, app(m.group(1)));
        m = WITH.matcher(c);
        if (m.find()) return named(m.group(2), m.group(1) != null ? m.group(1) : m.group(3), ChatScreen.App.WHATSAPP);
        m = POSSESSIVE.matcher(c);
        if (m.find()) return named(m.group(1), m.group(2) != null ? m.group(2) : m.group(3), ChatScreen.App.WHATSAPP);
        m = SAID.matcher(c);
        if (m.find()) return named(m.group(1), m.group(2), ChatScreen.App.WHATSAPP);
        return null;
    }

    /** A request for someone's chat; "him"/"her" mean the chat on screen; null when it isn't a person. */
    private static Request named(String raw, String appWord, ChatScreen.App fallback) {
        ChatScreen.App app = appWord == null ? fallback : app(appWord);
        String name = cleanName(raw);
        if (THIRD_PERSON.contains(name)) return new Request(true, null, appWord == null ? ChatScreen.App.UNKNOWN : app);
        if (name.isEmpty() || NOT_A_NAME.contains(name) || name.split("\\s+").length > 4) return null;
        return new Request(false, name, app);
    }

    private static String cleanName(String raw) {
        String n = raw == null ? "" : raw.trim();
        Matcher tail;
        while ((tail = NAME_TAIL.matcher(n)).find()) n = n.substring(0, tail.start()).trim();
        // "my wife", "the plumber": nicknames are saved without "my" (ContactAliases drops it too).
        return n.replaceFirst("^(?:my|the)\\s+(?=\\S)", "").trim();
    }

    private static ChatScreen.App app(String word) {
        if (word == null) return ChatScreen.App.UNKNOWN;
        return word.startsWith("tele") ? ChatScreen.App.TELEGRAM : ChatScreen.App.WHATSAPP;
    }

    // ------------------------------------------------------------------ the answer to "Shall I reply?"

    private static final Pattern REPLY = Pattern.compile(
            "^(?:(?:yes|yeah|yep|ok|okay|sure)[,\\s]+)?(?:please\\s+)?(?:reply|answer|respond|tell (?:him|her|them)|say|text (?:him|her|them)"
                    + "|send(?: a reply)?)\\b(?:\\s+(?:to (?:him|her|them)|back))?(?:\\s+(?:saying|that|with))?\\s*(.*)$");
    private static final Pattern AGAIN = Pattern.compile("\\b(?:again|repeat|once more|one more time)\\b");
    /** "say that again", "read it again": a repeat, although it starts like "say ...". */
    private static final Pattern AGAIN_ONLY = Pattern.compile(
            "^(?:(?:please|can you|could you)\\s+)?(?:say|read|repeat|tell me)(?: (?:it|that|them|this|those|the messages?))?"
                    + "(?: (?:again|once more|one more time))?(?: please)?$|^(?:again|repeat|once more|one more time|come again|pardon)(?: please)?$");
    /** "send a message to Priya ...": a new message for someone else, not a reply to this chat. */
    private static final Pattern OTHER_RECIPIENT = Pattern.compile(
            "^(?:(?:yes|yeah|ok|okay)\\s+)?(?:send|write)\\s+(?:a |an )?(?:whatsapp |telegram |text |sms )?(?:message|msg|text|sms|reply)s?\\s+to\\s+(.+)$");
    private static final Set<String> NO_BODY = new HashSet<>(Arrays.asList("", "it", "now", "please", "a reply", "one", "reply"));

    /** True when the reply asks to answer the chat ("reply", "tell him I'm coming"). */
    static boolean wantsReply(String reply) {
        return wantsReply(reply, null);
    }

    /**
     * @param who the person the chat is with: "tell Ravi I'm coming" counts like "tell him"
     */
    static boolean wantsReply(String reply, String who) {
        if (reply == null) return false;
        String r = forWho(reply.trim(), who);
        return !isAgainOnly(r) && !toSomeoneElse(r, who) && REPLY.matcher(r).matches();
    }

    /** What to send, from "tell him I'm coming" or "reply saying okay"; null when only "reply"/"yes" was said. */
    static String replyBody(String reply) {
        return replyBody(reply, null);
    }

    static String replyBody(String reply, String who) {
        if (reply == null) return null;
        Matcher m = REPLY.matcher(forWho(reply.trim(), who));
        if (!m.matches()) return null;
        String body = m.group(1).trim();
        return NO_BODY.contains(body) ? null : body;
    }

    static boolean wantsAgain(String reply) {
        return reply != null && AGAIN.matcher(reply).find();
    }

    /** "say that again", "read it again", "repeat": nothing else in it. */
    static boolean isAgainOnly(String reply) {
        return reply != null && AGAIN_ONLY.matcher(reply.trim()).matches() && !reply.trim().matches("^(?:say|read|tell me)$");
    }

    /** "send a message to Priya ..." while Ravi's chat is open: a new command, not a reply to Ravi. */
    static boolean toSomeoneElse(String reply, String who) {
        Matcher m = OTHER_RECIPIENT.matcher(reply.trim());
        if (!m.find()) return false;
        String target = m.group(1);
        return !target.matches("^(?:him|her|them)\\b.*") && (who == null || !startsWithName(target, who));
    }

    /** "tell Ravi I'm coming" -> "tell him I'm coming" when the chat is with Ravi (Kumar). */
    private static final Pattern TO_NAME = Pattern.compile(
            "^((?:(?:yes|yeah|yep|ok|okay|sure)[,\\s]+)?(?:please\\s+)?)(tell|text|message|reply to|answer)\\s+(.+)$");

    private static String forWho(String reply, String who) {
        if (who == null || who.trim().isEmpty()) return reply;
        Matcher o = OTHER_RECIPIENT.matcher(reply);
        if (o.matches() && startsWithName(o.group(1), who)) {
            // "send a message to Ravi saying hi" in Ravi's chat: the same as "tell him saying hi".
            reply = "tell " + o.group(1);
        }
        Matcher m = TO_NAME.matcher(reply);
        if (!m.matches()) return reply;
        String rest = m.group(3);
        String low = rest.toLowerCase(Locale.ROOT);
        String full = who.trim().toLowerCase(Locale.ROOT);
        String first = full.split("\\s+")[0];
        for (String n : new String[]{full, first}) {
            if (n.length() < 2 || !(low.equals(n) || low.startsWith(n + " "))) continue;
            String verb = m.group(2).equals("message") ? "text" : m.group(2).equals("answer") ? "reply to" : m.group(2);
            return m.group(1) + verb + " him" + rest.substring(n.length());
        }
        return reply;
    }

    private static boolean startsWithName(String target, String who) {
        String low = target.toLowerCase(Locale.ROOT);
        String full = who.trim().toLowerCase(Locale.ROOT);
        String first = full.split("\\s+")[0];
        return low.equals(full) || low.startsWith(full + " ") || first.length() > 1 && (low.equals(first) || low.startsWith(first + " "));
    }

    /** The existing messaging command that writes back: "send a whatsapp message to Ravi saying I'm coming". */
    static String sendCommand(String name, ChatScreen.App app, String body) {
        String kind;
        switch (app) {
            case WHATSAPP: kind = "a whatsapp message"; break;
            case TELEGRAM: kind = "a telegram message"; break;
            default: kind = "a message";
        }
        // Header names can carry emoji or marks ("Amma ❤️", "Ravi (office)"); the contact lookup wants plain words.
        String plain = name.replaceAll("[\\ufe0e\\ufe0f\\u200d\\x{1F3FB}-\\x{1F3FF}]", "").replaceAll("[^\\p{L}\\p{M}\\p{N}+ .'-]", " ").replaceAll("\\s+", " ").trim();
        if (plain.isEmpty()) plain = name.trim();
        return "send " + kind + " to " + plain + (body == null || body.isEmpty() ? "" : " saying " + body);
    }
}
