package com.example.voiceassistant.features.durability;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** The write path must never leave a half-written file, and the previous copy must always be recoverable. */
public class AtomicFileTest {

    @Test
    public void replacesInOneMoveAndKeepsTheOldCopy() throws Exception {
        File dir = Files.createTempDirectory("atomic").toFile();
        try {
            File target = new File(dir, "store.json");
            AtomicFile.write(target, "[1]".getBytes(StandardCharsets.UTF_8));
            assertArrayEquals("[1]".getBytes(StandardCharsets.UTF_8), AtomicFile.read(target));

            AtomicFile.write(target, "[1,2]".getBytes(StandardCharsets.UTF_8));
            assertArrayEquals("[1,2]".getBytes(StandardCharsets.UTF_8), AtomicFile.read(target));
            assertArrayEquals("[1]".getBytes(StandardCharsets.UTF_8), AtomicFile.read(AtomicFile.oldOf(target)));
            assertFalse("temp file left behind", new File(dir, "store.json.tmp").exists());
        } finally {
            BackupArchive.deleteTree(dir);
        }
    }

    @Test
    public void recoversAnEmptyTargetFromTheOldCopy() throws Exception {
        File dir = Files.createTempDirectory("atomic-recover").toFile();
        try {
            File target = new File(dir, "store.json");
            AtomicFile.write(target, "[1]".getBytes(StandardCharsets.UTF_8));
            AtomicFile.write(target, "[1,2]".getBytes(StandardCharsets.UTF_8));
            // A killed write leaves an empty target (or none at all); the .old copy takes its place.
            Files.write(target.toPath(), new byte[0]);
            assertTrue(AtomicFile.recover(target));
            assertArrayEquals("[1]".getBytes(StandardCharsets.UTF_8), AtomicFile.read(target));
        } finally {
            BackupArchive.deleteTree(dir);
        }
    }

    @Test
    public void leavesAHealthyFileAlone() throws Exception {
        File dir = Files.createTempDirectory("atomic-healthy").toFile();
        try {
            File target = new File(dir, "store.json");
            AtomicFile.write(target, "[1]".getBytes(StandardCharsets.UTF_8));
            assertEquals(3, target.length());
            assertFalse(AtomicFile.recover(target));
        } finally {
            BackupArchive.deleteTree(dir);
        }
    }

    @Test
    public void createsMissingFolders() throws Exception {
        File dir = Files.createTempDirectory("atomic-nested").toFile();
        try {
            File target = new File(dir, "a/b/c.json");
            AtomicFile.write(target, "{}".getBytes(StandardCharsets.UTF_8));
            assertTrue(target.isFile());
        } finally {
            BackupArchive.deleteTree(dir);
        }
    }

    @Test
    public void checksumsMatchTheBytes() throws Exception {
        File dir = Files.createTempDirectory("checksum").toFile();
        try {
            File f = new File(dir, "x");
            AtomicFile.write(f, "hello".getBytes(StandardCharsets.UTF_8));
            String sha = StoreChecksum.sha256(f);
            assertEquals("2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824", sha);
            assertTrue(StoreChecksum.matches(f, 5, sha));
            assertFalse(StoreChecksum.matches(f, 6, sha));
            assertFalse(StoreChecksum.matches(f, 5, "00"));
        } finally {
            BackupArchive.deleteTree(dir);
        }
    }
}
