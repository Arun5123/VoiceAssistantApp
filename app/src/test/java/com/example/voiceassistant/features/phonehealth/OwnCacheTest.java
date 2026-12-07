package com.example.voiceassistant.features.phonehealth;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Collections;

public class OwnCacheTest {
    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private static File write(File f, int n, long modified) throws IOException {
        f.getParentFile().mkdirs();
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write(new byte[n]);
        }
        f.setLastModified(modified);
        return f;
    }

    @Test
    public void clearsOldFilesKeepsRecentAndKeptFolders() throws IOException {
        long now = System.currentTimeMillis();
        long old = now - 60 * 60_000L;
        File root = tmp.newFolder("cache");
        File a = write(new File(root, "web/a.bin"), 1000, old);
        File b = write(new File(root, "b.bin"), 500, old);
        File recent = write(new File(root, "voice_messages/now.ogg"), 300, now);
        File backup = write(new File(root, "backups/export.json"), 200, old);
        assertEquals(2000, OwnCache.size(root));
        long freed = OwnCache.clear(root, now, Collections.singleton("backups"));
        assertEquals(1500, freed);
        assertFalse(a.exists());
        assertFalse(new File(root, "web").exists());
        assertFalse(b.exists());
        assertTrue(recent.exists());
        assertTrue(backup.exists());
        assertTrue(root.exists());
    }

    @Test
    public void missingFolderIsZero() {
        assertEquals(0, OwnCache.size(new File(tmp.getRoot(), "nope")));
        assertEquals(0, OwnCache.clear(null, 0, Collections.emptySet()));
    }
}
