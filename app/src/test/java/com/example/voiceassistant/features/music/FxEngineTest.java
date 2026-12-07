package com.example.voiceassistant.features.music;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;

import org.junit.Test;

public class FxEngineTest {
    private static final int[] FIVE = {60, 230, 910, 3600, 14000};

    @Test
    public void flatIsZeroForAnyBandCount() {
        assertArrayEquals(new int[3], FxPresets.levels("flat", new int[] {100, 1000, 10000}, -1500, 1500, false));
        assertEquals(0, FxPresets.levels("flat", new int[0], -1500, 1500, false).length);
        assertArrayEquals(new int[2], FxPresets.levels("nonsense", new int[] {200, 5000}, -1500, 1500, false));
    }

    @Test
    public void bassLiftsLowBandsOnly() {
        int[] l = FxPresets.levels("bass", FIVE, -1500, 1500, false);
        assertEquals(600, l[0]);
        assertTrue(l[1] > 0);
        assertEquals(0, l[4]);
    }

    @Test
    public void levelsAreClampedToTheRange() {
        int[] l = FxPresets.levels("kuthu", FIVE, -300, 300, true);
        for (int v : l) assertTrue(v >= -300 && v <= 300);
    }

    @Test
    public void vocalBoostLiftsMidBands() {
        int[] plain = FxPresets.levels("flat", new int[] {250, 2000, 12000}, -1500, 1500, false);
        int[] boosted = FxPresets.levels("flat", new int[] {250, 2000, 12000}, -1500, 1500, true);
        assertEquals(plain[1] + 400, boosted[1]);
        assertTrue(boosted[0] < 400);
        assertEquals(0, boosted[2]);
    }

    @Test
    public void everyPresetWorksWithFiveAndTenBands() {
        for (String n : FxPresets.NAMES) {
            assertEquals(5, FxPresets.levels(n, FIVE, -1500, 1500, false).length);
            assertEquals(10, FxPresets.levels(n, new int[] {31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000}, -1500, 1500, false).length);
        }
    }

    @Test
    public void canonicalNames() {
        assertEquals("tamil melody", FxPresets.canonical("tamil melody"));
        assertEquals("tamil melody", FxPresets.canonical("Tamil"));
        assertEquals("flat", FxPresets.canonical("normal"));
        assertEquals("bass", FxPresets.canonical("bass booster"));
        assertNull(FxPresets.canonical("jazz"));
        assertNull(FxPresets.canonical(null));
    }

    @Test
    public void customKeepsSavedBandsAndPads() {
        FxState f = FxState.defaults().withPreset("custom", new int[] {100, -200});
        assertArrayEquals(new int[] {100, -200, 0}, FxPresets.resolve(f, new int[] {60, 500, 4000}, -1500, 1500));
    }

    @Test
    public void pitchFactor() {
        assertEquals(1f, FxPresets.pitchFactor(0f), 1e-6);
        assertEquals(2f, FxPresets.pitchFactor(12f), 1e-5);
        assertEquals(1.0595f, FxPresets.pitchFactor(1f), 1e-3);
        assertEquals(0.7071f, FxPresets.pitchFactor(-6f), 1e-3);
    }

    @Test
    public void codecRoundTrip() {
        FxState f = new FxState("custom", new int[] {100, -200, 300}, 700, 800, 500, true, -2f, 1.25f, FxState.VOCAL_QUICK_KARAOKE);
        FxState g = FxCodec.decode(FxCodec.encode(f));
        assertEquals("custom", g.preset);
        assertArrayEquals(f.bandsMb, g.bandsMb);
        assertEquals(700, g.bass);
        assertEquals(800, g.virtualizer);
        assertEquals(500, g.loudnessMb);
        assertTrue(g.vocalBoost);
        assertEquals(-2f, g.pitchSemitones, 0f);
        assertEquals(1.25f, g.speed, 0f);
        assertEquals(FxState.VOCAL_QUICK_KARAOKE, g.vocalMode);
    }

    @Test
    public void codecToleratesJunk() {
        FxState d = FxCodec.decode(null);
        assertEquals("flat", d.preset);
        FxState g = FxCodec.decode("garbage\nbass=abc\nspeed=NaN\nbands=1,x,3\nmode=9\npitch=99");
        assertEquals(0, g.bass);
        assertEquals(1f, g.speed, 0f);
        assertArrayEquals(new int[] {1, 0, 3}, g.bandsMb);
        assertEquals(FxState.VOCAL_NORMAL, g.vocalMode);
        assertEquals(6f, g.pitchSemitones, 0f);
        assertEquals("flat", FxCodec.decode(FxCodec.encode(FxState.defaults())).preset);
    }

