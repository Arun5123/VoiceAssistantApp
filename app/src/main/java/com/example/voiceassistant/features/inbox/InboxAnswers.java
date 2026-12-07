package com.example.voiceassistant.features.inbox;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The answers inside the walk: a reply number ("two", "the first one"), the user's own words ("say
 * I'll call you tonight"), "skip" / "next", "read it again", "change it", "stop", "list them".
 */
final class InboxAnswers {
    private InboxAnswers() {}

    private static final Pattern STOP = Pattern.compile(
            "^(?:(?:ok|okay|no|nope|please|just|that's|thats|alright)\\s+)*(?:stop(?: it| now| here| there| reading)?|enough|that's enough"
                    + "|that's all|that is all|that's it|cancel(?: it| all)?|quit|exit|finish|end it|i'm done|im done|no more|leave the rest"
                    + "|forget it|never mind|nevermind|we're done|done for now)(?:\\s+(?:please|for now|thanks|thank you|jarvis))*$"
                    + "|போதும்|நிறுத்து");
    private static final Pattern SKIP = Pattern.compile(
            "^(?:(?:ok|okay|no|nope|just|please|then|alright)\\s+)*(?:skip(?: it| this| that| him| her| them| this one| this chat)?"
                    + "|next(?: one| chat| person| email| please)?|go to the next(?: one| chat)?|move on|later|not now|maybe later"
                    + "|ignore(?: it| this| him| her)?|leave it|pass|no reply|don't reply|dont reply|no need)(?:\\s+(?:please|for now|then|thanks))*$"
                    + "|அடுத்து|அடுத்தது|ஸ்கிப்|தவிர்");
    private static final Pattern AGAIN = Pattern.compile(
            "^(?:(?:say|read|repeat|tell me)(?: (?:it|that|them|those|the options|the replies|the message|the messages))?(?: again| once more)?"
                    + "|read it again|again|repeat|come again|pardon|once more|what did (?:he|she|they) say|what were the options)(?: please)?$"
                    + "|மீண்டும்|திரும்ப");
    private static final Pattern CHANGE = Pattern.compile(
            "^(?:(?:no|ok|okay|actually|please)\\s+)*(?:change(?: it| that| this| the (?:message|reply|text))?|edit(?: it| that)?|something else"
                    + "|different(?: ones?)?|another one|other options|more options|none of them|none of these|neither|not these|not those"
                    + "|i don't like (?:them|it|these)|let me say(?: it)?|i'll say(?: it)?(?: myself)?|my own(?: words| reply)?|write my own)"
                    + "(?:\\s+(?:please|then))*$|மாற்று");
    private static final Pattern PROMOS_YES = Pattern.compile(
            "^(?:(?:ok|okay|yes|yeah|sure|go ahead|please)\\s+)*(?:list(?: them| those)?|read(?: them| those)?|tell me|who are they"
                    + "|which ones|go ahead)(?:\\s+(?:please|quickly|out))*$|பட்டியல்|சொல்லு");
    private static final Pattern START = Pattern.compile(
            "^(?:(?:ok|okay|yes|yeah|yep|sure|please|alright)\\s+)*(?:start|go ahead|let's go|lets go|go on|begin|let's start|lets start"
                    + "|do it|go through them|one by one|reply|suggest(?: replies)?|help me reply)(?:\\s+(?:please|then|now))*$");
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

    static boolean isStop(String reply) {
        String r = lower(reply);
        return STOP.matcher(r).matches() || words(r) <= 3 && STOP.matcher(r).find();
    }

    static boolean isSkip(String reply) {
        String r = lower(reply);
        return SKIP.matcher(r).matches() || words(r) <= 3 && SKIP.matcher(r).find();
    }

    static boolean isAgain(String reply) {
        String r = lower(reply);
        return AGAIN.matcher(r).matches() || words(r) <= 3 && AGAIN.matcher(r).find();
    }

    static boolean isChange(String reply) {
        String r = lower(reply);
        return CHANGE.matcher(r).matches() || words(r) <= 3 && CHANGE.matcher(r).find();
    }

    static boolean wantsPromoList(String reply) {
        return PROMOS_YES.matcher(lower(reply)).matches();
    }

    static boolean wantsStart(String reply) {
        return START.matcher(lower(reply)).matches();
    }

    /** The 0-based reply picked, or -1. */
    static int pick(String reply, int count) {
        String r = lower(reply);
        Matcher m = PICK.matcher(r);
        if (m.matches()) {
            switch (m.group(1)) {
                case "one": case "1": case "first": case "1st": return 0;
                case "two": case "2": case "second": case "2nd": return count > 1 ? 1 : -1;
                case "three": case "3": case "third": case "3rd": return count > 2 ? 2 : -1;
                default: return count - 1;
            }
        }
        if (words(r) <= 3) {
            for (int i = 0; i < TAMIL_PICK.length && i < count; i++) if (TAMIL_PICK[i].matcher(r).find()) return i;
        }
        return -1;
    }

    /** The text in "say I'm coming", "tell Ravi I'll call later" (as spoken), or null. */
    static String dictated(String spoken, String chatName) {
        if (spoken == null) return null;
        String s = spoken.trim();
        if (chatName != null && !chatName.trim().isEmpty()) {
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
                + "|that again|them again|the options|the replies|(?:it |that |this )?(?:to |back to )?(?:him|her|them)?(?: now| please| then)*)")) {
            return null;
        }
        if (body.matches("(?i)(?:(?:it|that|this)\\s+)?(?:back\\s+)?to\\s+\\S+(?:\\s+(?:now|please))?")
                && !body.matches("(?i).*\\b(?:i|i'm|you|we|will|can|come|coming)\\b.*")) return null;
        return body;
    }

    private static String lower(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[.!,]", "").trim();
    }

    private static int words(String s) {
        String t = s == null ? "" : s.trim();
        return t.isEmpty() ? 0 : t.split("\\s+").length;
    }
}
