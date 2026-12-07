package com.example.voiceassistant.features.inbox;

/** One chat or email in an app's list, as an adapter read it. */
final class ListRow {
    /** The chat's or sender's name as shown (what Jarvis taps to open it). */
    final String title;
    /** The last message shown under the name, without "You:" / "Ravi:" prefixes; "" if none. */
    final String preview;
    /** In a group, who sent the last message ("Ravi" from "Ravi: see you"), else null. */
    final String lastSender;
    /** The time shown ("10:45 am", "Yesterday", "2h"), or "". */
    final String time;
    /** The unread badge (0 when there is none; -1 when the app showed "unread" without a number). */
    final int unread;
    /** The last message is the owner's own ("You: ...", a Read/Delivered tick). */
    final boolean fromMe;
    final boolean group;
    final boolean muted;
    final boolean pinned;
    /** Emails: the subject (preview is the snippet); null for chats. */
    final String subject;
    /** Emails: the sender's address when the list shows it; else null. */
    final String address;

    ListRow(String title, String preview, String lastSender, String time, int unread, boolean fromMe, boolean group,
            boolean muted, boolean pinned, String subject, String address) {
        this.title = title == null ? "" : title.trim();
        this.preview = preview == null ? "" : preview.trim();
        this.lastSender = lastSender;
        this.time = time == null ? "" : time.trim();
        this.unread = unread;
        this.fromMe = fromMe;
        this.group = group;
        this.muted = muted;
        this.pinned = pinned;
        this.subject = subject;
        this.address = address;
    }

    boolean isUnread() {
        return unread != 0;
    }

    @Override
    public String toString() {
        return title + (group ? " [group]" : "") + (muted ? " [muted]" : "") + " (" + time + ", " + unread + ")"
                + (fromMe ? " me: " : lastSender != null ? " " + lastSender + ": " : ": ")
                + (subject != null ? subject + " - " : "") + preview;
    }
}
