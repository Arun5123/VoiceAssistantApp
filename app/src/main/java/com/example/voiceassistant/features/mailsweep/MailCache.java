package com.example.voiceassistant.features.mailsweep;

import android.content.Context;

import com.example.voiceassistant.features.companion.store.MsgRecord;
import com.example.voiceassistant.features.companion.store.MsgStore;
import com.example.voiceassistant.features.companion.store.Source;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.LongSupplier;

/**
 * Memorises swept mail in the companion store and drops it once the owner has dealt with it. Call from a background thread
 * (the store does disk and Keystore work). Uses only the store's public methods: recent, append, forget.
 */
public final class MailCache {
    /** A mail that came by notification in the last moments may not be in the list yet: never drop it for being absent. */
    static final long GRACE_MS = 2 * 60_000L;
    static final String KEY_PREFIX = "sweep:";
    private static final int MAX_TEXT = 600;

    /** What one account's rows did to the cache. */
    public static final class Applied {
        public final List<MailRow> added = new ArrayList<>();
        public int known;
        public int removed;
    }

    private final MsgStore store;
    private final LongSupplier clock;

    public MailCache(MsgStore store, LongSupplier clock) {
        this.store = store;
        this.clock = clock;
    }

    private static MailCache instance;

    public static synchronized MailCache get(Context context) {
        if (instance == null) instance = new MailCache(MsgStore.get(context.getApplicationContext()), System::currentTimeMillis);
        return instance;
    }

    private static boolean accountOk(String recordAccount, String account) {
        return recordAccount.isEmpty() || account.isEmpty() || recordAccount.equalsIgnoreCase(account);
    }

    /**
     * Saves the new mail of one account's inbox read and forgets what is no longer waiting.
     *
     * @param rows          what the inbox list showed (newest first)
     * @param maxRows       how many rows were asked for: fewer than that means the whole inbox was read
     * @param singleAccount true when this was the only account read in the app (then mail saved without an account name is this one's)
     */
    public Applied apply(MailApp app, String account, List<MailRow> rows, int maxRows, boolean singleAccount) {
        Applied out = new Applied();
        if (rows == null || rows.isEmpty()) return out; // an empty read is never proof that the inbox is empty
        long now = clock.getAsLong();
        String acct = account == null ? "" : account;
        List<MsgRecord> existing = new ArrayList<>();
        for (MsgRecord r : store.recent(0)) if (r.source == app.source) existing.add(r);
        long windowStart = windowStart(rows, maxRows, now);
        List<String> drop = new ArrayList<>();
        List<MsgRecord> fresh = new ArrayList<>();
        for (MailRow row : rows) {
            MsgRecord match = null;
            for (MsgRecord e : existing) {
                if (accountOk(e.account, acct) && row.sameMail(e.sender, e.thread, e.text)) {
                    match = e;
                    break;
                }
            }
            boolean dealtWith = row.fromMe || Boolean.FALSE.equals(row.unread);
            if (match != null) {
                if (dealtWith) {
                    if (!drop.contains(match.id)) drop.add(match.id);
                } else {
                    out.known++;
                }
                continue;
            }
            if (dealtWith) continue;
            String text = !row.snippet.isEmpty() ? row.snippet : row.subject;
            if (text.length() > MAX_TEXT) text = text.substring(0, MAX_TEXT);
            fresh.add(new MsgRecord(UUID.randomUUID().toString().substring(0, 12), app.source, acct, row.sender, row.subject, text,
                    row.estimatedTime(now), KEY_PREFIX + app.pkg, 0));
            out.added.add(row);
        }
        // Saved mail that the list no longer shows (archived, deleted, read elsewhere) is dealt with.
        if (windowStart >= 0) {
            for (MsgRecord e : existing) {
                if (drop.contains(e.id) || e.timeMillis < windowStart || now - e.timeMillis < GRACE_MS) continue;
                boolean mine = e.account.isEmpty() ? singleAccount : e.account.equalsIgnoreCase(acct);
                if (!mine) continue;
                boolean shown = false;
                for (MailRow row : rows) {
                    if (row.sameMail(e.sender, e.thread, e.text)) {
                        shown = true;
                        break;
                    }
                }
                if (!shown) drop.add(e.id);
            }
        }
        if (!fresh.isEmpty()) store.append(fresh, false);
        for (String id : drop) if (store.forget(id)) out.removed++;
        return out;
    }

    /**
     * From when the read covers the inbox, so a saved mail older than that is simply further down and not "gone"; 0 when the
     * whole inbox was read; -1 when the age of the oldest row is unknown (then nothing is dropped for being absent).
     */
    long windowStart(List<MailRow> rows, int maxRows, long now) {
        if (rows.size() < maxRows) return 0;
        int oldest = -1;
        for (MailRow r : rows) {
            if (r.ageDays < 0) return -1;
            oldest = Math.max(oldest, r.ageDays);
        }
        if (oldest < 0) return -1;
        long dayStart = now - now % MailRow.DAY_MS;
        return dayStart - (oldest + 1) * MailRow.DAY_MS;
    }

    /** The owner replied to, read, archived or deleted this mail through Jarvis: forget it. Returns how many saved copies went. */
    public int acted(String sender, String subject) {
        if (MailRow.norm(subject).isEmpty() && MailRow.norm(sender).isEmpty()) return 0;
        MailRow probe = new MailRow(sender, subject, "", "", -1, false, null);
        int n = 0;
        for (MsgRecord r : store.recent(0)) {
            if (!r.source.isMail()) continue;
            if (probe.sameMail(r.sender, r.thread, r.text) && store.forget(r.id)) n++;
        }
        return n;
    }

    /** These mails were read out (a preview): label them read so they are not announced again; they leave the cache once the inbox drops them. */
    public int markRead(List<MailRow> rows) {
        int n = 0;
        if (rows == null) return 0;
        List<MsgRecord> all = new ArrayList<>();
        for (MsgRecord r : store.recent(0)) if (r.source.isMail()) all.add(r);
        for (MailRow row : rows) {
            for (MsgRecord r : all) {
                if (!r.has(MsgRecord.READ) && row.sameMail(r.sender, r.thread, r.text) && store.label(r.id, MsgRecord.READ, true)) n++;
            }
        }
        return n;
    }

    /** The saved mail still waiting, for speaking, oldest first. */
    public List<MsgRecord> waiting(Source source) {
        List<MsgRecord> out = new ArrayList<>();
        for (MsgRecord r : store.recent(0)) {
            if (r.source.isMail() && (source == null || r.source == source) && !r.has(MsgRecord.READ)) out.add(r);
        }
        return out;
    }
}
