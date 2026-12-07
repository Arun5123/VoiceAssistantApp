package com.example.voiceassistant.features.whatsapp;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * One WhatsApp chat with unread messages: a person, a group or a business, with its unread lines
 * (oldest first) and the notifications it came from (opaque handles the phone side replies through).
 */
final class Chat {
    enum Kind { PERSON, GROUP, PROMO }

    /** How much each extra message (up to five) moves a chat up, as if it were this much more recent. */
    static final long PER_MESSAGE_MS = 10 * 60_000L;

    final String app;
    final String name;
    final boolean group;
    final List<Line> lines;
    /** Unread messages: at least the lines, more when the app says so ("Ravi (12 messages)"). */
    final int unread;
    final boolean canReply;
    /** The notification to reply through (the newest one that can reply), or null. */
    final Object replyHandle;
    /** Every notification this chat came from, to mark them read. */
    final List<Object> handles;
    Kind kind;

    Chat(String app, String name, boolean group, List<Line> lines, int unread, boolean canReply,
         Object replyHandle, List<Object> handles) {
        this.app = app == null ? "" : app;
        this.name = name == null ? "" : name;
        this.group = group;
        this.lines = Collections.unmodifiableList(new ArrayList<>(lines));
        this.unread = Math.max(unread, lines.size());
        this.canReply = canReply;
        this.replyHandle = replyHandle;
        this.handles = Collections.unmodifiableList(new ArrayList<>(handles));
        this.kind = group ? Kind.GROUP : Kind.PERSON;
    }

    Line latest() {
        return lines.isEmpty() ? null : lines.get(lines.size() - 1);
    }

    long latestTime() {
        Line l = latest();
        return l == null ? 0 : l.time;
    }

    /** Recency with a nudge for busy chats: five messages twenty minutes ago beat one just now. */
    long rank() {
        return latestTime() + (Math.min(unread, 5) - 1) * PER_MESSAGE_MS;
    }

    /** Different people who wrote, the most recent first. */
    List<String> senders() {
        Set<String> out = new LinkedHashSet<>();
        for (int i = lines.size() - 1; i >= 0; i--) {
            String s = lines.get(i).sender;
            if (!s.isEmpty()) out.add(s);
        }
        return new ArrayList<>(out);
    }

    /** The last {@code n} lines, oldest first. */
    List<Line> last(int n) {
        return lines.subList(Math.max(0, lines.size() - n), lines.size());
    }

    boolean fromWhatsAppBusiness() {
        return app.equals(ChatBuilder.WHATSAPP_BUSINESS);
    }

    @Override
    public String toString() {
        return kind + " " + name + " (" + unread + ")";
    }
}
