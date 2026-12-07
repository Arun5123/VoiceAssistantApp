package com.example.voiceassistant.features.followups;

import com.example.voiceassistant.assist.TextPolisher;
import com.example.voiceassistant.features.followups.Promise.Side;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The follow-up conversations, Android-free (tested with a scripted conversation):
 * <ul>
 *   <li>the reminder at the deadline: "Ravi promised to send the document by Friday, and nothing's
 *       come yet. Shall I send Ravi a polite reminder?" -> the draft -> "Shall I send it?" -> sent;
 *       "he sent it" closes it, "remind me tomorrow" snoozes, "forget it" drops it, "change it" rewrites;</li>
 *   <li>"what am I waiting for", "Ravi sent it", "forget that", and "remind me if Ravi doesn't ...".</li>
 * </ul>
 */
public final class FollowUpFlow {
    private FollowUpFlow() {}

    /** What the flows need from the phone. */
    public interface Actions {
        /** The book changed: store it and book the next check. */
        void save();

        /** Sends {@code text} to the person of {@code p}; {@code sent} runs on the main thread. */
        void send(Promise p, String text, Sent sent);
    }

    public interface Sent {
        /**
         * @param ok   it went (or the app is open with it, for the user to finish)
         * @param line what to tell the user, already in their language ("" for the usual words)
         */
        void result(boolean ok, String line);
    }

    private static final Pattern KEPT = TextMatcher.keywords("already", "sent it", "sent", "got it", "received", "came", "arrived",
            "has come", "he did", "she did", "they did", "paid", "called", "replied", "got back", "got the", "it's done",
            "its done", "done", "kept", "வந்துவிட்டது", "வந்துடுச்சு", "வந்தாச்சு", "அனுப்பிட்டார்", "அனுப்பிவிட்டார்", "கிடைத்தது",
            "கிடைச்சுது", "முடிந்தது", "முடிஞ்சுது");
    private static final Pattern NOT_KEPT = TextMatcher.keywords("not", "hasn't", "hasnt", "haven't", "havent", "didn't", "didnt",
            "nothing", "no", "never", "yet to", "still waiting", "இல்லை", "இன்னும்");
    private static final Pattern LATER = TextMatcher.keywords("later", "remind me", "check again", "ask again", "ask me",
            "tomorrow", "in an hour", "in a while", "next week", "wait", "give him", "give her", "give them", "till", "until",
            "evening", "morning", "tonight", "பிறகு", "அப்புறம்", "நாளை");
    private static final Pattern FORGET = TextMatcher.keywords("forget it", "forget that", "forget about it", "leave it",
            "drop it", "let it go", "doesn't matter", "does not matter", "never mind", "not needed", "no need", "cancel it",
            "stop tracking", "வேண்டாம் விடு", "விட்டுடு", "பரவாயில்லை");
    private static final Pattern CHANGE = TextMatcher.keywords("change it", "change", "different", "rewrite", "edit",
            "say something else", "write it differently", "reword", "மாற்று", "மாத்து");
    private static final Pattern SAY_INSTEAD = Pattern.compile("^(?:no,? )?(?:say|tell (?:him|her|them)|write) (.{4,})$");

    // ------------------------------------------------------------------ the reminder at the deadline

    /** Brings up each due promise in turn. */
    public static void alert(Conversation c, FollowUpBook book, List<Promise> due, LocalDateTime now, Actions a) {
        if (due.isEmpty()) return;
        step(c, book, new ArrayList<>(due), 0, "", now, a);
    }

    private static void step(Conversation c, FollowUpBook book, List<Promise> due, int i, String prefix, LocalDateTime now,
                             Actions a) {
        Promise p = due.get(i);
        book.alerted(p, now);
        a.save();
        Recent.mentioned(p, System.currentTimeMillis());
        Next next = line -> {
            a.save();
            if (i + 1 < due.size()) {
                step(c, book, due, i + 1, line + " " + c.t("இன்னொன்று: ", "Also: "), now, a);
            } else {
                c.say(line, false, null);
            }
        };
        if (p.side == Side.MINE) mine(c, book, p, prefix, now, next);
        else theirs(c, book, p, prefix, now, a, next);
    }

    private interface Next {
        void go(String line);
    }

