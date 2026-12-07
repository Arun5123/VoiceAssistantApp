package com.example.voiceassistant.features.companion.store;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;

/**
 * Every incoming notification message, saved on the phone only: one encrypted file ({@code files/companion/msgs.bin}, AES-GCM
 * through the vault's cipher, key in the Keystore), excluded from backups. Call from a background thread (Keystore and disk work).
 */
public final class MsgStore {
    private static final String TAG = "MsgStore";

    private final SealedFile file;
    private final LongSupplier clock;
    /** D4 / R9: how many days a message is kept; {@link MsgLog#KEEP_DAYS} when the owner has not chosen another number. */
    private final IntSupplier keepDays;
    private MsgLog log;
    private boolean unreadable;

    public MsgStore(File file, Sealer sealer, LongSupplier clock) {
        this(file, sealer, clock, () -> MsgLog.KEEP_DAYS);
    }

    public MsgStore(File file, Sealer sealer, LongSupplier clock, IntSupplier keepDays) {
        this.file = new SealedFile(file, sealer);
        this.clock = clock;
        this.keepDays = keepDays;
    }

    private static MsgStore instance;

    public static synchronized MsgStore get(Context context) {
        if (instance == null) {
            Context app = context.getApplicationContext();
            File dir = new File(app.getFilesDir(), "companion");
            instance = new MsgStore(new File(dir, "msgs.bin"), new AesSealer(new CompanionKey()), System::currentTimeMillis,
                    () -> com.example.voiceassistant.features.companion.Companion.keepDays(app));
        }
        return instance;
    }

    private int keepDays() {
        try {
            return keepDays.getAsInt();
        } catch (RuntimeException e) {
            return MsgLog.KEEP_DAYS;
        }
    }

    /** Contract for the other companion agents: saved, not-deleted messages from {@code sinceMillis} on, oldest first. */
    public static List<MsgRecord> recent(Context ctx, long sinceMillis) {
        return get(ctx).recent(sinceMillis);
    }

    private static void warn(String what) {
        try {
            Log.w(TAG, what);
        } catch (RuntimeException ignored) {
            // no Android logger (JVM tests)
        }
    }

    private MsgLog log() {
        if (log == null) {
            String text = file.read();
            unreadable = text == null;
            if (unreadable) warn("Couldn't open the saved messages (key lost?): starting empty");
            log = new MsgLog(Codec.decodeAll(text));
            log.prune(clock.getAsLong(), keepDays());
        }
        return log;
    }

    private void save() {
        unreadable = false; // an old file that can't be opened (a lost key) is replaced by what is saved from now on
        if (!file.write(Codec.encodeAll(log.all()))) warn("Couldn't save the messages");
    }

    /** Adds the records not already saved; returns those that were new. */
    public synchronized List<MsgRecord> append(List<MsgRecord> records, boolean exactTime) {
        List<MsgRecord> added = new ArrayList<>();
        MsgLog l = log();
        for (MsgRecord r : records) {
            MsgRecord a = l.add(r, exactTime);
            if (a != null) added.add(a);
        }
        if (!added.isEmpty()) {
            l.prune(clock.getAsLong(), keepDays());
            save();
        }
        return added;
    }

    public synchronized List<MsgRecord> recent(long since) {
        return log().recent(since);
    }

    public synchronized List<MsgRecord> bySource(Source source, long since) {
        return log().bySource(source, since);
    }

    public synchronized int size() {
        return log().size();
    }

    public synchronized boolean label(String id, int label, boolean on) {
        boolean ok = log().label(id, label, on);
        if (ok) save();
        return ok;
    }

    /** Sets or clears a label on these records (by id) in one write. */
    public synchronized int labelAll(List<MsgRecord> records, int label, boolean on) {
        int n = 0;
        MsgLog l = log();
        for (MsgRecord r : records) if (l.label(r.id, label, on)) n++;
        if (n > 0) save();
        return n;
    }

    public synchronized boolean forget(String id) {
        boolean ok = log().forget(id);
        if (ok) save();
        return ok;
    }

    /** Deletes every saved message older than {@code cutoff}; returns how many went. Call from a background thread. */
    public synchronized int forgetBefore(long cutoff) {
        int n = log().forgetBefore(cutoff);
        if (n > 0) save();
        return n;
    }

    public synchronized void forgetAll() {
        log().forgetAll();
        save();
    }
}
