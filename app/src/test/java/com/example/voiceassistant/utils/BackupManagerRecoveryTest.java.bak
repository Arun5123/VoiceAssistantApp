package com.example.voiceassistant.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.net.Uri;

import com.example.voiceassistant.features.durability.BackupArchive;
import com.example.voiceassistant.features.durability.BackupCrypt;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;

/** Recovery through BackupManager: correct password restores, wrong password and tampering are refused. */
@RunWith(RobolectricTestRunner.class)
public class BackupManagerRecoveryTest {

    /** Writes an encrypted backup of these sources and returns its bytes (like BackupManager.export does). */
    private static byte[] encryptedBackup(BackupArchive.Source[] sources, String password) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        java.io.OutputStream sealed = BackupCrypt.encrypting(out, password.toCharArray());
        assertNotNull(sealed);
        BackupArchive.write(Arrays.asList(sources), sealed);
        sealed.close();
        return out.toByteArray();
    }

    /** Writes bytes to a file under the app's external files dir and returns a content Uri. */
    private static Uri toContentUri(Context app, byte[] file, String displayName) throws IOException {
        File dir = app.getExternalFilesDir(null);
        assertNotNull(dir);
        File f = new File(dir, displayName);
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write(file);
        }
        return Uri.fromFile(f);
    }

    private static File writeFile(File dir, String name, String content) throws IOException {
        File f = new File(dir, name);
        Files.write(f.toPath(), content.getBytes(StandardCharsets.UTF_8));
        return f;
    }

    @Test
    public void correctPasswordRestoresAndVerifies() throws Exception {
        Context app = RuntimeEnvironment.getApplication();
        File src = new File(app.getNoBackupFilesDir(), "recovery-src");
        assertTrue(src.mkdirs());
        try {
            File note = writeFile(src, "diary.json", "{\"day\":\"good\"}");
            File prefs = new File(src, "shared_prefs");
            assertTrue(prefs.mkdirs());
            File money = writeFile(prefs, "feature_money.xml", "<map><string name=\"k\">v</string></map>");

            BackupArchive.Source[] sources = new BackupArchive.Source[]{
                    new BackupArchive.Source(note, "files/diary.json"),
                    new BackupArchive.Source(money, "shared_prefs/feature_money.xml")};
            byte[] backup = encryptedBackup(sources, "correct horse");

            Uri uri = toContentUri(app, backup, "Jarvis-backup-test.jvbk");

            // Needs a password.
            assertEquals(BackupManager.NEEDS_PASSWORD, BackupManager.restore(app, uri, null));
            assertEquals(BackupManager.NEEDS_PASSWORD, BackupManager.restore(app, uri, new char[0]));

            // Wrong password is refused.
            assertEquals(BackupManager.WRONG_PASSWORD, BackupManager.restore(app, uri, "wrong horse".toCharArray()));

            // Correct password restores and verifies into the app's data dir.
            int restored = BackupManager.restore(app, uri, "correct horse".toCharArray());
            assertTrue(restored > 0);

            File data = app.getDataDir();
            assertEquals("{\"day\":\"good\"}",
                    new String(Files.readAllBytes(new File(data, "files/diary.json").toPath()),
                            StandardCharsets.UTF_8));
            assertEquals("<map><string name=\"k\">v</string></map>",
                    new String(Files.readAllBytes(new File(data, "shared_prefs/feature_money.xml").toPath()),
                            StandardCharsets.UTF_8));
        } finally {
            deleteTree(src);
            deleteTree(new File(app.getDataDir(), "files/diary.json"));
            deleteTree(new File(app.getDataDir(), "shared_prefs/feature_money.xml"));
        }
    }

    @Test
    public void tamperedBackupIsRefused() throws Exception {
        Context app = RuntimeEnvironment.getApplication();
        File src = new File(app.getNoBackupFilesDir(), "tamper-src");
        assertTrue(src.mkdirs());
        try {
            File note = writeFile(src, "diary.json", "{\"day\":\"good\"}");
            byte[] backup = encryptedBackup(
                    new BackupArchive.Source[]{new BackupArchive.Source(note, "files/diary.json")}, "correct horse");

            // Flip a byte in the ciphertext.
            byte[] tampered = backup.clone();
            tampered[tampered.length - 20] ^= 1;

            Uri uri = toContentUri(app, tampered, "Jarvis-backup-tampered.jvbk");

            // Tampering fails archive verification, reported as wrong password.
            assertEquals(BackupManager.WRONG_PASSWORD,
                    BackupManager.restore(app, uri, "correct horse".toCharArray()));
        } finally {
            deleteTree(src);
        }
    }

    @Test
    public void cutShortBackupIsRefused() throws Exception {
        Context app = RuntimeEnvironment.getApplication();
        File src = new File(app.getNoBackupFilesDir(), "short-src");
        assertTrue(src.mkdirs());
        try {
            File note = writeFile(src, "diary.json", "{\"day\":\"good\"}");
            byte[] backup = encryptedBackup(
                    new BackupArchive.Source[]{new BackupArchive.Source(note, "files/diary.json")}, "correct horse");

            // Drop the final byte: the last chunk's GCM tag is now incomplete, so reading fails.
            byte[] cut = Arrays.copyOf(backup, backup.length - 1);

            Uri uri = toContentUri(app, cut, "Jarvis-backup-short.jvbk");

            assertEquals(BackupManager.WRONG_PASSWORD,
                    BackupManager.restore(app, uri, "correct horse".toCharArray()));
        } finally {
            deleteTree(src);
        }
    }

    @Test
    public void staysOnPhoneDataIsNotRestored() throws Exception {
        Context app = RuntimeEnvironment.getApplication();
        File src = new File(app.getNoBackupFilesDir(), "stays-src");
        assertTrue(src.mkdirs());
        try {
            File vault = new File(src, "files/vault");
            assertTrue(vault.mkdirs());
            writeFile(vault, "docs.bin", "STALE");
            File notes = new File(src, "files/notes");
            assertTrue(notes.mkdirs());
            writeFile(notes, "n.txt", "remember the milk");

            byte[] backup = encryptedBackup(new BackupArchive.Source[]{
                    new BackupArchive.Source(new File(vault, "docs.bin"), "files/vault/docs.bin"),
                    new BackupArchive.Source(new File(notes, "n.txt"), "files/notes/n.txt")}, "correct horse");

            Uri uri = toContentUri(app, backup, "Jarvis-backup-stays.jvbk");

            File data = app.getDataDir();
            File liveVault = new File(data, "files/vault/docs.bin");
            assertTrue(liveVault.getParentFile().mkdirs());
            Files.write(liveVault.toPath(), "TODAY".getBytes(StandardCharsets.UTF_8));

            int restored = BackupManager.restore(app, uri, "correct horse".toCharArray());
            assertTrue(restored > 0);

            // The vault from an old backup never overwrites today's copy.
            assertEquals("TODAY", new String(Files.readAllBytes(liveVault.toPath()),
                    StandardCharsets.UTF_8));
            // But the notes file is restored.
            assertEquals("remember the milk",
                    new String(Files.readAllBytes(new File(data, "files/notes/n.txt").toPath()),
                            StandardCharsets.UTF_8));
        } finally {
            deleteTree(src);
            deleteTree(new File(app.getDataDir(), "files/vault/docs.bin"));
            deleteTree(new File(app.getDataDir(), "files/notes/n.txt"));
        }
    }

    private static void deleteTree(File f) {
        if (f == null || !f.exists()) return;
        File[] children = f.listFiles();
        if (children != null) for (File c : children) deleteTree(c);
        f.delete();
    }
}