    private static void theirs(Conversation c, FollowUpBook book, Promise p, String prefix, LocalDateTime now, Actions a, Next next) {
        String name = name(p);
        c.ask(prefix + FollowUpText.alert(p, c.tamil()), reply -> {
            if (saysKept(reply)) {
                book.done(p, now);
                next.go(c.t("சூப்பர், இதை முடிந்ததாகக் குறித்துவிட்டேன்.", "Great, I'll cross that off."));
                return true;
            }
            if (TextMatcher.contains(reply, FORGET)) {
                book.drop(p, now);
                next.go(c.t("சரி, இதை விட்டுவிடுகிறேன்.", "Okay, I'll let that one go."));
                return true;
            }
            LocalDateTime when = laterTime(reply, now);
            if (when != null) {
                book.snooze(p, when);
                next.go(c.t("சரி, " + whenWords(when, now, true) + " மீண்டும் பார்க்கிறேன்.",
                        "Okay, I'll check again " + whenWords(when, now, false) + "."));
                return true;
            }
            if (c.isYes(reply)) {
                offer(c, book, p, FollowUpText.draft(p), now, a, next);
                return true;
            }
            if (c.isNo(reply)) {
                boolean again = book.later(p, now);
                next.go(again ? c.t("சரி, மெசேஜ் அனுப்பவில்லை. நாளை மாலை மீண்டும் பார்க்கிறேன்.",
                        "Okay, no message. I'll check once more tomorrow evening.")
                        : c.t("சரி, இதை இனி நினைவூட்ட மாட்டேன்.", "Okay, I'll stop reminding you about " + name + "."));
                return true;
            }
            return false;
        });
    }

    /** "Here's what I'll send Ravi: '...'. Shall I send it?" */
    private static void offer(Conversation c, FollowUpBook book, Promise p, String text, LocalDateTime now, Actions a, Next next) {
        String name = name(p);
        c.ask(c.t(name + "க்கு இதை அனுப்புகிறேன்: \"" + text + "\". அனுப்பவா?",
                "Here's what I'll send " + name + ": \"" + text + "\" Shall I send it?"), reply -> {
            String r = reply.trim().toLowerCase(Locale.ROOT);
            if (SAY_INSTEAD.matcher(r).matches()) {
                String own = c.original() != null && !c.original().trim().isEmpty() ? c.original() : reply;
                offer(c, book, p, TextPolisher.tidy(stripLead(own)), now, a, next);
                return true;
            }
            if (TextMatcher.contains(reply, CHANGE)) {
                c.ask(c.t("என்ன அனுப்பவேண்டும்?", "What should it say?"), words -> {
                    if (words.trim().isEmpty()) return false;
                    offer(c, book, p, TextPolisher.tidy(c.original() != null && !c.original().trim().isEmpty() ? c.original() : words),
                            now, a, next);
                    return true;
                });
                return true;
            }
            if (c.isYes(reply)) {
                c.progress(c.t("அனுப்புகிறேன்...", "Sending it..."), null);
                a.send(p, text, (ok, line) -> {
                    if (ok) book.nudged(p, now);
                    else book.later(p, now);
                    String said = !line.isEmpty() ? line : ok
                            ? c.t("அனுப்பிவிட்டேன். நாளை மீண்டும் பார்க்கிறேன்.", "Sent. I'll keep an eye out and check again tomorrow.")
                            : c.t("மன்னிக்கவும், அனுப்ப முடியவில்லை.", "Sorry, I couldn't send it.");
                    next.go(said);
                });
                return true;
            }
            if (c.isNo(reply)) {
                book.later(p, now);
                next.go(c.t("சரி, அனுப்பவில்லை.", "Okay, I won't send it."));
                return true;
            }
            return false;
        });
    }

    /** "say I need it by tonight" -> "I need it by tonight". */
    private static String stripLead(String original) {
        return original.trim().replaceFirst("(?i)^(?:no,? )?(?:say|tell (?:him|her|them)|write)\\s+(?:that\\s+)?", "");
    }

