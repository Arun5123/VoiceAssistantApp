package com.example.voiceassistant.features.whatsapp;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What the user can say. The request: "analyse / summarise / sort / group / organise / go through my
 * WhatsApp messages", "what's on WhatsApp", "any important WhatsApp messages", "any WhatsApp
 * messages", "who messaged me on WhatsApp", "WhatsApp summary", each also for WhatsApp Business.
 * "Read my WhatsApp notifications", "any new messages on WhatsApp", "read my WhatsApp chat with Ravi"
 * and "send a WhatsApp message to Ravi" stay with the notification reader, chat reader and messaging.
 * Then the answers inside the conversation: a reply number, "skip", "stop", "read the promotions".
 */
final class WhatsAppCommand {
    private WhatsAppCommand() {}

    /** Which WhatsApp the user asked about. */
    enum Apps { ALL, BUSINESS }

    private static final String APP = "whatsapp(?: business)?";
    private static final String MSGS = "(?:messages?|msgs|chats?|texts?|inbox)";
    private static final String MY = "(?:(?:all )?(?:of )?(?:my|the|our) )?";
    private static final String FRESH = "(?:(?:unread|new|latest|recent|pending|today's|todays|all) )*";
    private static final String WHEN = "(?: (?:today|now|right now|for me|please|this morning|tonight|so far))?";

    /** Verbs that only mean analysis; with these even "notifications" is ours. */
    private static final String ANALYSE = "(?:analy[sz]e|summari[sz]e|sort(?: out)?|group|organi[sz]e|categori[sz]e|classify|triage"
            + "|sum up|prioriti[sz]e|give me (?:a |the )?(?:quick |short )?(?:summary|rundown|overview|digest|breakdown) of"
            + "|make (?:a |me a )?summary of)";
    /** Verbs that read like "look at": messages and chats only, "notifications" stay with the reader. */
    private static final String LOOK = "(?:go through|run through|look through|look at|check|review|scan|catch me up on"
            + "|catch up on|brief me on|update me on|tell me about my)";
    private static final Pattern[] ASK = {
            Pattern.compile("^" + ANALYSE + " " + MY + FRESH + "(?:" + APP + "(?: " + MSGS + "| notifications?)?|(?:" + MSGS
                    + "|notifications?) (?:on|in|from) (?:my )?" + APP + ")" + WHEN + "$"),
            Pattern.compile("^" + LOOK + " " + MY + FRESH + "(?:" + APP + "(?: " + MSGS + ")?|" + MSGS + " (?:on|in|from) (?:my )?"
                    + APP + ")" + WHEN + "$"),
            // "what's on WhatsApp", "anything important on WhatsApp", "what's new on WhatsApp"
            Pattern.compile("^(?:so )?(?:what's|whats|what is|what all is|what's new|whats new|what is new|anything|anything new"
                    + "|is there anything|is there anything new|anything important|is there anything important|what's happening"
                    + "|whats happening|what's going on|whats going on|what's up|whats up)(?: new| important| interesting| urgent)?"
                    + " (?:on (?:my )?" + APP + "|in my " + APP + ")" + WHEN + "$"),
            // "any important WhatsApp messages", "do I have any urgent messages on WhatsApp"
            Pattern.compile("^(?:(?:do i have|have i got|did i get|did i receive|are there|is there|got) )?(?:any(?:thing)? |some )?"
                    + "(?:important|urgent|priority)(?: unread| new)? (?:" + APP + " " + MSGS + "|" + MSGS + " (?:on|in|from) (?:my )?"
                    + APP + ")" + WHEN + "$"),
            // "any WhatsApp messages", "do I have any new WhatsApp messages", "WhatsApp messages" (a bare
            // "WhatsApp message" is how sending one starts, so the singular needs "any")
            Pattern.compile("^(?:(?:do i have|have i got|did i get|did i receive|have i received|are there|is there|got"
                    + "|check if i have|check if there are) )?(?:(?:any |some )?(?:(?:new|unread|more) )?" + APP + " (?:messages|msgs|texts|chats)"
                    + "|any (?:(?:new|unread) )?" + APP + " (?:message|msg|text|chat))" + WHEN + "$"),
            // "who messaged me on WhatsApp", "who all texted me on WhatsApp today"
            Pattern.compile("^who(?: all|'s|s| has| have| else)?(?: all)?(?: been)? (?:messaged|messaging|texted|texting|pinged|pinging"
                    + "|wrote|written|sent|contacted|messages|texts|replied)(?: to)?(?: me)?(?: a message| messages| anything)?"
                    + " (?:on|in|via|through|over) (?:my )?" + APP + WHEN + "$"),
            Pattern.compile("^who(?: all)?(?: has| have)? sent me (?:a |any )?" + APP + " (?:messages?|msgs|texts?)" + WHEN + "$"),
            // "WhatsApp summary", "give me a summary of my WhatsApp messages"
            Pattern.compile("^(?:give me |read me |tell me |get me |i want |i'd like |show me )?(?:a |my |the |today's )?(?:quick |short "
                    + "|brief )?" + APP + " (?:summary|digest|roundup|round up|rundown|highlights|overview|update|briefing|report)$"),
            Pattern.compile("^(?:give me |read me |tell me |get me )?(?:a |the )?(?:quick |short |brief )?(?:summary|digest|rundown"
                    + "|overview|roundup|breakdown) of (?:my |the )?" + FRESH + APP + "(?: " + MSGS + "| notifications)?" + WHEN + "$"),
    };
    /** The notification reader's own phrases ("any new messages", "read my notifications"). */
    private static final Pattern NOTIFICATION_READ = Pattern.compile(
            "\\b(?:notifications?|any messages|new messages|read my messages|unread messages|what messages)\\b");
    private static final Pattern STRONG = Pattern.compile(
            "\\b(?:analy[sz]e|summari[sz]e|sort|group|organi[sz]e|categori[sz]e|classify|triage|sum up|prioriti[sz]e|summary"
                    + "|digest|rundown|overview|breakdown|important|urgent|priority)\\b");
    private static final Pattern TAMIL_APP = Pattern.compile("வாட்ஸ்\\s?அப்|வாட்சப்|வாட்சாப்|வாட்ஸப்");
    private static final Pattern TAMIL_ASK = Pattern.compile(
            "சுருக்க|பகுப்பாய்|வகைப்படுத்த|வகைப்படுத்து|ஒழுங்குபடுத்த|முக்கிய|யார் யார்|யாரெல்லாம்|யார் மெசேஜ்|யார் செய்தி|என்ன இருக்கு|என்ன வந்திருக்கு");

