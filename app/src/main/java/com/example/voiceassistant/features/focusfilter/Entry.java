package com.example.voiceassistant.features.focusfilter;

/**
 * One thing that came in: a message notification (any app), an email, a bank SMS, a calendar alert
 * or a missed call, already sorted by {@link Importance}. Plain data, shared with the "what did I
 * miss" catch-up (features.missed), so both can be unit-tested without Android.
 */
public final class Entry {
    /** {@link #app} of a missed call (it isn't a notification). */
    public static final String CALL = "call";

    public final String app;     // package name, or CALL
    public final String sender;  // the person, "Group: Person", an SMS header, or a phone number for calls
    public final String text;    // the message ("" for calls and for OTPs: the code is never kept)
    public final boolean group;
    public final long at;
    public final Importance.Kind kind;
    public final Importance.Level level;

    public Entry(String app, String sender, String text, boolean group, long at, Importance.Kind kind, Importance.Level level) {
        this.app = app == null ? "" : app;
        this.sender = sender == null ? "" : sender.trim();
        this.text = text == null ? "" : text.trim();
        this.group = group;
        this.at = at;
        this.kind = kind == null ? Importance.Kind.OTHER : kind;
        this.level = level == null ? Importance.Level.HOLD : level;
    }

    public boolean important() {
        return level != Importance.Level.HOLD;
    }

    public boolean isCall() {
        return CALL.equals(app);
    }

    /** The first few words of the message, for speaking: "call me when you're free". */
    public String shortText(int maxWords) {
        String t = text.replaceAll("\\s+", " ").trim();
        if (t.isEmpty()) return "";
        String[] w = t.split(" ");
        if (w.length <= maxWords) return t.replaceAll("[.!,;:]+$", "");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < maxWords; i++) sb.append(i == 0 ? "" : " ").append(w[i]);
        return sb.toString().replaceAll("[.!,;:]+$", "") + "...";
    }

    /** The person for speaking: "Family: Amma" -> "Amma" in a group, else the sender itself. */
    public String person() {
        if (!group) return sender;
        int i = sender.indexOf(": ");
        return i >= 0 ? sender.substring(i + 2).trim() : sender;
    }
}
