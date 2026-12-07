package com.example.voiceassistant.features.vault;

import android.app.KeyguardManager;
import android.content.Context;
import android.util.Log;

import org.json.JSONArray;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * The saved documents: one app-private file ({@code files/vault/docs2.bin}) sealed with the unlocked-only Keystore key
 * (review S6, {@link VaultBox} does the one-time move from the old {@code docs.bin}). Never shared, never sent, and not
 * in the .jvbk backup (BackupManager.EXCLUDED_DIRS has vault/). While the phone is locked the vault does not open at
 * all: {@link #open} says {@link State#LOCKED} and saves and deletes are refused. Call from a background thread
 * (Keystore and disk work).
 */
public final class VaultStore {
    private VaultStore() {}

    private static final String TAG = "VaultStore";

    /** Whether the vault opened. */
    public enum State { OK, LOCKED, FAILED }

    /** The documents (oldest first; empty unless {@link #ok}) and whether the vault opened. */
    public static final class Loaded {
        public final List<VaultDoc> docs;
        public final State state;

        Loaded(List<VaultDoc> docs, State state) {
            this.docs = docs;
            this.state = state;
        }

        public boolean ok() {
            return state == State.OK;
        }
    }

    private static VaultBox box;

    private static synchronized VaultBox box(Context context) {
        if (box == null) {
            Context app = context.getApplicationContext();
            BooleanSupplier locked = () -> deviceLocked(app);
            File dir = new File(app.getFilesDir(), "vault");
            if (!dir.exists() && !dir.mkdirs()) Log.w(TAG, "Couldn't create the vault folder");
            box = new VaultBox(new KeystoreKey(locked), new VaultDiskFiles(dir), locked, System::currentTimeMillis);
        }
        return box;
    }

    /** The phone is locked in the Keystore's sense (screen lock showing or device locked). */
    static boolean deviceLocked(Context app) {
        KeyguardManager km = app.getSystemService(KeyguardManager.class);
        return km == null || km.isDeviceLocked() || km.isKeyguardLocked();
    }

    /** Opens the vault (running the one-time key move first if it is due). */
    public static synchronized Loaded open(Context context) {
        List<VaultDoc> out = new ArrayList<>();
        VaultBox.Read read = box(context).read();
        if (read.state != VaultBox.State.OK) {
            Log.i(TAG, "Vault not opened: " + read.state + " (key move: " + box(context).lastMigration() + ")");
            return new Loaded(out, read.state == VaultBox.State.LOCKED ? State.LOCKED : State.FAILED);
        }
        if (read.plain == null) return new Loaded(out, State.OK);
        try {
            JSONArray arr = new JSONArray(new String(read.plain, StandardCharsets.UTF_8));
            for (int i = 0; i < arr.length(); i++) {
                VaultDoc d = arr.optJSONObject(i) == null ? null : VaultDoc.fromJson(arr.optJSONObject(i));
                if (d != null) {
                    out.add(d);
                    keepPrivate(d);
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Couldn't read the vault", e);
        }
        return new Loaded(out, State.OK);
    }

    /** Every saved document, oldest first; empty when there are none or the vault can't be opened (or is locked). */
    public static synchronized List<VaultDoc> load(Context context) {
        return open(context).docs;
    }

    /** Writes the whole vault (atomically); false on failure or while the phone is locked. */
    public static synchronized boolean save(Context context, List<VaultDoc> docs) {
        try {
            JSONArray arr = new JSONArray();
            for (VaultDoc d : docs) arr.put(d.toJson());
            VaultBox.State st = box(context).write(arr.toString().getBytes(StandardCharsets.UTF_8));
            if (st != VaultBox.State.OK) Log.w(TAG, "Vault not saved: " + st);
            return st == VaultBox.State.OK;
        } catch (Exception e) {
            Log.e(TAG, "Couldn't save the vault", e);
            return false;
        }
    }

    /** Adds the document, replacing the earlier copy of the same document. False when it couldn't be saved. */
    public static synchronized boolean upsert(Context context, VaultDoc doc) {
        keepPrivate(doc);
        Loaded loaded = open(context);
        if (!loaded.ok()) return false; // never overwrite a vault we couldn't open (locked phone)
        List<VaultDoc> docs = loaded.docs;
        docs.removeIf(old -> sameDocument(old, doc));
        if (doc.savedAt == 0) doc.savedAt = System.currentTimeMillis();
        docs.add(doc);
        return save(context, docs);
    }

    public static synchronized boolean delete(Context context, String id) {
        Loaded loaded = open(context);
        if (!loaded.ok()) return false;
        List<VaultDoc> docs = loaded.docs;
        boolean removed = docs.removeIf(d -> d.id.equals(id));
        return !removed || save(context, docs);
    }

    /**
     * Batch 12 (OutboundGuard, NEEDS-guard 4): a saved document's number (passport, licence, policy, RC...) may never
     * leave the phone in a web request. Every load registers them (the app-start reminder check loads the vault), and so
     * does every save. The label ("PAN card", "car insurance") is NOT registered: it is ordinary words, and
     * "how do I renew car insurance" must still search. Numbers shorter than 8 characters are too common to block.
     */
    static void keepPrivate(VaultDoc d) {
        if (d == null || d.number == null || d.number.replaceAll("\\s", "").length() < 8) return;
        com.example.voiceassistant.utils.Secrets.addPrivate(d.number);
    }

    /** Whether {@code fresh} replaces {@code old}: one Aadhaar/PAN/licence/passport each; others by number or name. */
    static boolean sameDocument(VaultDoc old, VaultDoc fresh) {
        if (old.type != fresh.type) return false;
        if (old.id.equals(fresh.id) || fresh.type.single) return true;
        if (old.number != null && fresh.number != null) return old.number.equalsIgnoreCase(fresh.number);
        return old.number == null && fresh.number == null && old.label.equalsIgnoreCase(fresh.label);
    }
}
