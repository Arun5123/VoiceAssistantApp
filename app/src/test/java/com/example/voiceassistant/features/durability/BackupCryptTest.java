package com.example.voiceassistant.features.durability;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;

/** Review S2: the backup file is AES-GCM encrypted with a password; wrong passwords and changed bytes are refused. */
public class BackupCryptTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();

    private static final int FAST = 2_000; // low rounds keep the JVM test quick; the file records its own count

    private static byte[] seal(byte[] plain, String password) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        OutputStream sealed = BackupCrypt.encrypting(out, password.toCharArray(), FAST);
        assertNotNull(sealed);
        sealed.write(plain);
        sealed.close();
        return out.toByteArray();
    }

    private static byte[] open(byte[] file, String password) throws IOException {
        InputStream in = BackupCrypt.decrypting(new ByteArrayInputStream(file), password.toCharArray());
        if (in == null) return null;
        try (InputStream s = in) {
            return s.readAllBytes();
        }
    }

    @Test
    public void roundTripsAndHidesThePlainText() throws IOException {
        byte[] plain = "diary: met Ravi at the temple; locker 42".getBytes(StandardCharsets.UTF_8);
        byte[] file = seal(plain, "correct horse");
        assertTrue(BackupCrypt.isEncrypted(file));
        assertFalse(new String(file, StandardCharsets.ISO_8859_1).contains("locker"));
        assertEquals(BackupCrypt.HEADER_BYTES + 1 + 4 + plain.length + 16, file.length); // one final chunk
        assertArrayEquals(plain, open(file, "correct horse"));
    }

    @Test
    public void largeBackupsRoundTripAcrossChunks() throws IOException {
        byte[] plain = new byte[3 * BackupCrypt.CHUNK + 123]; // includes an exact chunk boundary case below
        new java.util.Random(7).nextBytes(plain);
        assertArrayEquals(plain, open(seal(plain, "password1"), "password1"));
        byte[] exact = java.util.Arrays.copyOf(plain, 2 * BackupCrypt.CHUNK);
        assertArrayEquals(exact, open(seal(exact, "password1"), "password1"));
        assertArrayEquals(new byte[0], open(seal(new byte[0], "password1"), "password1"));
    }

    @Test
    public void cutShortFileIsRefused() throws IOException {
        byte[] plain = new byte[2 * BackupCrypt.CHUNK + 10];
        byte[] file = seal(plain, "password1");
        // Drop the final chunk: everything before it is valid, but the end marker is missing.
        int firstTwo = BackupCrypt.HEADER_BYTES + 2 * (1 + 4 + BackupCrypt.CHUNK + 16);
        try {
            open(java.util.Arrays.copyOf(file, firstTwo), "password1");
            fail("a backup without its final chunk must be refused");
        } catch (IOException expected) {
            // cut short
        }
    }

    @Test
    public void twoBackupsOfTheSameDataDiffer() throws IOException {
        byte[] plain = "same".getBytes(StandardCharsets.UTF_8);
        assertFalse(java.util.Arrays.equals(seal(plain, "password1"), seal(plain, "password1")));
    }

    @Test
    public void wrongPasswordIsRefused() throws IOException {
        byte[] file = seal("secret notes".getBytes(StandardCharsets.UTF_8), "password1");
        try {
            byte[] got = open(file, "password2");
            fail("a wrong password must not give data back, got " + (got == null ? "null" : got.length + " bytes"));
        } catch (IOException expected) {
            // GCM tag failure
        }
    }

    @Test
    public void changedCiphertextIsRefused() throws IOException {
        byte[] file = seal("secret notes".getBytes(StandardCharsets.UTF_8), "password1");
        file[file.length - 20] ^= 1;
        try {
            open(file, "password1");
            fail("a changed byte must be refused");
        } catch (IOException expected) {
            // GCM tag failure
        }
    }

    @Test
    public void changedHeaderIsRefused() throws IOException {
        byte[] file = seal("secret notes".getBytes(StandardCharsets.UTF_8), "password1");
        file[BackupCrypt.HEADER_BYTES - 1] ^= 1; // last IV byte
        try {
            byte[] got = open(file, "password1");
            if (got != null) fail("a changed header must be refused");
        } catch (IOException expected) {
            // GCM tag failure
        }
    }

    @Test
    public void absurdIterationCountIsRefusedBeforeWork() throws IOException {
        byte[] file = seal("x".getBytes(StandardCharsets.UTF_8), "password1");
        file[5] = 0x7f; // iterations become ~2 billion
        assertNull(BackupCrypt.decrypting(new ByteArrayInputStream(file), "password1".toCharArray()));
    }

    @Test
    public void shortPasswordsAndPlainZipsAreRejected() {
        assertNull(BackupCrypt.encrypting(new ByteArrayOutputStream(), "short".toCharArray()));
        assertFalse(BackupCrypt.passwordOk(null));
        assertTrue(BackupCrypt.passwordOk("12345678".toCharArray()));
        byte[] zipHead = {'P', 'K', 3, 4};
        assertFalse(BackupCrypt.isEncrypted(zipHead));
        assertFalse(BackupCrypt.isEncrypted(new ByteArrayInputStream(zipHead)));
        assertNull(BackupCrypt.decrypting(new ByteArrayInputStream(zipHead), "password1".toCharArray()));
    }

    @Test
    public void encryptedArchiveVerifiesAndRestores() throws IOException {
        File src = tmp.newFolder("src");
        File note = new File(src, "diary.json");
        Files.write(note.toPath(), "{\"day\":\"good\"}".getBytes(StandardCharsets.UTF_8));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        OutputStream sealed = BackupCrypt.encrypting(out, "password1".toCharArray(), FAST);
        assertNotNull(sealed);
        BackupArchive.write(Collections.singletonList(new BackupArchive.Source(note, "files/diary.json")), sealed);
        sealed.close();
        byte[] file = out.toByteArray();

        assertTrue(BackupArchive.verify(BackupCrypt.decrypting(new ByteArrayInputStream(file), "password1".toCharArray())).ok);
        File data = tmp.newFolder("data");
        BackupArchive.Result r = BackupArchive.restore(data,
                BackupCrypt.decrypting(new ByteArrayInputStream(file), "password1".toCharArray()));
        assertTrue(r.ok);
        assertEquals("{\"day\":\"good\"}", new String(Files.readAllBytes(new File(data, "files/diary.json").toPath()),
                StandardCharsets.UTF_8));
    }
}
