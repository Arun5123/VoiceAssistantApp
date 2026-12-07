package com.example.voiceassistant.features.vault;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import javax.crypto.AEADBadTagException;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

/** Review S6: the one-time move to the unlocked-only key, with a fake key store and fake files (crash injection). */
public class VaultBoxTest {

    private static final byte[] DOCS = "[{\"type\":\"PAN\",\"number\":\"ABCPK1234F\"}]".getBytes(StandardCharsets.UTF_8);
    private static final byte[] DOCS2 = "[{\"type\":\"PASSPORT\",\"number\":\"Z1234567\"}]".getBytes(StandardCharsets.UTF_8);

    /** Software AES keys by alias; the new alias refuses work while "locked", like setUnlockedDeviceRequired. */
    static final class FakeKeys implements VaultKeys {
        final Map<String, SecretKey> keys = new HashMap<>();
        boolean[] locked;
        Set<String> failSeal = new HashSet<>();
        Set<String> failOpen = new HashSet<>();
        boolean failDelete;
        boolean corruptNextNewSeal;

        FakeKeys(boolean[] locked) {
            this.locked = locked;
        }

        SecretKey make(String alias) {
            try {
                KeyGenerator g = KeyGenerator.getInstance("AES");
                g.init(256);
                SecretKey k = g.generateKey();
                keys.put(alias, k);
                return k;
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }

        private boolean lockedOut(String alias) {
            return VaultBox.NEW_ALIAS.equals(alias) && locked[0];
        }

        @Override
        public boolean exists(String alias) {
            return keys.containsKey(alias);
        }

        @Override
        public Crypt seal(String alias, byte[] plain) {
            if (lockedOut(alias)) return Crypt.fail(Problem.LOCKED);
            if (failSeal.contains(alias)) return Crypt.fail(Problem.FAILED);
            SecretKey k = keys.containsKey(alias) ? keys.get(alias) : make(alias);
            try {
                byte[] out = VaultCipher.seal(k, plain);
                if (corruptNextNewSeal && VaultBox.NEW_ALIAS.equals(alias)) {
                    corruptNextNewSeal = false;
                    out[out.length - 1] ^= 1;
                }
                return Crypt.ok(out);
            } catch (Exception e) {
                return Crypt.fail(VaultKeys.classify(e, locked[0]));
            }
        }

        @Override
        public Crypt open(String alias, byte[] sealed) {
            if (!keys.containsKey(alias)) return Crypt.fail(Problem.UNREADABLE);
            if (lockedOut(alias)) return Crypt.fail(Problem.LOCKED);
            if (failOpen.contains(alias)) return Crypt.fail(Problem.FAILED);
            try {
                return Crypt.ok(VaultCipher.open(keys.get(alias), sealed));
            } catch (Exception e) {
                return Crypt.fail(VaultKeys.classify(e, false));
            }
        }

        @Override
        public boolean delete(String alias) {
            if (failDelete) return false;
            keys.remove(alias);
            return true;
        }
    }

    /** In-memory files; {@code crashOnWrite} makes the write of that name fail (as a crash before rename would). */
    static final class FakeFiles implements VaultFiles {
        final Map<String, byte[]> files = new HashMap<>();
        final Set<String> failWrite = new HashSet<>();
        final Set<String> failRead = new HashSet<>();
        boolean failDelete;
        final StringBuilder log = new StringBuilder();

        @Override
        public boolean exists(String name) {
            return files.containsKey(name);
        }

        @Override
        public byte[] read(String name) {
            if (failRead.contains(name)) return null;
            byte[] b = files.get(name);
            return b == null ? null : b.clone();
        }

        @Override
        public boolean writeAtomic(String name, byte[] bytes) {
            if (failWrite.contains(name)) return false;
            files.put(name, bytes.clone());
            log.append("write ").append(name).append(';');
            return true;
        }

        @Override
        public boolean rename(String from, String to) {
            byte[] b = files.remove(from);
            if (b == null) return false;
            files.put(to, b);
            log.append("rename ").append(from).append(';');
            return true;
        }

        @Override
        public boolean delete(String name) {
            if (failDelete) return false;
            if (files.remove(name) != null) log.append("delete ").append(name).append(';');
            return true;
        }
    }

    private final boolean[] locked = {false};
    private FakeKeys keys;
    private FakeFiles files;
    private VaultBox box;

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Before
    public void setUp() {
        keys = new FakeKeys(locked);
        files = new FakeFiles();
        box = newBox();
    }

    /** A fresh box is what the next app start (after a crash) sees: same keys and files, new process state. */
    private VaultBox newBox() {
        return new VaultBox(keys, files, () -> locked[0], () -> 42L);
    }

