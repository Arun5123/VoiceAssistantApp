package com.example.voiceassistant.features.music;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class MusicTrackTest {
    private static MusicTrack t(String title, String artist) {
        return new MusicTrack(1, "content://x/1", title, artist, "", "", "", 200_000);
    }

    @Test
    public void downloadSiteNamesAreRemoved() {
        assertEquals("Katthu Adikkuthu Katthu", t("Katthu Adikkuthu Katthu - MassTamilan.com", "").title);
        assertEquals("Deva, Krishnaraj, K. Subash, Kumar",
                t("x", "Deva, Krishnaraj, K. Subash, Kumar - MassTamilan.com").artist);
        assertEquals("Vaathi Coming", t("Vaathi Coming [Starmusiq.cc]", "").title);
        assertEquals("Rowdy Baby", t("Rowdy Baby (www.isaimini.com)", "").title);
        assertEquals("Kanave Kanave", t("Kanave Kanave | Masstamilan.in | 320kbps", "").title);
        assertEquals("Why This Kolaveri Di", t("Why This Kolaveri Di (128 Kbps)", "").title);
    }

    @Test
    public void normalTitlesAreKept() {
        assertEquals("Mahqa Song", t("Mahqa Song", "").title);
        assertEquals("Mr. Romeo", t("Mr. Romeo", "").title);
        assertEquals("S.P. Balasubrahmanyam", t("x", "S.P. Balasubrahmanyam").artist);
        assertEquals("Unknown song", t(" - MassTamilan.com", "").title);
    }
}