    /** Whether the (English, lower-case, punctuation-free) command asks for the WhatsApp round-up. */
    static boolean matches(String command) {
        if (command == null) return false;
        if (TAMIL_APP.matcher(command).find()) return TAMIL_ASK.matcher(command).find();
        String s = normalize(command);
        if (!s.contains("whatsapp")) return false;
        if (NOTIFICATION_READ.matcher(s).find() && !STRONG.matcher(s).find()) return false;
        for (Pattern p : ASK) if (p.matcher(s).matches()) return true;
        return false;
    }

    /** WhatsApp Business only when the user said so; otherwise both WhatsApps. */
    static Apps apps(String command) {
        String s = command == null ? "" : normalize(command);
        return s.contains("whatsapp business") || command != null && command.contains("பிசினஸ்") ? Apps.BUSINESS : Apps.ALL;
    }

    /** Lower case, the app's name in one spelling ("whats app" -> "whatsapp"), single spaces. */
    static String normalize(String command) {
        return (" " + command.toLowerCase(Locale.ROOT).replaceAll("[?!,]", " ") + " ")
                .replaceAll("\\b(?:whats app|wats ?app|whatsap|whatsapps)\\b", "whatsapp")
                .replaceAll("\\bwhatsapp (?:biz|for business)\\b", "whatsapp business")
                .replaceAll("\\s+", " ").trim();
    }

    // ------------------------------------------------------------------ answers inside the conversation

