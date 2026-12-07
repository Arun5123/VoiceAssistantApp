package com.example.voiceassistant.features.musicui;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.music.MusicTrack;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class MusicUiLogicTest {
    private static MusicTrack t(long id, String title, String artist, String album) {
        return new MusicTrack(id, "content://m/" + id, title, artist, album, "", "Music", 200_000);
    }

    private static List<MusicTrack> sample() {
        return Arrays.asList(t(1, "Kadhal Sadugudu", "A. R. Rahman, Shreya", "Alaipayuthey"), t(2, "Vaseegara", "Bombay Jayashri", "Minnale"),
                t(3, "Why This Kolaveri", "Dhanush", ""), t(4, "Alaipayuthey", "A. R. Rahman", "Alaipayuthey"));
    }

    @Test
    public void searchMatchesAnyOrderAndFields() {
        assertEquals(2, MusicUiLogic.filter(sample(), "rahman").size());
        assertEquals(1, MusicUiLogic.filter(sample(), "kolaveri why").size());
        assertEquals(4, MusicUiLogic.filter(sample(), "  ").size());
        assertEquals(0, MusicUiLogic.filter(sample(), "zzz").size());
        assertEquals(0, MusicUiLogic.filter(null, "x").size());
    }

    @Test
    public void groupsByArtistAndAlbumWithUnknownLast() {
        List<MusicUiLogic.Bucket> artists = MusicUiLogic.group(sample(), false);
        assertEquals("A. R. Rahman", artists.get(0).name);
        assertEquals(2, artists.get(0).tracks.size());
        List<MusicUiLogic.Bucket> albums = MusicUiLogic.group(sample(), true);
        assertEquals(MusicUiLogic.UNKNOWN_ALBUM, albums.get(albums.size() - 1).name);
        assertEquals(1, MusicUiLogic.filterBuckets(albums, "minnale").size());
    }

    @Test
    public void timeAndSeekMaths() {
        assertEquals("3:07", MusicUiLogic.time(187_000));
        assertEquals("0:00", MusicUiLogic.time(-5));
        assertEquals("1:02:03", MusicUiLogic.time(3_723_000));
        assertEquals(500, MusicUiLogic.seekProgress(100_000, 200_000, 1000));
        assertEquals(0, MusicUiLogic.seekProgress(5, 0, 1000));
        assertEquals(100_000, MusicUiLogic.seekMs(500, 1000, 200_000));
        assertEquals(200_000, MusicUiLogic.seekMs(5000, 1000, 200_000));
    }

    @Test
    public void slidersKeepExactDefaults() {
        assertEquals(24, MusicUiLogic.steps(-6, 6, 0.5f) - 0);
        assertEquals(12, MusicUiLogic.toProgress(0f, -6f, 6f, 0.5f));
        assertEquals(0f, MusicUiLogic.fromProgress(12, -6f, 6f, 0.5f), 0f);
        assertEquals(1.0f, MusicUiLogic.fromProgress(MusicUiLogic.toProgress(1.0f, 0.5f, 2.0f, 0.05f), 0.5f, 2.0f, 0.05f), 0f);
        assertEquals("Normal key", MusicUiLogic.pitchLabel(0));
        assertEquals("+2 semitones", MusicUiLogic.pitchLabel(2));
        assertEquals("-1 semitone", MusicUiLogic.pitchLabel(-1));
        assertEquals("0.75x", MusicUiLogic.speedLabel(0.75f));
        assertEquals("1.0x", MusicUiLogic.speedLabel(1f));
        assertEquals("+3 dB", MusicUiLogic.dbLabel(300));
        assertEquals("3.6 kHz", MusicUiLogic.hzLabel(3600));
        assertEquals("60 Hz", MusicUiLogic.hzLabel(60));
    }

    @Test
    public void presetBandsFitPhoneAndRange() {
        assertArrayEquals(new int[5], MusicUiLogic.presetBandsMb("flat", 5, -1500, 1500));
        int[] bass = MusicUiLogic.presetBandsMb("bass", 5, -1500, 1500);
        assertTrue(bass[0] > bass[4]);
        for (int v : MusicUiLogic.presetBandsMb("kuthu", 8, -1000, 1000)) assertTrue(v >= -1000 && v <= 1000);
        assertEquals(0, MusicUiLogic.presetBandsMb("bass", 0, -1500, 1500).length);
        assertEquals(3, MusicUiLogic.presetBandsMb("night", 3, -1500, 1500).length);
        assertArrayEquals(new int[] {1, 2, 3, 0}, MusicUiLogic.fitBands(new int[] {1, 2, 3}, 4));
        assertArrayEquals(new int[] {1, 2}, MusicUiLogic.fitBands(new int[] {1, 2, 3}, 2));
    }

    @Test
    public void listHelpers() {
        List<MusicTrack> a = sample();
        assertTrue(MusicUiLogic.sameKeys(a, new ArrayList<>(a)));
        assertFalse(MusicUiLogic.sameKeys(a, a.subList(0, 3)));
        assertEquals(Arrays.asList(2, 1, 3), MusicUiLogic.moved(Arrays.asList(1, 2, 3), 1, 0));
        assertEquals(Arrays.asList(1, 2, 3), MusicUiLogic.moved(Arrays.asList(1, 2, 3), 5, 0));
        Set<String> keys = new HashSet<>(Arrays.asList(a.get(3).key(), a.get(0).key()));
        assertEquals(2, MusicUiLogic.selected(a, keys).size());
        assertEquals(a.get(0).key(), MusicUiLogic.selected(a, keys).get(0).key());
        assertEquals(2, MusicUiLogic.indexOf(a, a.get(2)));
        assertEquals(-1, MusicUiLogic.indexOf(a, null));
    }

    @Test
    public void groupNamesAndLines() {
        assertEquals("Workout", MusicUiLogic.cleanGroupName("  Workout ", Arrays.asList("Chill")));
        assertNull(MusicUiLogic.cleanGroupName("workout", Arrays.asList("Workout")));
        assertNull(MusicUiLogic.cleanGroupName("   ", null));
        assertEquals("Workout · 3 of 12", MusicUiLogic.queueLine("Workout", 2, 12));
        assertEquals("Workout", MusicUiLogic.queueLine("Workout", -1, 12));
        assertEquals("Vaseegara · Bombay Jayashri", MusicUiLogic.songLine(sample().get(1)));
        assertEquals("", MusicUiLogic.songLine(null));
    }

    @Test
    public void queueWindowAndRepeatCycle() {
        assertArrayEquals(new int[] {0, 0}, MusicUiLogic.queueWindow(0, -1, 40));
        assertArrayEquals(new int[] {0, 10}, MusicUiLogic.queueWindow(10, 1, 40));
        assertArrayEquals(new int[] {98, 138}, MusicUiLogic.queueWindow(1000, 100, 40));
        assertArrayEquals(new int[] {960, 1000}, MusicUiLogic.queueWindow(1000, 999, 40));
        assertEquals(1, MusicUiLogic.nextRepeat(0));
        assertEquals(2, MusicUiLogic.nextRepeat(1));
        assertEquals(0, MusicUiLogic.nextRepeat(2));
    }

    @Test
    public void visualiserBarsAreBoundedAndCalmWhenEmpty() {
        assertEquals(8, MusicUiLogic.fftBars(null, 8).length);
        byte[] fft = new byte[512];
        for (int i = 2; i < fft.length; i++) fft[i] = (byte) (i % 100);
        for (float v : MusicUiLogic.fftBars(fft, 24)) assertTrue(v >= 0f && v <= 1f);
        float[] s = MusicUiLogic.smooth(new float[] {0f}, new float[] {1f});
        assertTrue(s[0] > 0.5f && s[0] < 1f);
        float[] calm = MusicUiLogic.calmBars(16, 3f, true);
        assertEquals(16, calm.length);
        for (float v : calm) assertTrue(v > 0f && v < 0.5f);
    }
}