    /** The phone before this change: docs.bin sealed with the old (not unlocked-only) key. */
    private void oldVault(byte[] plain) throws Exception {
        files.files.put(VaultBox.OLD_FILE, VaultCipher.seal(keys.make(VaultBox.OLD_ALIAS), plain));
    }

    private void assertMoved(byte[] plain) throws Exception {
        assertTrue(files.exists(VaultBox.MARKER));
        assertFalse(files.exists(VaultBox.OLD_FILE));
        assertFalse(keys.exists(VaultBox.OLD_ALIAS));
        assertArrayEquals(plain, VaultCipher.open(keys.keys.get(VaultBox.NEW_ALIAS), files.files.get(VaultBox.NEW_FILE)));
    }

    // ------------------------------------------------------------------ happy paths

    @Test
    public void movesOldVaultToNewKeyAndRemovesOld() throws Exception {
        oldVault(DOCS);
        assertEquals(VaultBox.Migration.DONE, box.migrate());
        assertMoved(DOCS);
        // order: new copy, then marker, then the old file goes
        String log = files.log.toString();
        assertTrue(log, log.indexOf("write docs2.bin") < log.indexOf("write key2.done"));
        assertTrue(log, log.indexOf("write key2.done") < log.indexOf("delete docs.bin"));
        VaultBox.Read r = box.read();
        assertEquals(VaultBox.State.OK, r.state);
        assertArrayEquals(DOCS, r.plain);
    }

    @Test
    public void freshInstallUsesNewKeyOnly() {
        VaultBox.Read r = box.read();
        assertEquals(VaultBox.State.OK, r.state);
        assertNull(r.plain);
        assertTrue(files.exists(VaultBox.MARKER));
        assertEquals(VaultBox.State.OK, box.write(DOCS));
        assertTrue(files.exists(VaultBox.NEW_FILE));
        assertFalse(files.exists(VaultBox.OLD_FILE));
        assertFalse(keys.exists(VaultBox.OLD_ALIAS));
        assertArrayEquals(DOCS, box.read().plain);
    }

    @Test
    public void oldKeyWithoutFileIsDeleted() {
        keys.make(VaultBox.OLD_ALIAS);
        assertEquals(VaultBox.Migration.DONE, box.migrate());
        assertFalse(keys.exists(VaultBox.OLD_ALIAS));
    }

    @Test
    public void doneIsStableAndWritesGoToNewFile() throws Exception {
        oldVault(DOCS);
        box.migrate();
        assertEquals(VaultBox.State.OK, box.write(DOCS2));
        assertEquals(VaultBox.Migration.DONE, newBox().migrate());
        assertArrayEquals(DOCS2, newBox().read().plain);
        assertFalse(files.exists(VaultBox.OLD_FILE));
    }

    // ------------------------------------------------------------------ locked phone

    @Test
    public void lockedAtStartTouchesNothing() throws Exception {
        oldVault(DOCS);
        byte[] before = files.files.get(VaultBox.OLD_FILE).clone();
        locked[0] = true;
        assertEquals(VaultBox.Migration.LOCKED, box.migrate());
        assertEquals(VaultBox.State.LOCKED, box.read().state);
        assertEquals(VaultBox.State.LOCKED, box.write(DOCS2));
        assertEquals("", files.log.toString());
        assertArrayEquals(before, files.files.get(VaultBox.OLD_FILE));
        assertTrue(keys.exists(VaultBox.OLD_ALIAS));
        // unlocked later: the move happens then
        locked[0] = false;
        assertEquals(VaultBox.Migration.DONE, box.migrate());
        assertMoved(DOCS);
    }

    @Test
    public void lockedAfterMoveRefusesReadsAndWrites() throws Exception {
        oldVault(DOCS);
        box.migrate();
        locked[0] = true;
        VaultBox.Read r = box.read();
        assertEquals(VaultBox.State.LOCKED, r.state);
        assertNull(r.plain);
        assertEquals(VaultBox.State.LOCKED, box.write(DOCS2));
        locked[0] = false;
        assertArrayEquals(DOCS, box.read().plain); // nothing was overwritten
    }

    @Test
    public void hardwareLockMidMoveIsLockedNotLost() throws Exception {
        oldVault(DOCS);
        // the software check says unlocked, but the new key refuses (phone locked a moment later)
        VaultBox raced = new VaultBox(keys, files, () -> false, () -> 42L);
        locked[0] = true;
        assertEquals(VaultBox.Migration.LOCKED, raced.migrate());
        assertFalse(files.exists(VaultBox.MARKER));
        assertTrue(files.exists(VaultBox.OLD_FILE));
        assertTrue(keys.exists(VaultBox.OLD_ALIAS));
        assertEquals(VaultBox.State.LOCKED, raced.read().state);
        locked[0] = false;
        assertEquals(VaultBox.Migration.DONE, raced.migrate());
        assertMoved(DOCS);
    }

