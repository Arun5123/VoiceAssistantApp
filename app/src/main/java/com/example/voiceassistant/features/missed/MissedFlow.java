package com.example.voiceassistant.features.missed;

import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Speaks the catch-up and offers the next step: "Shall I call Ravi back?" or "Shall I read the
 * WhatsApp messages?". Calls only after a plain yes ("yes", "call him back"). A "no" moves to the
 * other offer once ("Okay. Shall I read the WhatsApp messages?"), "no, read them" picks it at once,
 * and anything unrelated ("what's the weather right now") runs as a new command.
 */
final class MissedFlow {
    private MissedFlow() {}

    /** What the flow can do on the phone; {@link PhoneActions} in the app, a fake in tests. */
    interface Actions {
        /** Runs a Jarvis command as if the user had said it ("read my whatsapp notifications"). */
        void run(Conversation c, String command);

        /** Places the call (the user has already said yes) and ends the turn with c.launchAndEnd. */
        void call(Conversation c, String name, String number);
    }

    private static final Pattern CALL = TextMatcher.keywords("call", "ring", "dial", "phone");
    private static final Pattern READ = TextMatcher.keywords("read", "tell me", "go through", "what did they say",
            "what do they say");

    static void start(Conversation c, Report r, Actions actions) {
        Summary s = Summary.of(c, r);
        if (s.offers.isEmpty()) {
            c.reply(s.text);
            return;
        }
        offer(c, s.text + " ", s.offers, 0, actions);
    }

    private static void offer(Conversation c, String lead, List<Summary.Offer> offers, int index, Actions actions) {
        Summary.Offer o = offers.get(index);
        c.ask(lead + o.question, reply -> answer(c, reply, offers, index, actions));
    }

    private static boolean answer(Conversation c, String reply, List<Summary.Offer> offers, int index, Actions actions) {
        String r = reply == null ? "" : reply.toLowerCase(Locale.ROOT).trim();
        Summary.Offer current = offers.get(index);
        boolean read = TextMatcher.contains(r, READ), call = TextMatcher.contains(r, CALL);
        if (c.isNo(r)) {
            // "No, read them instead": the other offer, picked by name.
            Summary.Offer other = switchTo(r, offers, current, read, call);
            if (other != null) {
                act(c, other, actions);
            } else if (index + 1 < offers.size()) {
                offer(c, c.t("சரி. ", "Okay. "), offers, index + 1, actions);
            } else {
                c.say(c.t("சரி, பிறகு பார்க்கலாம்.", "Okay, I'll leave it for now."), false, null);
            }
            return true;
        }
        Summary.Offer target;
        if (read || call) {
            // "read them" / "call him back" picks that offer; "call Amma" or "read my email" is a new request.
            target = find(offers, read ? Summary.Offer.Kind.READ : Summary.Offer.Kind.CALL);
            if (target == null || !onlyAbout(r, target)) return false;
        } else if (c.isYes(r) && plainYes(r, current)) {
            target = current;
        } else {
            // Something else: runs as a new command. isYes alone isn't enough here, because "please",
            // "right" and "fine" count as yes, and "what's the weather right now" must never call Ravi.
            return false;
        }
        act(c, target, actions);
        return true;
    }

    private static void act(Conversation c, Summary.Offer target, Actions actions) {
        if (target.kind == Summary.Offer.Kind.CALL) {
            actions.call(c, target.name, target.number);
        } else {
            actions.run(c, target.command);
        }
    }

    /** "don't", "not", "stop": a refusal that mustn't be read as picking the other offer. */
    private static final Pattern NEGATION = TextMatcher.keywords("don't", "dont", "do not", "not", "never", "stop",
            "cancel", "later", "leave it", "forget it", "skip");

    /** After a no: the other offer when the user named only it ("no, just read them"), else null. */
    private static Summary.Offer switchTo(String r, List<Summary.Offer> offers, Summary.Offer current, boolean read, boolean call) {
        if (read == call || TextMatcher.contains(r, NEGATION)) return null;
        Summary.Offer.Kind wanted = read ? Summary.Offer.Kind.READ : Summary.Offer.Kind.CALL;
        if (wanted == current.kind) return null;
        Summary.Offer other = find(offers, wanted);
        return other != null && onlyAbout(r, other) ? other : null;
    }

    /**
     * A yes with nothing else in it ("yes", "okay go ahead", "sure call him"). Tamil the translator
     * couldn't turn into English is taken when it's short ("ஆமா", "சரி பண்ணு").
     */
    static boolean plainYes(String r, Summary.Offer o) {
        if (TAMIL.matcher(r).find()) return TextMatcher.wordCount(r) <= 3;
        return onlyAbout(r, o);
    }

    private static final Pattern TAMIL = Pattern.compile("[\\u0B80-\\u0BFF]");

    /** Words that don't change what's being asked for. */
    private static final Set<String> FILLER = new HashSet<>(Arrays.asList(
            // yes, as people say it
            "yes", "yeah", "yep", "yup", "ya", "yah", "ok", "okay", "sure", "please", "pls", "kindly", "go", "ahead",
            "do", "it", "that", "this", "now", "confirm", "absolutely", "definitely", "certainly", "alright", "all",
            "right", "fine", "correct", "proceed", "on", "carry", "let's", "lets", "let", "s", "why", "not", "sounds",
            "good", "perfect", "great", "thing", "for", "of", "course", "and", "just", "can", "you", "instead", "rather",
            "no", "nope", "nah", "jarvis", "thanks", "thank",
            // the actions themselves
            "read", "tell", "me", "through", "them", "those", "these", "the", "my", "messages", "message", "notifications",
            "out", "aloud", "loud", "what", "did", "they", "say", "says", "call", "ring", "dial", "phone",
            "back", "him", "her", "number", "a", "to"));

    /** True when every word is filler or names the offer itself (the person, or the app). */
    static boolean onlyAbout(String reply, Summary.Offer o) {
        Set<String> own = new HashSet<>();
        String about = o.kind == Summary.Offer.Kind.CALL ? o.name : o.command;
        for (String w : about.toLowerCase(Locale.ROOT).split(WORD_BREAK)) if (!w.isEmpty()) own.add(w);
        for (String w : reply.toLowerCase(Locale.ROOT).split(WORD_BREAK)) {
            if (w.isEmpty() || FILLER.contains(w) || own.contains(w)) continue;
            return false;
        }
        return true;
    }

    /** Letters and their marks (Tamil vowel signs are marks) make a word. */
    private static final String WORD_BREAK = "[^\\p{L}\\p{M}0-9]+";

    private static Summary.Offer find(List<Summary.Offer> offers, Summary.Offer.Kind kind) {
        for (Summary.Offer o : offers) if (o.kind == kind) return o;
        return null;
    }

}
