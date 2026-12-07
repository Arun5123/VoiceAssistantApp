package com.example.voiceassistant.features.durability;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** A backup is only a backup if it verifies; a restore replaces nothing unless every byte matches (A01). */
public class BackupArchiveTest {

    @Test
    public void roundTripVerifiesAndRestoresWithAnOldCopy() throws Exception {
        File src = Files.createTempDirectory("backup-src").toFile();
        File dest = Files.createTempDirectory("backup-dest").toFile();
        try {
            File prefs = new File(src, "shared_prefs");
            assertTrue(prefs.mkdirs());
            File a = new File(prefs, "feature_lists.xml");
            Files.write(a.toPath(), "<map><string name=\"k\">v</string></map>".getBytes(StandardCharsets.UTF_8));
            File notes = new File(src, "files/notes");
            assertTrue(notes.mkdirs());
            File n = new File(notes, "n.txt");
            Files.write(n.toPath(), "remember the milk".getBytes(StandardCharsets.UTF_8));

            List<BackupArchive.Source> sources = new ArrayList<>();
            sources.add(new BackupArchive.Source(a, "shared_prefs/feature_lists.xml"));
            sources.add(new BackupArchive.Source(n, "files/notes/n.txt"));
            byte[] zip = BackupArchive.toBytes(sources);

            BackupArchive.Result verified = BackupArchive.verify(new ByteArrayInputStream(zip));
            assertTrue(verified.problems.toString(), verified.ok);
            assertEquals(2, verified.files);

            // The destination already holds an older copy; restore must keep it as .old.
            File live = new File(dest, "shared_prefs/feature_lists.xml");
            assertTrue(live.getParentFile().mkdirs());
            Files.write(live.toPath(), "OLD".getBytes(StandardCharsets.UTF_8));

            BackupArchive.Result restored = BackupArchive.restore(dest, new ByteArrayInputStream(zip));
            assertTrue(restored.problems.toString(), restored.ok);
            assertEquals(2, restored.files);
            assertEquals("<map><string name=\"k\">v</string></map>", read(live));
            assertEquals("remember the milk", read(new File(dest, "files/notes/n.txt")));
            assertEquals("OLD", read(AtomicFile.oldOf(live)));
            assertFalse(new File(dest, ".restore-tmp").exists());
        } finally {
            BackupArchive.deleteTree(src);
            BackupArchive.deleteTree(dest);
        }
    }

    /** Batch 16 (S6 follow-up): an old backup that still holds the vault never overwrites today's vault; the rest restores. */
    @Test
    public void anOldBackupNeverOverwritesStayOnPhoneData() throws Exception {
        File src = Files.createTempDirectory("backup-src").toFile();
        File dest = Files.createTempDirectory("backup-dest").toFile();
        try {
            File vault = new File(src, "files/vault");
            assertTrue(vault.mkdirs());
            File v = new File(vault, "docs.bin");
            Files.write(v.toPath(), "STALE".getBytes(StandardCharsets.UTF_8));
            File notes = new File(src, "files/notes");
            assertTrue(notes.mkdirs());
            File n = new File(notes, "n.txt");
            Files.write(n.toPath(), "remember the milk".getBytes(StandardCharsets.UTF_8));
            File prefs = new File(src, "shared_prefs");
            assertTrue(prefs.mkdirs());
            File fp = new File(prefs, "feature_findphone.xml");
            Files.write(fp.toPath(), "<map/>".getBytes(StandardCharsets.UTF_8));

            List<BackupArchive.Source> sources = new ArrayList<>();
            sources.add(new BackupArchive.Source(v, "files/vault/docs.bin"));
            sources.add(new BackupArchive.Source(n, "files/notes/n.txt"));
            sources.add(new BackupArchive.Source(fp, "shared_prefs/feature_findphone.xml"));
            byte[] zip = BackupArchive.toBytes(sources);

            File liveVault = new File(dest, "files/vault/docs.bin");
            assertTrue(liveVault.getParentFile().mkdirs());
            Files.write(liveVault.toPath(), "TODAY".getBytes(StandardCharsets.UTF_8));

            BackupArchive.Result restored = BackupArchive.restore(dest, new ByteArrayInputStream(zip));
            assertTrue(restored.problems.toString(), restored.ok);
            assertEquals(1, restored.files);
            assertEquals("TODAY", read(liveVault));
            assertEquals("remember the milk", read(new File(dest, "files/notes/n.txt")));
            assertFalse(new File(dest, "shared_prefs/feature_findphone.xml").exists());
        } finally {
            BackupArchive.deleteTree(src);
            BackupArchive.deleteTree(dest);
        }
    }