    @Test
    public void lockCheckErrorCountsAsLocked() throws Exception {
        oldVault(DOCS);
        VaultBox odd = new VaultBox(keys, files, () -> {
            throw new IllegalStateException("no keyguard");
        }, () -> 42L);
        assertEquals(VaultBox.Migration.LOCKED, odd.migrate());
        assertTrue(files.exists(VaultBox.OLD_FILE));
    }

    // ------------------------------------------------------------------ interrupted moves

    @Test
    public void crashWritingNewCopyKeepsOldAndResumes() throws Exception {
        oldVault(DOCS);
        files.failWrite.add(VaultBox.NEW_FILE);
        assertEquals(VaultBox.Migration.RETRY, box.migrate());
        assertFalse(files.exists(VaultBox.MARKER));
        assertTrue(keys.exists(VaultBox.OLD_ALIAS));
        // the vault still works on the old file meanwhile
        assertArrayEquals(DOCS, box.read().plain);
        files.failWrite.clear();
        assertEquals(VaultBox.Migration.DONE, newBox().migrate());
        assertMoved(DOCS);
    }

    @Test
    public void crashBeforeMarkerRedoesFromOldFile() throws Exception {
        oldVault(DOCS);
        files.failWrite.add(VaultBox.MARKER); // new copy written and verified, then the "crash"
        assertEquals(VaultBox.Migration.RETRY, box.migrate());
        assertTrue(files.exists(VaultBox.NEW_FILE));
        assertTrue(files.exists(VaultBox.OLD_FILE));
        assertTrue(keys.exists(VaultBox.OLD_ALIAS));
        // a save in between goes to the old file, which is still the truth
        assertEquals(VaultBox.State.OK, box.write(DOCS2));
        files.failWrite.clear();
        assertEquals(VaultBox.Migration.DONE, newBox().migrate());
        assertMoved(DOCS2); // the later save survived the move
    }

    @Test
    public void crashAfterMarkerFinishesCleanupNextTime() throws Exception {
        oldVault(DOCS);
        keys.failDelete = true;
        files.failDelete = true;
        assertEquals(VaultBox.Migration.DONE, box.migrate());
        assertTrue(files.exists(VaultBox.OLD_FILE));
        assertTrue(keys.exists(VaultBox.OLD_ALIAS));
        assertArrayEquals(DOCS, box.read().plain); // reads the new file already
        keys.failDelete = false;
        files.failDelete = false;
        assertEquals(VaultBox.Migration.DONE, newBox().migrate());
        assertMoved(DOCS);
    }

    @Test
    public void badVerifyNeverSwitches() throws Exception {
        oldVault(DOCS);
        keys.corruptNextNewSeal = true;
        assertEquals(VaultBox.Migration.RETRY, box.migrate());
        assertFalse(files.exists(VaultBox.MARKER));
        assertTrue(files.exists(VaultBox.OLD_FILE));
        assertTrue(keys.exists(VaultBox.OLD_ALIAS));
        assertEquals(VaultBox.Migration.DONE, box.migrate());
        assertMoved(DOCS);
    }

    @Test
    public void readBackFailureNeverSwitches() throws Exception {
        oldVault(DOCS);
        files.failRead.add(VaultBox.NEW_FILE);
        assertEquals(VaultBox.Migration.RETRY, box.migrate());
        assertFalse(files.exists(VaultBox.MARKER));
        files.failRead.clear();
        assertEquals(VaultBox.Migration.DONE, box.migrate());
        assertMoved(DOCS);
    }

    @Test
    public void newKeyThatCannotBeMadeKeepsVaultWorkingOnOldKey() throws Exception {
        oldVault(DOCS);
        keys.failSeal.add(VaultBox.NEW_ALIAS);
        assertEquals(VaultBox.Migration.RETRY, box.migrate());
        assertArrayEquals(DOCS, box.read().plain);
        assertEquals(VaultBox.State.OK, box.write(DOCS2));
        assertArrayEquals(DOCS2, box.read().plain);
        assertFalse(files.exists(VaultBox.MARKER));
        assertTrue(keys.exists(VaultBox.OLD_ALIAS));
    }

    @Test
    public void oldFileUnreadableForAMomentIsRetried() throws Exception {
        oldVault(DOCS);
        files.failRead.add(VaultBox.OLD_FILE);
        assertEquals(VaultBox.Migration.RETRY, box.migrate());
        keys.failOpen.add(VaultBox.OLD_ALIAS);
        files.failRead.clear();
        assertEquals(VaultBox.Migration.RETRY, box.migrate());
        assertTrue(files.exists(VaultBox.OLD_FILE));
        keys.failOpen.clear();
        assertEquals(VaultBox.Migration.DONE, box.migrate());
        assertMoved(DOCS);
    }

