package com.example.voiceassistant.features.readaloud;

import android.content.Context;

import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.ai.LocalAi;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.utils.Conversation;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Reading one message or email aloud: short ones at once; long ones (over 60 words) with "It's
 * long — shall I summarise it or read it all?". Reading goes in natural chunks, a few at a time
 * with "Shall I go on?"; the summary is extractive ({@link Summariser}), or from the on-device
 * model when it is installed.
 */
final class ReadAloudFlow {
    private ReadAloudFlow() {}

    static final int LONG_WORDS = 60;
    /** Chunks spoken before asking "Shall I go on?". */
    static final int CHUNKS_PER_PART = 3;

    private static final Pattern WANTS_SUMMARY = Pattern.compile("\\b(?:summar\\w*|gist|short|brief|briefly|main points|quick|quickly|tldr)\\b");
    private static final Pattern WANTS_ALL = Pattern.compile("\\b(?:read|all|whole|full|fully|everything|entire|complete|word by word)\\b");
    private static final Pattern GO_ON = Pattern.compile("\\b(?:go on|continue|more|next|keep going|carry on|rest|yes|yeah|yep|ok|okay|sure)\\b");
    private static final Pattern STOP = Pattern.compile("\\b(?:stop|enough|that's enough|thats enough|no|nope|leave it|that's all|thats all)\\b");

    /** Says what it is, then reads it or offers the summary when it's long. */
    static void present(Conversation c, ReadItem item) {
        ReadMemory.remember(item);
        String intro = intro(c, item);
        if (item.words() > LONG_WORDS) {
            c.ask(intro + " " + c.t("இது நீளமாக உள்ளது. சுருக்கமாகச் சொல்லட்டுமா, முழுவதும் படிக்கட்டுமா?",
                    "It's long. Shall I summarise it or read it all?"), reply -> chooseHow(c, item, reply));
            return;
        }
        readAll(c, item, intro);
    }

    /** A short answer to our question; anything longer is a new request ("read my notes"). */
    static boolean shortAnswer(String reply) {
        return reply != null && TextChunker.wordCount(reply) <= 6;
    }

    private static final Pattern DECLINE = Pattern.compile("^(?:no|nope|nah|don't|dont|do not|not now|leave it|skip it|never mind|later)\\b");

    private static boolean chooseHow(Conversation c, ReadItem item, String reply) {
        if (!shortAnswer(reply)) return false;
        String r = reply.toLowerCase(java.util.Locale.ROOT).trim();
        if (DECLINE.matcher(r).find() && !WANTS_SUMMARY.matcher(r).find()) {
            c.reply(c.t("சரி, விட்டுவிடுகிறேன்.", "Okay, I'll leave it."));
            return true;
        }
        if (WANTS_SUMMARY.matcher(r).find()) {
            summarise(c, item);
            return true;
        }
        if (WANTS_ALL.matcher(r).find()) {
            readAll(c, item, "");
            return true;
        }
        if (c.isNo(reply)) {
            c.reply(c.t("சரி, விட்டுவிடுகிறேன்.", "Okay, I'll leave it."));
            return true;
        }
        if (c.isYes(reply)) {
            // "Yes" to "summarise it or read it all?": the quicker one.
            summarise(c, item);
            return true;
        }
        return false;
    }

    /** Reads the whole text in parts. {@code intro} may be "". */
    static void readAll(Conversation c, ReadItem item, String intro) {
        ReadMemory.remember(item);
        List<String> chunks = TextChunker.chunks(item.text);
        if (chunks.isEmpty()) {
            c.reply(c.t("அதில் படிக்க எழுத்து எதுவும் இல்லை.", "There's no text in it to read."));
            return;
        }
        if (!intro.isEmpty()) chunks.set(0, intro + " " + chunks.get(0));
        speak(c, item, chunks, 0);
    }

