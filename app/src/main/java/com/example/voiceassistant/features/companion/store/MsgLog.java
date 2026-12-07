package com.example.voiceassistant.features.companion.store;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

/** The saved messages in memory: add with de-duplication, {@link #KEEP_DAYS} days / 5,000 records, queries, labels. Pure; {@link MsgStore} keeps it on disk. */
public final class MsgLog {
    public static final int MAX_RECORDS = 5000;
    /** D4 / R9: other people's messages expire after 30 days unless the owner keeps them for another number of days. */
    public static final int KEEP_DAYS = 30;

    /** {@code days} in milliseconds (at least one day). */
    public static long daysMs(int days) {
        return Math.max(1, days) * 24L * 3_600_000L;
    }
    /** Two copies of the same text this close are one message when the app gave no exact message time. */
    static final long LOOSE_WINDOW_MS = 10 * 60_000L;
    static final long EXACT_WINDOW_MS = 1000L;

    private final List<MsgRecord> list = new ArrayList<>();

    public MsgLog() {}

    public MsgLog(List<MsgRecord> loaded) {
        if (loaded != null) list.addAll(loaded);
    }

    public int size() {
        return list.size();
    }

    /** Every record, oldest first (a copy of the list; the records are shared). */
    public List<MsgRecord> all() {
        return new ArrayList<>(list);
    }

    /**
     * Adds the message unless it is already saved. WhatsApp re-posts the whole conversation with every new message and an SMS can
     * arrive twice (the receiver and the notification), so the same text from the same chat within a moment is one message.
     *
     * @param exactTime the app gave this message's own time (a chat's message list), so only the same instant is a copy
     * @return the record added, or null for a copy
     */
    public MsgRecord add(MsgRecord r, boolean exactTime) {
        if (r == null || r.text.trim().isEmpty()) return null;
        long window = exactTime ? EXACT_WINDOW_MS : LOOSE_WINDOW_MS;
        String text = norm(r.text);
        for (int i = list.size() - 1; i >= Math.max(0, list.size() - 300); i--) {
            MsgRecord o = list.get(i);
            if (o.source != r.source || Math.abs(o.timeMillis - r.timeMillis) > window) continue;
            if (r.source.isMail() && !o.account.equalsIgnoreCase(r.account) && !o.account.isEmpty() && !r.account.isEmpty()) continue;
            if (!norm(o.text).equals(text)) continue;
            if (r.source != Source.SMS && !norm(o.chatName()).equals(norm(r.chatName()))) continue;
            return null;
        }
        list.add(r);
        return r;
    }

    /** Drops what is older than {@code keepDays} days, then the oldest beyond 5,000. Returns how many went. */
    public int prune(long now, int keepDays) {
        int before = list.size();
        long keep = daysMs(keepDays);
        list.removeIf(r -> now - r.timeMillis > keep);
        if (list.size() > MAX_RECORDS) {
            list.sort((a, b) -> Long.compare(a.timeMillis, b.timeMillis));
            list.subList(0, list.size() - MAX_RECORDS).clear();
        }
        return before - list.size();
    }

    /** Not deleted, from {@code since} on, oldest first. */
    public List<MsgRecord> recent(long since) {
        List<MsgRecord> out = new ArrayList<>();
        for (MsgRecord r : list) if (r.timeMillis >= since && !r.has(MsgRecord.DELETED)) out.add(r);
        out.sort((a, b) -> Long.compare(a.timeMillis, b.timeMillis));
        return out;
    }

    public List<MsgRecord> bySource(Source source, long since) {
        List<MsgRecord> out = new ArrayList<>();
        for (MsgRecord r : recent(since)) if (r.source == source) out.add(r);
        return out;
    }

    public MsgRecord find(String id) {
        for (MsgRecord r : list) if (r.id.equals(id)) return r;
        return null;
    }

    public boolean label(String id, int label, boolean on) {
        MsgRecord r = find(id);
        if (r == null) return false;
        r.set(label, on);
        return true;
    }

    /** Sets or clears the label on every record that matches; returns how many. */
    public int labelMatching(Predicate<MsgRecord> which, int label, boolean on) {
        int n = 0;
        for (MsgRecord r : list) {
            if (which.test(r)) {
                r.set(label, on);
                n++;
            }
        }
        return n;
    }

    public boolean forget(String id) {
        return list.removeIf(r -> r.id.equals(id));
    }

    /** Deletes every record older than {@code cutoff} (E7: "delete everything older than a week"); returns how many went. */
    public int forgetBefore(long cutoff) {
        int before = list.size();
        list.removeIf(r -> r.timeMillis < cutoff);
        return before - list.size();
    }

    public void forgetAll() {
        list.clear();
    }

    static String norm(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }
}
