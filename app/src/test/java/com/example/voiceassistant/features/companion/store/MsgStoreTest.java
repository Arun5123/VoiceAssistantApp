package com.example.voiceassistant.features.companion.store;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

public class MsgStoreTest {
    private static final long DAY = 24 * 3_600_000L;

    private static SecretKey newKey() {
        try {
            KeyGenerator g = KeyGenerator.getInstance("AES");
            g.init(256);
            return g.generateKey();
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private static File tempFile() {
        try {
            return new File(Files.createTempDirectory("companion").toFile(), "msgs.bin");
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private static List<MsgRecord> one(MsgRecord r) {
        return new ArrayList<>(Arrays.asList(r));
    }

    @Test
    public void roundTripThroughAnEncryptedFile() throws Exception {
        SecretKey key = newKey();
        File f = tempFile();
        long[] now = {100 * DAY};
        MsgStore a = new MsgStore(f, new AesSealer(() -> key), () -> now[0]);
        MsgRecord r = new MsgRecord("id1", Source.GMAIL, "me@x.com", "HR", "Offer", "Secret salary 12345", now[0] - 1000, "k", MsgRecord.IMPORTANT);
        assertEquals(1, a.append(one(r), false).size());
        assertEquals(0, a.append(one(new MsgRecord("id2", Source.GMAIL, "me@x.com", "HR", "Offer", "Secret salary 12345", now[0] - 900, "k", 0)), false).size());
        String raw = new String(Files.readAllBytes(f.toPath()), StandardCharsets.ISO_8859_1);
        assertFalse("the file must not hold plain text", raw.contains("Secret") || raw.contains("me@x.com"));
        MsgStore b = new MsgStore(f, new AesSealer(() -> key), () -> now[0]);
        List<MsgRecord> back = b.recent(0);
        assertEquals(1, back.size());
        assertEquals("Secret salary 12345", back.get(0).text);
        assertEquals("me@x.com", back.get(0).account);
        assertEquals(MsgRecord.IMPORTANT, back.get(0).labels);
    }

    @Test
    public void labelsAndForgetPersist() {
        SecretKey key = newKey();
        File f = tempFile();
        long now = 100 * DAY;
        MsgStore a = new MsgStore(f, new AesSealer(() -> key), () -> now);
        MsgRecord r1 = new MsgRecord("a", Source.SMS, "", "X", "X", "one", now - 10, "k1", 0);
        MsgRecord r2 = new MsgRecord("b", Source.SMS, "", "Y", "Y", "two", now - 5, "k2", 0);
        a.append(new ArrayList<>(Arrays.asList(r1, r2)), false);
        a.labelAll(Arrays.asList(r1), MsgRecord.READ, true);
        a.label("b", MsgRecord.DELETED, true);
        MsgStore b = new MsgStore(f, new AesSealer(() -> key), () -> now);
        assertEquals(1, b.recent(0).size());
        assertTrue(b.recent(0).get(0).has(MsgRecord.READ));
        assertEquals(2, b.size());
        b.forgetAll();
        assertEquals(0, new MsgStore(f, new AesSealer(() -> key), () -> now).size());
    }

    @Test
    public void retentionAppliesWhenLoading() {
        SecretKey key = newKey();
        File f = tempFile();
        long[] now = {100 * DAY};
        MsgStore a = new MsgStore(f, new AesSealer(() -> key), () -> now[0]);
        a.append(one(new MsgRecord("a", Source.SMS, "", "X", "X", "old one", now[0] - 20 * DAY, "k", 0)), false);
        assertEquals(1, a.size());
        now[0] += 15 * DAY; // the message is now 35 days old, past the 30-day default (D4 / R9)
        MsgStore b = new MsgStore(f, new AesSealer(() -> key), () -> now[0]);
        assertEquals(0, b.size());
    }

    @Test
    public void theOwnerChosenNumberOfDaysIsUsed() {
        SecretKey key = newKey();
        File f = tempFile();
        long now = 100 * DAY;
        MsgStore s = new MsgStore(f, new AesSealer(() -> key), () -> now, () -> 7);
        s.append(one(new MsgRecord("a", Source.SMS, "", "X", "X", "ten days old", now - 10 * DAY, "k", 0)), false);
        assertEquals(0, s.size());
    }

    @Test
    public void forgetBeforeDeletesTheOldMessagesForGood() {
        SecretKey key = newKey();
        File f = tempFile();
        long now = 100 * DAY;
        MsgStore a = new MsgStore(f, new AesSealer(() -> key), () -> now);
        a.append(new ArrayList<>(Arrays.asList(
                new MsgRecord("a", Source.SMS, "", "X", "X", "old", now - 10 * DAY, "k1", 0),
                new MsgRecord("b", Source.SMS, "", "Y", "Y", "new", now - DAY, "k2", 0))), false);
        assertEquals(1, a.forgetBefore(now - 7 * DAY));
        MsgStore b = new MsgStore(f, new AesSealer(() -> key), () -> now);
        assertEquals(1, b.size());
        assertEquals("new", b.recent(0).get(0).text);
    }

    @Test
    public void aLostKeyStartsEmptyInsteadOfCrashing() {
        File f = tempFile();
        long now = 100 * DAY;
        SecretKey k1 = newKey();
        new MsgStore(f, new AesSealer(() -> k1), () -> now).append(one(new MsgRecord("a", Source.SMS, "", "X", "X", "hello", now, "k", 0)), false);
        SecretKey k2 = newKey();
        MsgStore b = new MsgStore(f, new AesSealer(() -> k2), () -> now);
        assertEquals(0, b.size());
        b.append(one(new MsgRecord("b", Source.SMS, "", "Y", "Y", "fresh", now, "k", 0)), false);
        assertEquals(1, new MsgStore(f, new AesSealer(() -> k2), () -> now).size());
    }

    @Test
    public void noKeyMeansNothingIsWrittenInPlainText() throws Exception {
        File f = tempFile();
        long now = 100 * DAY;
        MsgStore s = new MsgStore(f, new AesSealer(() -> null), () -> now);
        s.append(one(new MsgRecord("a", Source.SMS, "", "X", "X", "private words", now, "k", 0)), false);
        assertFalse(f.exists());
    }
}