    private static final Pattern STOP = Pattern.compile(
            "^(?:(?:ok|okay|no|nope|please|just|that's|thats|alright)\\s+)*(?:stop(?: it| now| reading| here| there)?|enough"
                    + "|that's enough|that's all|that is all|that's it|cancel(?: it)?|quit|exit|finish|end it|i'm done|im done|no more"
                    + "|leave the rest|forget it|never mind|nevermind)(?:\\s+(?:please|for now|thanks|thank you|jarvis))*$"
                    + "|போதும்|நிறுத்து");
    private static final Pattern SKIP = Pattern.compile(
            "^(?:(?:ok|okay|no|nope|just|please|then|alright)\\s+)*(?:skip(?: it| this| that| him| her| them| this one| this chat)?"
                    + "|next(?: one| chat| person| please)?|go to the next(?: one| chat)?|skip to the next(?: one| chat)?|move on"
                    + "|later|not now|maybe later|ignore(?: it| this| him| her)?|leave it|pass|no reply|don't reply|dont reply|no need)"
                    + "(?:\\s+(?:please|for now|then|thanks))*$"
                    + "|அடுத்து|அடுத்தது|ஸ்கிப்|தவிர்|பிறகு|அப்புறம்");
    private static final Pattern PROMOS = Pattern.compile(
            "^(?:(?:ok|okay|yes|now|and|then|please|can you|could you|first)\\s+)*(?:(?:read|list|tell me|what are|what're|which are"
                    + "|go through|show|play|hear|say)\\s+)?(?:me\\s+)?(?:out\\s+)?(?:all\\s+)?(?:the\\s+|those\\s+|my\\s+)?"
                    + "(?:promotions?|promotional(?: ones| messages)?|promos?|ads|adverts|advertisements|offers|spam|marketing(?: messages)?)"
                    + "(?:\\s+(?:ones|messages|too|also|please|first|now|then))*$");
    private static final Pattern TAMIL_PROMOS = Pattern.compile("விளம்பர");
    private static final Pattern AGAIN = Pattern.compile(
            "^(?:(?:say|read|repeat|tell me)(?: (?:it|that|them|those|the options|the replies|the suggestions))?(?: again| once more)?"
                    + "|again|repeat|come again|pardon|once more|what were they|what were the options|what are the options)(?: please)?$"
                    + "|மீண்டும்|திரும்ப");
    private static final Pattern READ_CHAT = Pattern.compile(
            "^(?:(?:ok|okay|yes|first)\\s+)?(?:read(?: out)?(?: me)?(?: (?:it|them|all|everything|the messages|all the messages|his messages"
                    + "|her messages|their messages|the chat|the whole chat|what (?:he|she|they) (?:said|wrote|sent)))?"
                    + "|what did (?:he|she|they) (?:say|write|send)|what (?:he|she|they) said|tell me what (?:he|she|they) said"
                    + "|read (?:it|them) (?:again|out))(?: please)?$");
    private static final Pattern OPEN = Pattern.compile("^(?:(?:ok|okay|yes)\\s+)?(?:open|show)(?: (?:it|the chat|the conversation"
            + "|it in whatsapp|whatsapp))?(?: please)?$|திற");
    private static final Pattern WANT_REPLY = Pattern.compile(
            "\\b(?:suggest|suggestions?|reply|replies|respond|answer|ideas?|options?)\\b|பதில்|ரிப்ளை");
    private static final Pattern NONE = Pattern.compile(
            "^(?:no|nope|none|none of them|none of these|neither|not these|not those|something else|another one|different"
                    + "|different ones|i don't like them|dont like them|i'll say my own|my own|my own reply)(?: (?:please|thanks))?$");
    /** "say I'm coming", "reply saying okay", "tell him I'll call", "change it to see you soon". */
    private static final Pattern DICTATED = Pattern.compile(
            "(?i)^(?:(?:yes|yeah|ok|okay|no|nope|actually|instead|then)[,\\s]+)*(?:please\\s+)?(?:(?:just\\s+)?(?:reply|answer|respond"
                    + "|say|write|send|text|tell(?!\\s+me\\b)|message|change it to|change that to|make it|instead say)\\b)"
                    + "(?:\\s+(?:back|him|her|them|to him|to her|to them|it|this))*(?:\\s+(?:a|the)\\s+(?:message|reply|text))?"
                    + "(?:\\s+(?:saying|that|with|as))?[,:\\s]+(.+)$");
    private static final Pattern PICK = Pattern.compile(
            "^(?:(?:send|choose|pick|use|take|go with|select|i'll take|i'll go with|let's go with|lets go with)\\s+)?"
                    + "(?:(?:the|number|option|reply|choice|no)\\s+)*(one|two|three|1|2|3|first|second|third|1st|2nd|3rd|last)"
                    + "(?:\\s+(?:one|option|reply|please|it is|is fine|is good|is perfect|sounds good))*$");
    private static final Pattern[] TAMIL_PICK = {
            Pattern.compile("ஒன்று|ஒண்ணு|முதல்"), Pattern.compile("இரண்டு|ரெண்டு"), Pattern.compile("மூன்று|மூணு")};

    /**
     * Doubt or a change request inside an answer that also sounds like a yes ("okay but make it
     * shorter", "please change it", "is that right"): never enough to send.
     */
    private static final Pattern HESITATE = Pattern.compile(
            "\\b(?:but|change|edit|wait|hold on|hang on|not|instead|different|shorter|longer|rephrase|reword|modify|actually"
                    + "|another|wrong|mistake|fix|add|remove|maybe|hmm+|umm*|what|why|which|how|is it|is that|are you sure)\\b"
                    + "|n't\\b|\\?|ஆனால்|மாற்று|மாத்து|இல்லை|வேற|காத்திரு");
    /** "change it", "make it shorter", "edit that": the user wants other words, not these. */
    private static final Pattern CHANGE = Pattern.compile(
            "\\b(?:change|edit|rephrase|reword|modify|different|shorter|longer|fix|rewrite)\\b|மாற்று|மாத்து");