    private static void speak(Conversation c, ReadItem item, List<String> chunks, int i) {
        boolean last = i == chunks.size() - 1;
        if (last) {
            c.reply(chunks.get(i));
            return;
        }
        boolean endOfPart = (i + 1) % CHUNKS_PER_PART == 0;
        if (!endOfPart) {
            c.progress(chunks.get(i), () -> speak(c, item, chunks, i + 1));
            return;
        }
        c.ask(chunks.get(i) + c.t(" … தொடரட்டுமா?", " … Shall I go on?"), reply -> {
            if (!shortAnswer(reply)) return false;
            String r = reply.toLowerCase(java.util.Locale.ROOT);
            if (WANTS_SUMMARY.matcher(r).find()) {
                summarise(c, item);
                return true;
            }
            if (STOP.matcher(r).find() || c.isNo(reply)) {
                c.reply(c.t("சரி, அங்கே நிறுத்துகிறேன்.", "Okay, I'll stop there."));
                return true;
            }
            if (GO_ON.matcher(r).find() || c.isYes(reply)) {
                speak(c, item, chunks, i + 1);
                return true;
            }
            return false;
        });
    }

    /** The gist, then an offer to read it all. */
    static void summarise(Conversation c, ReadItem item) {
        ReadMemory.remember(item);
        if (item.words() <= 40) {
            readAll(c, item, c.t("இது சிறியது தான்:", "It's short, so here it is:"));
            return;
        }
        Context ctx = c.context();
        if (ctx != null && aiReady(ctx)) {
            c.progress(c.t("ஒரு நொடி.", "One moment."), null);
            new Thread(() -> {
                String ai = null;
                try {
                    ai = Jarvis.ai(ctx, "You summarise a message for the person it was sent to, to be spoken aloud. Two or three short "
                            + "plain sentences. Keep names, amounts, dates, times and anything the sender asks for. No lists, no preamble.",
                            item.text);
                } catch (RuntimeException ignored) {
                    // fall back to the extractive summary
                }
                String gist = usable(ai) ? ai.trim() : Summariser.summarise(item.text);
                MainThread.get().post(() -> offerFull(c, item, gist));
            }, "readaloud-summary").start();
            return;
        }
        offerFull(c, item, Summariser.summarise(item.text));
    }

    private static boolean aiReady(Context ctx) {
        try {
            return LocalAi.isReady(ctx);
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    static boolean usable(String ai) {
        if (ai == null) return false;
        String t = ai.trim();
        return t.length() >= 20 && t.length() <= 700;
    }

    private static void offerFull(Conversation c, ReadItem item, String gist) {
        String lead = item.kind == ReadItem.Kind.MESSAGE && !item.sender.isEmpty()
                ? c.t("சுருக்கமாக, " + item.sender + " சொல்வது: ", "In short, " + item.sender + " says: ")
                : c.t("சுருக்கம்: ", "Here's the gist: ");
        c.ask(lead + gist + c.t(" முழுவதும் படிக்கட்டுமா?", " Want me to read it all?"), reply -> {
            if (!shortAnswer(reply)) return false;
            String r = reply.toLowerCase(java.util.Locale.ROOT);
            if (c.isNo(reply) || STOP.matcher(r).find()) {
                c.reply(c.t("சரி.", "Okay."));
                return true;
            }
            if (c.isYes(reply) || WANTS_ALL.matcher(r).find()) {
                readAll(c, item, "");
                return true;
            }
            return false;
        });
    }

    /** "Ravi on WhatsApp, 5 minutes ago:" / "An email from HDFC Bank, subject Statement ready:". */
    static String intro(Conversation c, ReadItem item) {
        String ago = Ago.say(item.time, System.currentTimeMillis(), c.tamil());
        switch (item.kind) {
            case EMAIL: {
                String from = item.sender.isEmpty() ? "" : item.sender;
                String subject = item.subject.isEmpty() ? "" : c.t(", தலைப்பு: " + item.subject, ", subject " + item.subject);
                return c.t((from.isEmpty() ? "ஒரு மின்னஞ்சல்" : from + " அனுப்பிய மின்னஞ்சல்") + subject + ":",
                        (from.isEmpty() ? "The email" : "Email from " + from) + subject + ":");
            }
            case MESSAGE: {
                String who = item.sender.isEmpty() ? c.t("செய்தி", "The message") : item.sender;
                String app = item.app.isEmpty() ? "" : c.t(" (" + item.app + ")", " on " + item.app);
                return who + app + (ago.isEmpty() ? "" : ", " + ago) + ":";
            }
            default:
                return "";
        }
    }
}
