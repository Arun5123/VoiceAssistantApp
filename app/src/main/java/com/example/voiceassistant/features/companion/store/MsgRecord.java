package com.example.voiceassistant.features.companion.store;

/** One saved incoming message. Mutable only in its labels. */
public final class MsgRecord {
    public static final int PROMO = 1;
    public static final int IMPORTANT = 2;
    public static final int DELETED = 4;
    public static final int READ = 8;

    public final String id;
    public final Source source;
    /** The Gmail / mail account the message came to ("" when unknown or not mail). */
    public final String account;
    public final String sender;
    /** The chat's name (a group, or the person) or the mail subject; "" when none. */
    public final String thread;
    public final String text;
    public final long timeMillis;
    public final String notifKey;
    public int labels;

    public MsgRecord(String id, Source source, String account, String sender, String thread, String text, long timeMillis,
                     String notifKey, int labels) {
        this.id = id == null ? "" : id;
        this.source = source == null ? Source.OTHER : source;
        this.account = account == null ? "" : account;
        this.sender = sender == null ? "" : sender;
        this.thread = thread == null ? "" : thread;
        this.text = text == null ? "" : text;
        this.timeMillis = timeMillis;
        this.notifKey = notifKey == null ? "" : notifKey;
        this.labels = labels;
    }

    public boolean has(int label) {
        return (labels & label) != 0;
    }

    public void set(int label, boolean on) {
        labels = on ? labels | label : labels & ~label;
    }

    /** Who to call the sender: the name, else the chat. */
    public String who() {
        return !sender.isEmpty() ? sender : thread;
    }

    /** The group's name for a WhatsApp group message; the person's name for a one-to-one chat. */
    public String chatName() {
        return !thread.isEmpty() ? thread : sender;
    }
}
