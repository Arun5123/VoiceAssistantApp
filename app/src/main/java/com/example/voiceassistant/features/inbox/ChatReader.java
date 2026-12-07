package com.example.voiceassistant.features.inbox;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Reads an opened chat: the items of its message list, each on the left (theirs), right (the
 * owner's) or centre (date chips and notices). Gives the messages that came in after the owner's
 * last one, so Jarvis reads and answers only what is still unanswered. Pure, for unit tests.
 */
final class ChatReader {
    private ChatReader() {}

    /** What the open chat says. */
    static final class Result {
        /** The incoming messages after the owner's last one, oldest first ("Ravi: hi" style senders kept apart). */
        final List<Message> unanswered;
        /** The owner wrote the last message. */
        final boolean lastIsMine;
        /** The owner's last message, or null. */
        final String myLast;

        Result(List<Message> unanswered, boolean lastIsMine, String myLast) {
            this.unanswered = Collections.unmodifiableList(unanswered);
            this.lastIsMine = lastIsMine;
            this.myLast = myLast;
        }

        /** The unanswered texts, oldest first. */
        List<String> texts() {
            List<String> out = new ArrayList<>();
            for (Message m : unanswered) out.add(m.text);
            return out;
        }
    }

    static final class Message {
        final String sender;
        final String text;

        Message(String sender, String text) {
            this.sender = sender;
            this.text = text;
        }

        @Override
        public String toString() {
            return (sender == null ? "" : sender + ": ") + text;
        }
    }

    /** At most this many unanswered messages are kept (the newest). */
    static final int MAX = 6;

    private static final Pattern NOISE = Pattern.compile("(?i)^(?:edited|forwarded|forwarded many times|pinned|starred|you|reply"
            + "|tap to load|view once|photo|video|sticker|gif|document|contact card|location|live location|deleted message"
            + "|this message was deleted|you deleted this message|waiting for this message.*|\\d+ unread messages?"
            + "|new messages|unread messages|today|yesterday|seen|seen by .+|sent|delivered|read|not delivered.*|tap to retry"
            + "|reacted .+ to .+|❤️|👍|😂|😮|😢|🙏)$");
    private static final Pattern MEDIA = Pattern.compile("(?i)^(?:photo|image|video|voice message|audio|sticker|gif|document)"
            + "(?:\\s*\\(?\\d+:\\d{2}\\)?)?$|^\\d+:\\d{2}$|^\\d+(?:\\.\\d+)?\\s?(?:kb|mb)$");

    /**
     * {@code group}: a group chat, where an incoming bubble's first short line may be its sender.
     */
    static Result read(List<RawRow> items, boolean group) {
        List<Message> incoming = new ArrayList<>();
        boolean lastMine = false;
        String myLast = null;
        if (items != null) {
            for (RawRow item : items) {
                if (item.side == RawRow.Side.CENTER) continue;
                List<String> lines = new ArrayList<>();
                boolean media = false;
                for (String t : item.texts) {
                    String c = ScreenWords.clean(t);
                    if (c.isEmpty() || ScreenWords.isTime(c) || ScreenWords.isOwnTick(c)) continue;
                    if (MEDIA.matcher(c).matches()) { // before the noise words: a "Photo" bubble is still a message
                        media = true;
                        continue;
                    }
                    if (NOISE.matcher(c).matches()) continue;
                    lines.add(c);
                }
                if (lines.isEmpty() && !media) continue;
                if (item.side == RawRow.Side.RIGHT) {
                    incoming.clear();
                    lastMine = true;
                    myLast = lines.isEmpty() ? "a photo" : String.join(" ", lines);
                    continue;
                }
                lastMine = false;
                String sender = null;
                if (group && lines.size() >= 2 && looksLikeName(lines.get(0))) {
                    sender = lines.remove(0).replaceFirst("^~\\s?", "");
                }
                String text = lines.isEmpty() ? "[a photo or voice message]" : String.join(" ", lines);
                incoming.add(new Message(sender, text));
            }
        }
        if (incoming.size() > MAX) incoming = new ArrayList<>(incoming.subList(incoming.size() - MAX, incoming.size()));
        return new Result(incoming, lastMine, myLast);
    }

    /** "Ravi", "~ Priya K", "+91 98765 43210": a sender line above a group message. */
    static boolean looksLikeName(String s) {
        String t = s.trim();
        if (ScreenWords.looksLikeNumber(t)) return true;
        if (t.startsWith("~")) return true;
        return t.length() <= 30 && t.matches("[\\p{Lu}][\\p{L}\\p{M}.'’-]*(?:\\s+[\\p{L}][\\p{L}\\p{M}.'’-]*){0,3}")
                && !t.matches("(?i)(?:ok|okay|yes|no|hi|hello|hey|thanks|thank you|sure|done|good morning|good night|bye|cool|fine"
                + "|great|nice|wow|haha|lol|hmm|alright|noted|welcome|congrats|congratulations)");
    }
}