    @Test
    public void shuffleKeepsAllAndPutsChosenFirst() {
        List<Integer> src = Arrays.asList(1, 2, 3, 4, 5, 6);
        List<Integer> s = MusicQueue.shuffled(src, 3, new Random(7));
        assertEquals(Integer.valueOf(4), s.get(0));
        assertEquals(new HashSet<>(src), new HashSet<>(s));
        assertEquals(6, s.size());
        assertEquals(6, src.size());
        assertEquals(Integer.valueOf(1), src.get(0));
        assertEquals(new ArrayList<>(), MusicQueue.shuffled(new ArrayList<Integer>(), 0, null));
    }

    @Test
    public void nextWithRepeat() {
        // manual skips wrap
        assertEquals(0, MusicQueue.next(2, 3, FxState.REPEAT_OFF, true, false));
        assertEquals(2, MusicQueue.next(0, 3, FxState.REPEAT_OFF, false, false));
        assertEquals(1, MusicQueue.next(0, 3, FxState.REPEAT_ONE, true, false));
        // auto
        assertEquals(1, MusicQueue.next(0, 3, FxState.REPEAT_OFF, true, true));
        assertEquals(-1, MusicQueue.next(2, 3, FxState.REPEAT_OFF, true, true));
        assertEquals(0, MusicQueue.next(2, 3, FxState.REPEAT_ALL, true, true));
        assertEquals(2, MusicQueue.next(2, 3, FxState.REPEAT_ONE, true, true));
        assertEquals(-1, MusicQueue.next(0, 0, FxState.REPEAT_ALL, true, true));
    }

    private static String k(String s, boolean active) {
        FxCommands.Parsed p = FxCommands.parse(s, active);
        return p == null ? null : p.toString();
    }

    @Test
    public void effectPhrases() {
        assertEquals("BASS_ON", k("bass boost on", true));
        assertEquals("BASS_ON", k("Turn on the bass boost", true));
        assertEquals("BASS_OFF", k("bass boost off", true));
        assertEquals("EQ_SET/tamil melody", k("set equalizer to tamil melody", false));
        assertEquals("EQ_SET/flat", k("set the equaliser to flat", true));
        assertEquals("VOCAL_BOOST_ON", k("vocal boost on", true));
        assertEquals("PITCH_UP", k("increase the pitch", true));
        assertEquals("PITCH_DOWN", k("decrease the pitch", true));
        assertEquals("PITCH_RESET", k("reset pitch", true));
        assertEquals("FASTER", k("play faster", true));
        assertEquals("SLOWER", k("play slower", true));
        assertEquals("NORMAL_SPEED", k("normal speed", true));
        assertEquals("SURROUND_ON", k("surround on", true));
        assertEquals("RESET_FX", k("reset sound effects", true));
        assertEquals("REPEAT_ONE", k("repeat this song", true));
        assertEquals("REPEAT_OFF", k("repeat off", true));
        assertEquals("SHUFFLE_ON", k("shuffle on", true));
        assertEquals("SHUFFLE_OFF", k("shuffle off", true));
        assertEquals("SEEK_FORWARD/30s", k("go forward 30 seconds", true));
        assertEquals("SEEK_BACK/10s", k("rewind 10 seconds", true));
        assertEquals("KARAOKE_QUICK", k("karaoke mode on", false));
        assertEquals("KARAOKE_QUICK", k("quick karaoke", false));
        assertEquals("KARAOKE_OFF", k("turn off karaoke", false));
        assertEquals("WHAT_EFFECTS", k("what effects are on", true));
    }

    @Test
    public void effectPhrasesNeedActiveMusicExceptEqAndKaraoke() {
        assertNull(k("bass boost on", false));
        assertNull(k("repeat this song", false));
        assertNull(k("shuffle on", false));
        assertNull(k("play faster", false));
        assertNull(k("rewind 10 seconds", false));
        assertNotNull(k("equalizer bass", false));
        assertNotNull(k("karaoke mode", false));
    }

    @Test
    public void neighboursAreNotMine() {
        for (String s : new String[] {"play bass boosted songs", "turn up the volume", "volume up", "set an alarm for ten",
                "play the radio", "play faster than light", "next song", "pause", "what song is this", "stop", "set equalizer to jazz",
                "go forward", "rewind", "repeat after me", "open youtube", "shuffle the cards"}) {
            assertNull(s, k(s, true));
        }
    }

    @Test
    public void describeLists() {
        assertEquals("No sound effects are on.", FxCommands.describe(FxState.defaults()));
        FxState f = FxState.defaults().withBass(700).withPitch(2f).withSpeed(1.5f);
        assertEquals("On now: bass boost, pitch +2, speed 150 percent.", FxCommands.describe(f));
    }
}
