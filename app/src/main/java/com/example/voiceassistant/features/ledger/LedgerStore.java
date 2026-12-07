package com.example.voiceassistant.features.ledger;

import android.content.Context;
import android.util.Log;

import com.example.voiceassistant.features.api.JsonStore;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.function.Function;

/**
 * The money book on the phone: one private file {@code files/ledger/book.txt} (never in cloud backup or device
 * transfer: see the backup rules), loaded once and kept in memory. Small switches live in the "ledger" JsonStore.
 */
public final class LedgerStore {
    private LedgerStore() {}

    private static final String TAG = "LedgerStore";
    static final String PREFS = "ledger";
    static final int KEEP_MONEY_DAYS = 400, KEEP_OTHER_DAYS = 60, MAX_ENTRIES = 6000;

    private static LedgerBook cache;
    private static boolean dirty;
    /** The user's sender lists (batch 12): loaded with the book, read by the book's filter on every query. */
    private static volatile SenderTrust.Lists senders = new SenderTrust.Lists();
    private static boolean sendersLoaded;

    static File file(Context c) {
        File dir = new File(c.getApplicationContext().getFilesDir(), "ledger");
        return new File(dir, "book.txt");
    }

    private static LedgerBook loaded(Context c) {
        if (cache == null) {
            File f = file(c);
            String text = "";
            try {
                if (f.exists()) text = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
            } catch (IOException | RuntimeException e) {
                Log.w(TAG, "Couldn't read the money book: " + e.getMessage());
            }
            cache = LedgerCodec.decode(text);
            attach(c, cache);
        }
        return cache;
    }

    /** Makes the book skip unverified senders (batch 12): the filter reads the lists at call time, so an edit applies at once. */
    private static void attach(Context c, LedgerBook book) {
        loadSenders(c);
        book.setExcluded(p -> SenderTrust.excluded(p, senders));
    }

    private static synchronized void loadSenders(Context c) {
        if (sendersLoaded) return;
        SenderTrust.Lists l = new SenderTrust.Lists();
        try {
            org.json.JSONArray ig = prefs(c).array("ignored_senders"), tr = prefs(c).array("trusted_senders");
            for (int i = 0; i < ig.length(); i++) l.ignored.add(ig.optString(i));
            for (int i = 0; i < tr.length(); i++) l.trusted.add(tr.optString(i));
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't read the sender lists: " + e.getMessage());
        }
        senders = l;
        sendersLoaded = true;
    }

    /** The user's lists (a copy). */
    public static synchronized SenderTrust.Lists senderLists(Context c) {
        loadSenders(c);
        SenderTrust.Lists copy = new SenderTrust.Lists();
        copy.ignored.addAll(senders.ignored);
        copy.trusted.addAll(senders.trusted);
        return copy;
    }

    /** "Ignore sender X": its money messages stop counting. */
    public static synchronized void ignoreSender(Context c, String header) {
        loadSenders(c);
        SenderTrust.Lists l = senderLists(c);
        l.trusted.remove(header);
        l.ignored.add(header);
        saveSenders(c, l);
    }

    /** "Trust sender X": its money messages count again, even when the app does not know the header. */
    public static synchronized void trustSender(Context c, String header) {
        loadSenders(c);
        SenderTrust.Lists l = senderLists(c);
        l.ignored.remove(header);
        l.trusted.add(header);
        saveSenders(c, l);
    }

    private static void saveSenders(Context c, SenderTrust.Lists l) {
        org.json.JSONArray ig = new org.json.JSONArray(), tr = new org.json.JSONArray();
        for (String s : l.ignored) ig.put(s);
        for (String s : l.trusted) tr.put(s);
        prefs(c).put("ignored_senders", ig);
        prefs(c).put("trusted_senders", tr);
        senders = l;
    }

    /** Runs a read-only question against the book while nothing else changes it. */
    public static synchronized <T> T read(Context c, Function<LedgerBook, T> query) {
        return query.apply(loaded(c));
    }

    /** Runs a change and saves the book. */
    public static synchronized <T> T write(Context c, Function<LedgerBook, T> change) {
        T r = change.apply(loaded(c));
        dirty = true;
        flush(c);
        return r;
    }

    /** Adds one message; true when it is new (not a duplicate). Saves at once. */
    public static synchronized LedgerBook.Added add(Context c, Parsed p) {
        LedgerBook.Added a = loaded(c).add(p);
        if (a != LedgerBook.Added.DUPLICATE_MESSAGE) {
            dirty = true;
            flush(c);
        }
        return a;
    }

    /** True when there is anything to ask about. */
    public static synchronized boolean hasData(Context c) {
        return !loaded(c).all().isEmpty();
    }

    static synchronized void flush(Context c) {
        if (!dirty || cache == null) return;
        File f = file(c);
        try {
            File dir = f.getParentFile();
            if (dir != null && !dir.exists() && !dir.mkdirs()) throw new IOException("no folder");
            File tmp = new File(dir, "book.tmp");
            Files.write(tmp.toPath(), LedgerCodec.encode(cache).getBytes(StandardCharsets.UTF_8));
            Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING);
            dirty = false;
        } catch (IOException | RuntimeException e) {
            Log.w(TAG, "Couldn't save the money book: " + e.getMessage());
        }
    }

    /** Wipes the book (voice: "delete my money book"). */
    public static synchronized void clear(Context c) {
        cache = new LedgerBook();
        attach(c, cache);
        dirty = false;
        File f = file(c);
        if (f.exists() && !f.delete()) Log.w(TAG, "Couldn't delete the money book file");
        JsonStore s = JsonStore.of(c, PREFS);
        s.put("last_scan", 0L);
        s.put("backfilled", false);
    }

    /** Wipes stored SMS entries while keeping the user's account names (used once after classifier upgrades). */
    public static synchronized void clearKeepNames(Context c) {
        java.util.Map<String, String> keptNames = new java.util.LinkedHashMap<>(loaded(c).names());
        cache = new LedgerBook(java.util.Collections.emptyList(), keptNames);
        attach(c, cache);
        dirty = true;
        flush(c);
        JsonStore s = JsonStore.of(c, PREFS);
        s.put("last_scan", 0L);
        s.put("backfilled", false);
    }

    // ------------------------------------------------------------------ switches

    static JsonStore prefs(Context c) {
        return JsonStore.of(c, PREFS);
    }

    /** A quiet notification after each money message (default on). */
    public static boolean notifyOn(Context c) {
        return prefs(c).flag("notify", true);
    }

    public static void setNotify(Context c, boolean on) {
        prefs(c).put("notify", on);
    }

    /** Speak it too when Jarvis is resting (default off: only by voice). */
    public static boolean speakOn(Context c) {
        return prefs(c).flag("speak", false);
    }

    public static void setSpeak(Context c, boolean on) {
        prefs(c).put("speak", on);
    }

    /** Tracking switch: off stops reading new messages into the book (default on). */
    public static boolean trackingOn(Context c) {
        return prefs(c).flag("tracking", true);
    }

    public static void setTracking(Context c, boolean on) {
        prefs(c).put("tracking", on);
    }
}
