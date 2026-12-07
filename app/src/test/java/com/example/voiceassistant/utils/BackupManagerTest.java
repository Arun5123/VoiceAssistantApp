package com.example.voiceassistant.utils;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BackupManagerTest {
    @Test
    public void restoresOnlyJarvisFiles() {
        assertTrue(BackupManager.isSafeEntry("shared_prefs/feature_money.xml"));
        assertTrue(BackupManager.isSafeEntry("files/voice_notes/note-1.m4a"));
        assertFalse(BackupManager.isSafeEntry("shared_prefs/../../databases/x.db"));
        assertFalse(BackupManager.isSafeEntry("../shared_prefs/x.xml"));
        assertFalse(BackupManager.isSafeEntry("/data/data/other/x.xml"));
        assertFalse(BackupManager.isSafeEntry("databases/x.db"));
        assertFalse(BackupManager.isSafeEntry("shared_prefs/com.google.mlkit.internal.xml"));
        assertFalse(BackupManager.isSafeEntry("shared_prefs/sub/x.xml"));
    }

    @Test
    public void leavesLibraryPreferencesOut() {
        assertTrue(BackupManager.isOwnPrefs("VoiceAssistantPrefs.xml"));
        assertFalse(BackupManager.isOwnPrefs("com.google.mlkit.translate.download_manager.xml"));
        assertFalse(BackupManager.isOwnPrefs("android.app.ActivityThread.IDS.xml"));
    }

    @Test
    public void privateStoresStayOnThePhone() {
        // Review S2: the same list the cloud backup rules used, now applied to the backup file too.
        for (String dir : new String[]{"vault", "ledger", "companion", "sheets", "flight", "logs", "shop-captures"}) {
            assertFalse(dir, BackupManager.includesTopFile(dir));
        }
        assertTrue(BackupManager.includesTopFile("voice_notes"));
        assertTrue(BackupManager.includesTopFile("diary"));
        for (String prefs : new String[]{"feature_shop.xml", "feature_callanswer.xml", "flight.xml", "datareview_private.xml",
                "feature_findphone.xml"}) {
            assertFalse(prefs, BackupManager.includesPrefs(prefs));
        }
        assertTrue(BackupManager.includesPrefs("feature_money.xml"));
        assertFalse(BackupManager.includesPrefs("com.google.mlkit.translate.download_manager.xml"));
    }
}
