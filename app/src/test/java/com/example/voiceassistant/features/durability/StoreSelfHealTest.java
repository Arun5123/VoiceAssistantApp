package com.example.voiceassistant.features.durability;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** A torn write at any byte never loses the previous good copy (A01). */
public class StoreSelfHealTest {

    @Test
    public void everyTruncationRecoversThePreviousGoodCopy() throws Exception {
        File dir = Files.createTempDirectory("self-heal").toFile();
        try {
            File store = new File(dir, "shared_prefs/feature_lists.xml");
            assertTrue(store.getParentFile().mkdirs());
            byte[] good = "<map><string name=\"a\">1</string></map>".getBytes(StandardCharsets.UTF_8);
            AtomicFile.write(store, good);
            AtomicFile.write(store, (new String(good, StandardCharsets.UTF_8) + " ").getBytes(StandardCharsets.UTF_8));

            for (int keep = 0; keep < good.length; keep++) {
                byte[] torn = new byte[keep];
                System.arraycopy(good, 0, torn, 0, keep);
                Files.write(store.toPath(), torn);
                assertEquals("truncate at " + keep, StoreSelfHeal.Verdict.HEALED, StoreSelfHeal.heal(store));
                assertEquals(new String(good, StandardCharsets.UTF_8), new String(Files.readAllBytes(store.toPath()), StandardCharsets.UTF_8));
            }
            assertEquals(StoreSelfHeal.Verdict.HEALTHY, StoreSelfHeal.heal(store));
        } finally {
            BackupArchive.deleteTree(dir);
        }
    }

    @Test
    public void nothingToRecoverIsReportedNotCrashed() throws Exception {
        File dir = Files.createTempDirectory("self-heal-lost").toFile();
        try {
            File store = new File(dir, "shared_prefs/feature_money.xml");
            assertTrue(store.getParentFile().mkdirs());
            Files.write(store.toPath(), new byte[0]);
            assertEquals(StoreSelfHeal.Verdict.LOST, StoreSelfHeal.heal(store));
            assertEquals(1, StoreSelfHeal.lost(dir).size());
            assertEquals(0, StoreSelfHeal.healPrefs(dir).size());
        } finally {
            BackupArchive.deleteTree(dir);
        }
    }
}
