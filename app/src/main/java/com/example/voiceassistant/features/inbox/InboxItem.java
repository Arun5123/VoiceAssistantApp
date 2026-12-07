package com.example.voiceassistant.features.inbox;

import java.util.ArrayList;
import java.util.List;

/** One chat or email Jarvis walks through with the user. */
final class InboxItem {
    enum Role { UNREPLIED, FOLLOW_UP }

    final ListRow row;
    final SenderClassifier.Kind kind;
    final Role role;
    /** Minutes since the last message, or -1 when unknown. */
    final long age;
    /** Position in the app's list (top = 0). */
    final int index;
    /** What was read in the open chat (filled in by the walk); empty until then. */
    final List<ChatReader.Message> latest = new ArrayList<>();
    /** The owner's own last message (follow-ups), or null. */
    String myLast;

    InboxItem(ListRow row, SenderClassifier.Kind kind, Role role, long age, int index) {
        this.row = row;
        this.kind = kind;
        this.role = role;
        this.age = age;
        this.index = index;
        if (role == Role.FOLLOW_UP) myLast = row.preview;
    }

    String name() {
        return row.title;
    }

    boolean group() {
        return kind == SenderClassifier.Kind.GROUP;
    }

    /** The newest incoming message known: from the open chat, else the list's preview. */
    String lastMessage() {
        if (!latest.isEmpty()) return latest.get(latest.size() - 1).text;
        return row.preview;
    }

    /** Who sent {@link #lastMessage} in a group (null in one-to-one chats or when unknown). */
    String lastSender() {
        if (!latest.isEmpty()) return latest.get(latest.size() - 1).sender;
        return row.lastSender;
    }

    /** All unanswered messages joined, for writing a reply (just the preview until the chat was opened). */
    String messageForReply() {
        if (latest.isEmpty()) return row.subject != null && !row.preview.isEmpty() ? row.subject + ". " + row.preview
                : row.subject != null ? row.subject : row.preview;
        StringBuilder b = new StringBuilder();
        int from = Math.max(0, latest.size() - 3);
        for (int i = from; i < latest.size(); i++) {
            if (b.length() > 0) b.append(' ');
            b.append(latest.get(i).text);
        }
        return b.toString();
    }

    @Override
    public String toString() {
        return role + " " + kind + " " + row;
    }
}