    @Test
    public void refusesAnEntryThatDoesNotMatchTheManifest() throws Exception {
        File src = Files.createTempDirectory("backup-tamper").toFile();
        File dest = Files.createTempDirectory("backup-tamper-dest").toFile();
        try {
            File a = new File(src, "feature_lists.xml");
            Files.write(a.toPath(), "GOOD".getBytes(StandardCharsets.UTF_8));
            List<BackupArchive.Source> sources = new ArrayList<>();
            sources.add(new BackupArchive.Source(a, "shared_prefs/feature_lists.xml"));
            byte[] good = BackupArchive.toBytes(sources);

            String manifest = readManifest(good);
            byte[] tampered = zipWith("shared_prefs/feature_lists.xml", "EVIL", manifest);

            BackupArchive.Result verified = BackupArchive.verify(new ByteArrayInputStream(tampered));
            assertFalse(verified.ok);
            assertTrue(verified.problems.toString(),
                    verified.problems.contains("checksum mismatch: shared_prefs/feature_lists.xml"));

            File live = new File(dest, "shared_prefs/feature_lists.xml");
            assertTrue(live.getParentFile().mkdirs());
            Files.write(live.toPath(), "KEEP".getBytes(StandardCharsets.UTF_8));
            BackupArchive.Result restored = BackupArchive.restore(dest, new ByteArrayInputStream(tampered));
            assertFalse(restored.ok);
            assertEquals(0, restored.files);
            assertEquals("KEEP", read(live));
        } finally {
            BackupArchive.deleteTree(src);
            BackupArchive.deleteTree(dest);
        }
    }

    @Test
    public void refusesAnArchiveWithNoManifest() throws Exception {
        byte[] zip = zipWith("shared_prefs/feature_lists.xml", "X", null);
        BackupArchive.Result r = BackupArchive.verify(new ByteArrayInputStream(zip));
        assertFalse(r.ok);
        assertTrue(r.problems.toString(), r.firstProblem().contains("MANIFEST"));
    }

    @Test
    public void refusesUnsafeEntries() throws Exception {
        Map<String, String> entries = new LinkedHashMap<>();
        entries.put("../escape.xml", "x");
        byte[] zip = zipWith(entries, "0000\t1\t../escape.xml\n");
        BackupArchive.Result r = BackupArchive.verify(new ByteArrayInputStream(zip));
        assertFalse(r.ok);
        assertTrue(r.problems.toString(), r.firstProblem().contains("unsafe entry"));
        assertFalse(BackupArchive.isSafeEntry("../escape.xml"));
        assertFalse(BackupArchive.isSafeEntry("shared_prefs/com.google.x.xml"));
        assertTrue(BackupArchive.isSafeEntry("files/voice_notes/a.m4a"));
    }

    @Test
    public void anEmptyArchiveIsNotABackup() throws Exception {
        BackupArchive.Result r = BackupArchive.verify(new ByteArrayInputStream(zipWith(new LinkedHashMap<>(), "\n")));
        assertFalse(r.ok);
        assertEquals(0, r.files);
    }

    private static String readManifest(byte[] zip) throws Exception {
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            ZipEntry e;
            while ((e = in.getNextEntry()) != null) {
                if (BackupArchive.MANIFEST.equals(e.getName())) {
                    return new String(in.readAllBytes(), StandardCharsets.UTF_8);
                }
            }
        }
        throw new IllegalStateException("no manifest");
    }

    private static byte[] zipWith(String name, String content, String manifest) throws Exception {
        Map<String, String> one = new LinkedHashMap<>();
        one.put(name, content);
        return zipWith(one, manifest);
    }

    private static byte[] zipWith(Map<String, String> entries, String manifest) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (Map.Entry<String, String> e : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(e.getKey()));
                zip.write(e.getValue().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
            if (manifest != null) {
                zip.putNextEntry(new ZipEntry(BackupArchive.MANIFEST));
                zip.write(manifest.getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return out.toByteArray();
    }

    private static String read(File f) throws Exception {
        return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
    }
}
