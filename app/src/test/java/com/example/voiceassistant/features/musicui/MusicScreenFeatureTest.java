package com.example.voiceassistant.features.musicui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MusicScreenFeatureTest {
    private final MusicScreenFeature f = new MusicScreenFeature();

    @Test
    public void opensThePlayerScreens() {
        assertTrue(f.matches("open music player"));
        assertTrue(f.matches("open my music player"));
        assertTrue(f.matches("show my music"));
        assertEquals(MusicPlayerActivity.TAB_NOW, MusicScreenFeature.target("open music player"));
        assertEquals(MusicPlayerActivity.TAB_SONGS, MusicScreenFeature.target("open my songs"));
        assertEquals(MusicPlayerActivity.TAB_GROUPS, MusicScreenFeature.target("open play groups"));
        assertEquals(100 + MusicPlayerActivity.TAB_NOW, MusicScreenFeature.target("open equalizer"));
        assertEquals(100 + MusicPlayerActivity.TAB_NOW, MusicScreenFeature.target("show sound settings"));
    }

    @Test
    public void leavesEverythingElseAlone() {
        assertFalse(f.matches("play music"));
        assertFalse(f.matches("play kadhal from workout"));
        assertFalse(f.matches("play my songs"));
        assertFalse(f.matches("open spotify"));
        assertFalse(f.matches("open youtube music"));
        assertFalse(f.matches("open settings"));
        assertFalse(f.matches("open sound settings of the phone settings"));
        assertFalse(f.matches("show my messages"));
        assertFalse(f.matches("open my photos"));
        assertFalse(f.matches(""));
        assertFalse(f.matches(null));
        assertEquals("musicui", f.id());
    }
}