    private static void mine(Conversation c, FollowUpBook book, Promise p, String prefix, LocalDateTime now, Next next) {
        c.ask(prefix + FollowUpText.alert(p, c.tamil()), reply -> {
            if (TextMatcher.contains(reply, FORGET)) {
                book.drop(p, now);
                next.go(c.t("சரி, இதை விட்டுவிடுகிறேன்.", "Okay, I'll drop it."));
                return true;
            }
            LocalDateTime when = laterTime(reply, now);
            if (when != null && !saysKept(reply)) {
                book.snooze(p, when);
                next.go(c.t("சரி, " + whenWords(when, now, true) + " நினைவூட்டுகிறேன்.",
                        "Okay, I'll remind you " + whenWords(when, now, false) + "."));
                return true;
            }
            if (saysKept(reply) || (c.isYes(reply) && !TextMatcher.contains(reply, NOT_KEPT))) {
                book.done(p, now);
                next.go(c.t("அருமை!", "Nice, that's one promise kept."));
                return true;
            }
            if (c.isNo(reply) || TextMatcher.contains(reply, NOT_KEPT)) {
                LocalDateTime at = FollowUpBook.awake(now.plusHours(2));
                book.snooze(p, at);
                next.go(c.t("சரி, " + whenWords(at, now, true) + " மீண்டும் நினைவூட்டுகிறேன்.",
                        "Okay, I'll remind you again " + whenWords(at, now, false) + "."));
                return true;
            }
            return false;
        });
    }

    // ------------------------------------------------------------------ voice commands

    /** "Remind me if Ravi doesn't send the document by Friday" and "I promised Ravi I'd call him tomorrow". */
    public static void watch(Conversation c, FollowUpBook book, VoiceCommand.Parsed v, LocalDateTime now, Actions a) {
        Promise p = book.addSpoken(v, now);
        a.save();
        Recent.mentioned(p, System.currentTimeMillis());
        String name = name(p);
        String when = FollowUpText.due(p, c.tamil());
        if (p.side == Side.MINE) {
            c.reply(c.t("சரி, " + when + " முடிந்ததா என்று கேட்கிறேன்.",
                    "Got it. I'll check with you " + strip(when) + " whether you've " + past(p.what) + "."));
            return;
        }
        c.reply(c.t("சரி, கவனித்துக்கொள்கிறேன். " + name + " " + when + " செய்யவில்லை என்றால் சொல்கிறேன்.",
                "Okay, I'll keep an eye out. If " + name + " hasn't " + past(p.what) + " " + when + ", I'll let you know."));
    }

    /** "What am I waiting for" / "what did I promise" / "what did Ravi promise". */
    public static void list(Conversation c, FollowUpBook book, VoiceCommand.Parsed v) {
        List<Promise> open = v.who.isEmpty() ? book.open(v.side) : book.openWith(v.who);
        if (!v.who.isEmpty() && open.isEmpty()) {
            c.reply(c.t(VoiceCommand.capitalize(v.who) + " எதுவும் வாக்குக் கொடுத்ததாக என்னிடம் இல்லை.",
                    "I don't have anything pending with " + VoiceCommand.capitalize(v.who) + "."));
            return;
        }
        if (open.size() == 1) Recent.mentioned(open.get(0), System.currentTimeMillis());
        c.reply(FollowUpText.list(open, v.side, c.tamil()));
    }

    /** "Ravi sent it", "I called Amma". */
    public static void done(Conversation c, FollowUpBook book, VoiceCommand.Parsed v, LocalDateTime now, Actions a) {
        List<Promise> theirs = new ArrayList<>();
        for (Promise p : book.openWith(v.who)) if (v.side == null || p.side == v.side) theirs.add(p);
        if (theirs.isEmpty()) {
            c.reply(c.t("அதைப் பற்றி என்னிடம் எதுவும் இல்லை.", "I wasn't tracking anything with " + VoiceCommand.capitalize(v.who) + "."));
            return;
        }
        for (Promise p : theirs) book.done(p, now);
        a.save();
        Promise p = theirs.get(0);
        c.reply(p.side == Side.MINE ? c.t("அருமை, குறித்துக்கொண்டேன்.", "Nice, I've ticked that off.")
                : c.t("நல்லது, " + name(p) + " விஷயத்தை முடிந்ததாகக் குறித்தேன்.",
                "Good, I've crossed off " + name(p) + "'s " + (theirs.size() == 1 ? shortThing(p) : "promises") + "."));
    }

