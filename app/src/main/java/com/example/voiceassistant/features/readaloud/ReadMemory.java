package com.example.voiceassistant.features.readaloud;

import java.util.ArrayList;
import java.util.List;

/**
 * What Jarvis last read or mentioned, so "read it again", "summarise it" and "read it all" know
 * what "it" is; and the chat messages seen lately, so "read Ravi's last message" still works after
 * the notification was opened. Kept in memory only: nothing is written to storage.
 *
 * <p>Other readers (the email reader, the notification reader, the chat reader) call
 * {@link #remember} when they read something out, so the follow-ups work after them too.
 */
public final class ReadMemory {
    private ReadMemory() {}

    /** "it" means what was read within this long. */
    static final long RECENT_MS = 15 * 60_000L;
    static final long KEEP_MESSAGES_MS = 24 * 60 * 60_000L;
    static final int MAX_MESSAGES = 120;

    private static ReadItem last;
    private static long lastAt;
    private static final List<MessageFinder.Msg> MESSAGES = new ArrayList<>();

    /** Called whenever something is read or offered aloud. */
    public static synchronized void remember(ReadItem item) {
        if (item == null || item.text.isEmpty()) return;
        last = item;
        lastAt = System.currentTimeMillis();
    }

    /** For the email reader: the email it just read out. */
    public static void rememberEmail(String sender, String subject, String body) {
        remember(new ReadItem(ReadItem.Kind.EMAIL, sender, "", subject, body, System.currentTimeMillis()));
    }

    /** For the notification and chat readers: the message they just read out. */
    public static void rememberMessage(String sender, String app, String text) {
        remember(new ReadItem(ReadItem.Kind.MESSAGE, sender, app, "", text, System.currentTimeMillis()));
    }

    /**
     * "Read it all" right after a read only: later it more likely means a Wikipedia article
     * (the knowledge feature's "read it all").
     */
    static final long READ_ALL_MS = 3 * 60_000L;

    /** What was read in the last few minutes, or null. */
    static synchronized ReadItem recent(long now) {
        return recent(now, RECENT_MS);
    }

    static synchronized ReadItem recent(long now, long windowMs) {
        return last != null && now - lastAt <= windowMs ? last : null;
    }

    static ReadItem recent() {
        return recent(System.currentTimeMillis());
    }

    /** A chat message that just came in (from PhoneEvents). */
    static synchronized void addMessage(MessageFinder.Msg m) {
        if (m == null || m.text.isEmpty()) return;
        MESSAGES.add(m);
        prune(System.currentTimeMillis());
    }

    static synchronized List<MessageFinder.Msg> messages(long now) {
        prune(now);
        return new ArrayList<>(MESSAGES);
    }

    private static void prune(long now) {
        MESSAGES.removeIf(m -> now - m.time > KEEP_MESSAGES_MS);
        while (MESSAGES.size() > MAX_MESSAGES) MESSAGES.remove(0);
    }

    /** For tests. */
    static synchronized void clear() {
        last = null;
        lastAt = 0;
        MESSAGES.clear();
    }

    static synchronized void rememberAt(ReadItem item, long at) {
        last = item;
        lastAt = at;
    }
}
