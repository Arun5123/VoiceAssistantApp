package com.example.voiceassistant.features.vault;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;

/**
 * Review S6: the vault file and its key, with the one-time move from the old key to the unlocked-only one. Pure logic
 * behind two seams ({@link VaultKeys}, {@link VaultFiles}) and a lock check, so every step is JVM-tested.
 *
 * <p>The move never loses data. Until the marker file exists the old file under the old key is the only truth:
 * <ol>
 *   <li>phone locked: do nothing, try at the next use;</li>
 *   <li>open {@code docs.bin} with the old key, seal it with the new key into {@code docs2.bin} (temp file, sync,
 *       rename);</li>
 *   <li>read {@code docs2.bin} back, open it with the new key and compare with the plain text;</li>
 *   <li>write the marker {@code key2.done};</li>
 *   <li>only then delete {@code docs.bin} and the old key.</li>
 * </ol>
 * A crash before step 4 redoes the move from the old file next time; a crash after it just finishes step 5. While a
 * move keeps failing (not locked, e.g. the new key can't be made), reads and writes stay on the old file so the vault
 * still works. A file whose key is gone (reinstall) is renamed aside ({@code unreadable-<time>-<name>}), never deleted.
 */
final class VaultBox {

    static final String OLD_ALIAS = "jarvis_document_vault_v1";
    static final String NEW_ALIAS = "jarvis_document_vault_v2";
    static final String OLD_FILE = "docs.bin";
    static final String NEW_FILE = "docs2.bin";
    static final String MARKER = "key2.done";
    static final String ASIDE_PREFIX = "unreadable-";
    private static final byte[] MARKER_BYTES = "vault key v2 (unlocked only)\n".getBytes(StandardCharsets.UTF_8);

    /** Where the one-time move stands after {@link #migrate}. */
    enum Migration { DONE, LOCKED, RETRY }

    /** The result of a read or write. */
    enum State { OK, LOCKED, FAILED }

    /** A read: the plain bytes (null for an empty vault) when OK. */
    static final class Read {
        final byte[] plain;
        final State state;

        private Read(byte[] plain, State state) {
            this.plain = plain;
            this.state = state;
        }
    }

    private final VaultKeys keys;
    private final VaultFiles files;
    private final BooleanSupplier locked;
    private final LongSupplier clock;
    /** The old file and key are gone; no need to look again in this process. */
    private boolean cleaned;
    private Migration last;

    VaultBox(VaultKeys keys, VaultFiles files, BooleanSupplier locked, LongSupplier clock) {
        this.keys = keys;
        this.files = files;
        this.locked = locked;
        this.clock = clock;
    }

    /** The last move result (for logs and tests); null before the first use. */
    synchronized Migration lastMigration() {
        return last;
    }

    /** Runs (or resumes, or finishes) the one-time move. Cheap once done. */
    synchronized Migration migrate() {
        last = migrateOnce();
        return last;
    }

    private Migration migrateOnce() {
        if (files.exists(MARKER)) {
            cleanup();
            return Migration.DONE;
        }
        if (lockedNow()) return Migration.LOCKED;
        if (!files.exists(OLD_FILE)) {
            // A new vault, or one never saved: nothing to move. An old key, if any, guards nothing.
            return markAndClean();
        }
        byte[] sealedOld = files.read(OLD_FILE);
        if (sealedOld == null) return Migration.RETRY;
        VaultKeys.Crypt plain = keys.open(OLD_ALIAS, sealedOld);
        if (!plain.ok()) {
            if (plain.problem == VaultKeys.Problem.UNREADABLE) {
                // Its key went with a reinstall, or the bytes are damaged: it can never be opened. Keep it aside.
                if (!setAside(OLD_FILE)) return Migration.RETRY;
                return markAndClean();
            }
            return plain.problem == VaultKeys.Problem.LOCKED ? Migration.LOCKED : Migration.RETRY;
        }
        VaultKeys.Crypt sealedNew = keys.seal(NEW_ALIAS, plain.bytes);
        if (!sealedNew.ok()) return sealedNew.problem == VaultKeys.Problem.LOCKED ? Migration.LOCKED : Migration.RETRY;
        if (!files.writeAtomic(NEW_FILE, sealedNew.bytes)) return Migration.RETRY;
        byte[] back = files.read(NEW_FILE);
        if (back == null) return Migration.RETRY;
        VaultKeys.Crypt check = keys.open(NEW_ALIAS, back);
        if (!check.ok()) return check.problem == VaultKeys.Problem.LOCKED ? Migration.LOCKED : Migration.RETRY;
        if (!Arrays.equals(check.bytes, plain.bytes)) return Migration.RETRY;
        return markAndClean();
    }

    private Migration markAndClean() {
        if (!files.writeAtomic(MARKER, MARKER_BYTES)) return Migration.RETRY;
        cleanup();
        return Migration.DONE;
    }

    /** After the marker: the old file and the old key go. A failure here is retried at the next use. */
    private void cleanup() {
        if (cleaned) return;
        boolean ok = files.delete(OLD_FILE);
        ok &= files.delete(OLD_FILE + ".tmp");
        ok &= keys.delete(OLD_ALIAS);
        cleaned = ok;
    }

    private boolean setAside(String name) {
        return files.rename(name, ASIDE_PREFIX + clock.getAsLong() + "-" + name);
    }

    private boolean lockedNow() {
        try {
            return locked.getAsBoolean();
        } catch (RuntimeException e) {
            return true; // can't tell: behave as locked, nothing is touched
        }
    }

    /** The vault's plain bytes. Never opens while the phone is locked. */
    synchronized Read read() {
        Migration m = migrate();
        if (m == Migration.LOCKED || lockedNow()) return new Read(null, State.LOCKED);
        return m == Migration.DONE ? readWith(NEW_ALIAS, NEW_FILE) : readWith(OLD_ALIAS, OLD_FILE);
    }

    private Read readWith(String alias, String file) {
        if (!files.exists(file)) return new Read(null, State.OK);
        byte[] sealed = files.read(file);
        if (sealed == null) return new Read(null, State.FAILED);
        VaultKeys.Crypt c = keys.open(alias, sealed);
        if (c.ok()) return new Read(c.bytes, State.OK);
        switch (c.problem) {
            case LOCKED:
                return new Read(null, State.LOCKED);
            case UNREADABLE:
                // Never readable again (key lost or invalidated): keep the bytes aside and start empty.
                return setAside(file) ? new Read(null, State.OK) : new Read(null, State.FAILED);
            default:
                return new Read(null, State.FAILED);
        }
    }

    /** Replaces the vault's plain bytes. Refused while the phone is locked. */
    synchronized State write(byte[] plain) {
        Migration m = migrate();
        if (m == Migration.LOCKED || lockedNow()) return State.LOCKED;
        boolean moved = m == Migration.DONE;
        VaultKeys.Crypt c = keys.seal(moved ? NEW_ALIAS : OLD_ALIAS, plain);
        if (!c.ok()) return c.problem == VaultKeys.Problem.LOCKED ? State.LOCKED : State.FAILED;
        return files.writeAtomic(moved ? NEW_FILE : OLD_FILE, c.bytes) ? State.OK : State.FAILED;
    }
}