    /** "Forget that" (the one just talked about) or "forget the Ravi one". */
    public static void forget(Conversation c, FollowUpBook book, VoiceCommand.Parsed v, LocalDateTime now, Actions a) {
        List<Promise> hit = new ArrayList<>();
        if (v.who.isEmpty()) {
            Promise p = book.byId(Recent.lastId(System.currentTimeMillis()));
            if (p != null && p.open()) hit.add(p);
        } else {
            hit.addAll(book.openWith(v.who));
        }
        if (hit.isEmpty()) {
            c.reply(c.t("எதை மறக்க வேண்டும் என்று தெரியவில்லை.", "I'm not sure which follow-up you mean."));
            return;
        }
        if (hit.size() > 1) {
            c.ask(c.t(name(hit.get(0)) + " விஷயத்தில் " + hit.size() + " உள்ளன. எல்லாவற்றையும் மறக்கவா?",
                    "There are " + hit.size() + " with " + name(hit.get(0)) + ". Forget all of them?"), reply -> {
                if (c.isYes(reply)) {
                    for (Promise p : hit) book.drop(p, now);
                    a.save();
                    c.reply(c.t("சரி, மறந்துவிட்டேன்.", "Okay, forgotten."));
                    return true;
                }
                if (c.isNo(reply)) {
                    c.reply(c.t("சரி, வைத்திருக்கிறேன்.", "Okay, I'll keep them."));
                    return true;
                }
                return false;
            });
            return;
        }
        Promise p = hit.get(0);
        book.drop(p, now);
        a.save();
        Recent.mentioned(null, 0);
        c.reply(c.t("சரி, " + name(p) + " விஷயத்தை மறந்துவிட்டேன்.", "Okay, I've forgotten about " + name(p) + "'s " + shortThing(p) + "."));
    }

    // ------------------------------------------------------------------ helpers

    static boolean saysKept(String reply) {
        return TextMatcher.contains(reply, KEPT) && !TextMatcher.contains(reply, NOT_KEPT);
    }

    /** The time in "remind me tomorrow" / "give him till Monday" / "later", or null when it isn't a snooze. */
    static LocalDateTime laterTime(String reply, LocalDateTime now) {
        if (!TextMatcher.contains(reply, LATER)) return null;
        Due d = DueParser.parse(reply, now);
        LocalDateTime at = d == null || d.vague ? now.plusHours(3) : d.at;
        if (!at.isAfter(now)) at = now.plusHours(3);
        return FollowUpBook.awake(at.withSecond(0).withNano(0));
    }

    static String whenWords(LocalDateTime at, LocalDateTime now, boolean tamil) {
        String clock = FollowUpText.clock(at, tamil);
        if (at.toLocalDate().equals(now.toLocalDate())) return tamil ? "இன்று " + clock + "க்கு" : "at " + clock;
        if (at.toLocalDate().equals(now.toLocalDate().plusDays(1))) return tamil ? "நாளை " + clock + "க்கு" : "tomorrow at " + clock;
        String day = at.getDayOfWeek().getDisplayName(java.time.format.TextStyle.FULL, Locale.ENGLISH);
        return tamil ? at.getDayOfMonth() + "ஆம் தேதி " + clock + "க்கு" : "on " + day + " at " + clock;
    }

    /** "send the document" -> "sent the document"; "call you" -> "called you". */
    static String past(String what) {
        String[] w = what.split(" ", 2);
        String rest = w.length > 1 ? " " + w[1] : "";
        String v = w[0];
        switch (v) {
            case "send": return "sent" + rest;
            case "pay": return "paid" + rest;
            case "get": return "got" + rest;
            case "let": return "let" + rest;
            case "give": return "given" + rest;
            case "bring": return "brought" + rest;
            case "make": return "made" + rest;
            case "do": return "done" + rest;
            case "tell": return "told" + rest;
            case "ring": return "rung" + rest;
            case "come": return "come" + rest;
            case "drop": return "dropped" + rest;
            case "ping": return "pinged" + rest;
            case "submit": return "submitted" + rest;
            case "transfer": return "transferred" + rest;
            default:
                if (v.endsWith("e")) return v + "d" + rest;
                if (v.endsWith("y") && !v.matches(".*[aeiou]y")) return v.substring(0, v.length() - 1) + "ied" + rest;
                return v + "ed" + rest;
        }
    }

    /** "today" -> "today"; "by Friday" -> "on Friday"; "by tomorrow 5 PM" -> "tomorrow 5 PM". */
    private static String strip(String when) {
        if (when.startsWith("by tomorrow")) return when.substring(3);
        if (when.matches("by [A-Z][a-z]+day")) return "on " + when.substring(3);
        if (when.startsWith("by the ")) return "on the " + when.substring(7);
        if (when.startsWith("by ")) return "at " + when.substring(3);
        return when;
    }

    private static String shortThing(Promise p) {
        if (!p.thing.isEmpty()) return p.thing.replaceAll("^(the|their|your) ", "");
        switch (p.kind) {
            case CALL: return "call";
            case PAY: return "payment";
            case REPLY: return "reply";
            default: return "promise";
        }
    }

    static String name(Promise p) {
        return p.firstName().isEmpty() ? p.who : p.firstName();
    }
}