    // ------------------------------------------------------------------ files that can never be opened

    @Test
    public void oldFileWithLostKeyIsSetAsideNotDeleted() throws Exception {
        oldVault(DOCS);
        byte[] sealed = files.files.get(VaultBox.OLD_FILE).clone();
        keys.keys.remove(VaultBox.OLD_ALIAS); // the key went with a reinstall
        assertEquals(VaultBox.Migration.DONE, box.migrate());
        assertArrayEquals(sealed, files.files.get(VaultBox.ASIDE_PREFIX + "42-" + VaultBox.OLD_FILE));
        assertFalse(files.exists(VaultBox.OLD_FILE));
        VaultBox.Read r = box.read();
        assertEquals(VaultBox.State.OK, r.state);
        assertNull(r.plain);
    }

    @Test
    public void damagedOldFileIsSetAside() throws Exception {
        oldVault(DOCS);
        files.files.get(VaultBox.OLD_FILE)[5] ^= 1;
        assertEquals(VaultBox.Migration.DONE, box.migrate());
        assertTrue(files.exists(VaultBox.ASIDE_PREFIX + "42-" + VaultBox.OLD_FILE));
    }

    @Test
    public void newFileWithLostKeyIsSetAsideAndVaultStartsEmpty() throws Exception {
        oldVault(DOCS);
        box.migrate();
        keys.keys.remove(VaultBox.NEW_ALIAS);
        VaultBox.Read r = box.read();
        assertEquals(VaultBox.State.OK, r.state);
        assertNull(r.plain);
        assertNotNull(files.files.get(VaultBox.ASIDE_PREFIX + "42-" + VaultBox.NEW_FILE));
        assertEquals(VaultBox.State.OK, box.write(DOCS2));
        assertArrayEquals(DOCS2, box.read().plain);
    }

    @Test
    public void transientOpenFailureIsFailedNotEmpty() throws Exception {
        oldVault(DOCS);
        box.migrate();
        keys.failOpen.add(VaultBox.NEW_ALIAS);
        assertEquals(VaultBox.State.FAILED, box.read().state);
        assertTrue(files.exists(VaultBox.NEW_FILE));
    }

    // ------------------------------------------------------------------ classify + real files

    @Test
    public void classifySortsFailures() {
        assertEquals(VaultKeys.Problem.LOCKED, VaultKeys.classify(new RuntimeException("x"), true));
        assertEquals(VaultKeys.Problem.UNREADABLE, VaultKeys.classify(new AEADBadTagException("tag"), false));
        assertEquals(VaultKeys.Problem.UNREADABLE,
                VaultKeys.classify(new java.security.GeneralSecurityException(VaultCipher.NOT_A_VAULT_FILE), false));
        assertEquals(VaultKeys.Problem.LOCKED, VaultKeys.classify(new RuntimeException(new UserNotAuthenticatedException()), false));
        assertEquals(VaultKeys.Problem.FAILED, VaultKeys.classify(new java.security.InvalidKeyException("busy"), false));
        assertEquals(VaultKeys.Problem.FAILED, VaultKeys.classify(null, false));
    }

    /** Stands in for android.security.keystore.UserNotAuthenticatedException (matched by simple name). */
    static final class UserNotAuthenticatedException extends java.security.InvalidKeyException {}

    @Test
    public void diskFilesWorkOnARealFolder() throws Exception {
        File dir = new File(tmp.getRoot(), "vault");
        VaultDiskFiles disk = new VaultDiskFiles(dir);
        assertFalse(disk.exists("a"));
        assertNull(disk.read("a"));
        assertTrue(disk.writeAtomic("a", DOCS));
        assertArrayEquals(DOCS, disk.read("a"));
        assertFalse(new File(dir, "a.tmp").exists());
        assertTrue(disk.rename("a", "b"));
        assertFalse(disk.exists("a"));
        assertTrue(disk.delete("b"));
        assertTrue(disk.delete("never-there"));
    }

    @Test
    public void wholeMoveOnRealFiles() throws Exception {
        File dir = new File(tmp.getRoot(), "vault");
        VaultDiskFiles disk = new VaultDiskFiles(dir);
        disk.writeAtomic(VaultBox.OLD_FILE, VaultCipher.seal(keys.make(VaultBox.OLD_ALIAS), DOCS));
        VaultBox real = new VaultBox(keys, disk, () -> locked[0], () -> 7L);
        assertArrayEquals(DOCS, real.read().plain);
        assertTrue(new File(dir, VaultBox.MARKER).isFile());
        assertFalse(new File(dir, VaultBox.OLD_FILE).exists());
        assertTrue(new File(dir, VaultBox.NEW_FILE).isFile());
    }
}