    /**
     * Whether a yes to "Shall I send it?" is clear enough to send: short, with no "but", no change
     * request and no question in it. The caller has already checked it is a yes.
     */
    static boolean isClearYes(String reply) {
        String r = lower(reply);
        return !r.isEmpty() && words(r) <= 8 && !HESITATE.matcher(r).find();
    }

    /** "change it", "make it shorter": other words wanted (but not dictated yet). */
    static boolean wantsChange(String reply) {
        String r = lower(reply);
        return words(r) <= 8 && CHANGE.matcher(r).find();
    }

    static boolean isStop(String reply) {
        String r = lower(reply).replaceAll("[.]", "");
        return STOP.matcher(r).matches() || words(r) <= 3 && STOP.matcher(r).find();
    }

    static boolean isSkip(String reply) {
        String r = lower(reply).replaceAll("[.]", "");
        return SKIP.matcher(r).matches() || words(r) <= 3 && SKIP.matcher(r).find();
    }

    /** "read the promotions", "what are the promotional ones", "promotions": anywhere in the conversation. */
    static boolean wantsPromotions(String reply) {
        String r = lower(reply);
        return PROMOS.matcher(r).matches() || TAMIL_PROMOS.matcher(r).find() && words(r) <= 5;
    }

    static boolean wantsAgain(String reply) {
        String r = lower(reply).replaceAll("[.]", "");
        return AGAIN.matcher(r).matches() || words(r) <= 3 && AGAIN.matcher(r).find();
    }

    /** "read it", "what did he say": the whole chat before deciding. */
    static boolean wantsChat(String reply) {
        return READ_CHAT.matcher(lower(reply)).matches();
    }

    static boolean wantsOpen(String reply) {
        return words(reply) <= 6 && OPEN.matcher(lower(reply)).find();
    }

    /** "suggest one", "give me some replies", "reply": yes to "Shall I suggest a reply?". */
    static boolean wantsSuggestions(String reply) {
        return words(reply) <= 6 && WANT_REPLY.matcher(lower(reply)).find();
    }

    /** "none of them", "something else": the user wants to say their own reply. */
    static boolean rejectsAll(String reply) {
        return NONE.matcher(lower(reply)).matches();
    }

    /**
     * The 0-based option the user picked ("two", "the second one", "send number 1", "last"), or
     * -1 when the answer isn't a pick. {@code count} options were offered.
     */
    static int pick(String reply, int count) {
        String r = lower(reply).replaceAll("[.]", "").trim();
        if (r.matches("no one|no-one")) return -1; // "none", not "number one"
        Matcher m = PICK.matcher(r);
        if (m.matches()) {
            switch (m.group(1)) {
                case "one": case "1": case "first": case "1st": return 0;
                case "two": case "2": case "second": case "2nd": return 1;
                case "three": case "3": case "third": case "3rd": return 2;
                default: return count - 1; // "last"
            }
        }
        if (words(r) <= 3) {
            for (int i = 0; i < TAMIL_PICK.length; i++) if (TAMIL_PICK[i].matcher(r).find()) return i;
        }
        return -1;
    }

    /**
     * The reply text in "say I'm coming", "tell him I'll call later", "reply saying okay" (as spoken,
     * so its capitals stay), or null when the answer doesn't dictate one.
     */
    static String dictated(String spoken, String chatName) {
        if (spoken == null) return null;
        String s = spoken.trim();
        // "tell Ravi I'm coming" in Ravi's chat is the same as "tell him I'm coming".
        if (chatName != null && !chatName.isEmpty()) {
            String first = chatName.trim().split("\\s+")[0];
            if (first.length() > 1) {
                s = s.replaceFirst("(?i)^((?:(?:yes|ok|okay)[,\\s]+)?(?:tell|text|message|reply to|answer))\\s+(?:"
                        + Pattern.quote(chatName.trim()) + "|" + Pattern.quote(first) + ")\\b", "$1 him");
            }
        }
        Matcher m = DICTATED.matcher(s);
        if (!m.matches()) return null;
        String body = m.group(1).trim();
        if (body.isEmpty() || body.matches("(?i)(?:a reply|one|something|it|reply|now|please|back|again|once more|it again"
                + "|that again|them again|the options|the replies"
                + "|(?:it |that |this )?(?:to |back to )?(?:him|her|them)?(?: now| please| then)*)")) return null;
        // "send it to him", "yes send it to Ravi": a yes, not a new text.
        if (body.matches("(?i)(?:(?:it|that|this)\\s+)?(?:back\\s+)?to\\s+\\S+(?:\\s+(?:now|please))?")
                && !body.matches("(?i).*\\b(?:i|i'm|you|we|will|can|come|coming)\\b.*")) return null;
        return body;
    }

    private static String lower(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).trim();
    }

    private static int words(String s) {
        String t = s == null ? "" : s.trim();
        return t.isEmpty() ? 0 : t.split("\\s+").length;
    }
}
