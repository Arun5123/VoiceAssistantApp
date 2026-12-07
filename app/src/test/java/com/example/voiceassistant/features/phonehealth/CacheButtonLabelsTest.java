package com.example.voiceassistant.features.phonehealth;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class CacheButtonLabelsTest {

    @Test
    public void storageRowOnSamsungAndStockAndroid() {
        assertTrue(CacheButtonLabels.isStorageRow("Storage"));
        assertTrue(CacheButtonLabels.isStorageRow(" storage "));
        assertTrue(CacheButtonLabels.isStorageRow("1.2 GB used in internal storage"));
        assertTrue(CacheButtonLabels.isStorageRow("356 MB used in internal storage"));
        assertTrue(CacheButtonLabels.isStorageRow("Storage & cache"));
        assertTrue(CacheButtonLabels.isStorageRow("Storage and cache"));
        assertTrue(CacheButtonLabels.isStorageRow("சேமிப்பகம்"));
        assertFalse(CacheButtonLabels.isStorageRow("Mobile data"));
        assertFalse(CacheButtonLabels.isStorageRow("Battery"));
        assertFalse(CacheButtonLabels.isStorageRow("Clear storage"));
        assertFalse(CacheButtonLabels.isStorageRow("Manage storage"));
        assertFalse(CacheButtonLabels.isStorageRow(null));
    }

    @Test
    public void onlyTheExactClearCacheButton() {
        assertTrue(CacheButtonLabels.isClearCache("Clear cache"));
        assertTrue(CacheButtonLabels.isClearCache("CLEAR CACHE"));
        assertTrue(CacheButtonLabels.isClearCache("Clear cache"));
        assertTrue(CacheButtonLabels.isClearCache("தற்காலிகச் சேமிப்பை அழி"));
        assertFalse(CacheButtonLabels.isClearCache("Clear data"));
        assertFalse(CacheButtonLabels.isClearCache("Clear storage"));
        assertFalse(CacheButtonLabels.isClearCache("Clear cache and data"));
        assertFalse(CacheButtonLabels.isClearCache("Clear all data"));
        assertFalse(CacheButtonLabels.isClearCache("Cache"));
        assertFalse(CacheButtonLabels.isClearCache("Uninstall"));
        assertFalse(CacheButtonLabels.isClearCache("Force stop"));
        assertFalse(CacheButtonLabels.isClearCache(""));
        assertFalse(CacheButtonLabels.isClearCache(null));
    }

    @Test
    public void dangerousButtons() {
        for (String s : new String[]{"Clear data", "Clear storage", "Uninstall", "Force stop", "Disable", "Manage storage",
                "Reset app preferences", "Clear all"}) {
            assertTrue(s, CacheButtonLabels.isDangerous(s));
        }
        assertFalse(CacheButtonLabels.isDangerous("Clear cache"));
    }

    @Test
    public void settingsPackages() {
        assertTrue(CacheButtonLabels.isSettingsPackage("com.android.settings"));
        assertFalse(CacheButtonLabels.isSettingsPackage("com.whatsapp"));
        assertFalse(CacheButtonLabels.isSettingsPackage(null));
    }
}
