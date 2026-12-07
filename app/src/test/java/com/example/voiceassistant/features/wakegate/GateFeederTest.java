package com.example.voiceassistant.features.wakegate;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class GateFeederTest {
    private static final int CHUNK = 1280;

    /** Gate off: every chunk goes straight to the models, the very same array, one at a time: behaviour as before. */
    @Test
    public void gateOffPassesEveryChunkUnchanged() {
        GateFeeder f = new GateFeeder(false, CHUNK);
        short[] pcm = SynthAudioTest.pcm(SynthAudioTest.concat(SynthAudioTest.noise(3, -90, 1), SynthAudioTest.word(-30, 2), SynthAudioTest.noise(3, -90, 3)));
        for (int k = 0; k + CHUNK <= pcm.length; k += CHUNK) {
            short[] chunk = new short[CHUNK];
            System.arraycopy(pcm, k, chunk, 0, CHUNK);
            assertEquals(1, f.offer(chunk, false));
            assertSame(chunk, f.chunk(0));
            assertFalse(f.isCatchUp(0));
        }
        assertEquals(0.0, f.skippedShare(), 0.0);
        assertEquals(f.offered(), f.ran());
    }

    /** Gate on: chunks reach the models in order, none twice, and a reopening catches up the skipped ones. */
    @Test
    public void gateOnRunsChunksInOrderAndCatchesUp() {
        double[] x = SynthAudioTest.noise(40, -70, 4);
        SynthAudioTest.mix(x, SynthAudioTest.word(-35, 5), 6.0);   // gap before: longer than the pre-roll
        SynthAudioTest.mix(x, SynthAudioTest.word(-35, 6), 9.0);   // gap of ~1.5 s after the hangover: shorter than the pre-roll
        SynthAudioTest.mix(x, SynthAudioTest.word(-35, 7), 15.0);
        short[] pcm = SynthAudioTest.pcm(x);
        GateFeeder f = new GateFeeder(true, CHUNK);
        List<Integer> ran = new ArrayList<>();
        short[] chunk = new short[CHUNK];
        int chunks = pcm.length / CHUNK;
        for (int k = 0; k < chunks; k++) {
            System.arraycopy(pcm, k * CHUNK, chunk, 0, CHUNK);
            chunk[0] = (short) k; // tag (sample 0 hardly changes the level)
            int n = f.offer(chunk, false);
            assertTrue(n <= GateFeeder.PRE_ROLL + 1);
            for (int i = 0; i < n; i++) ran.add((int) f.chunk(i)[0]);
            if (n > 0) assertSame(chunk, f.chunk(n - 1));
        }
        for (int i = 1; i < ran.size(); i++) assertTrue("order at " + i, ran.get(i) > ran.get(i - 1));
        // Every chunk of each word (and a little before it) ran.
        for (double w : new double[]{6.0, 9.0, 15.0}) {
            int a = (int) (w * 16000 / CHUNK) - 2;
            int b = (int) ((w + 0.85) * 16000 / CHUNK) + 3;
            for (int k = a; k <= b; k++) assertTrue("chunk " + k + " of the word at " + w + " s", ran.contains(k));
        }
        assertTrue("caught up " + f.replayed(), f.replayed() > 0);
        assertTrue(f.summary(), f.skippedShare() > 0.4); // three sounds in 40 s
    }

    /** force (training, voice check, models not primed) runs the chunk even in silence, with the kept ones first. */
    @Test
    public void forceOpensAndFlushesKeptChunks() {
        GateFeeder f = new GateFeeder(true, CHUNK);
        short[] quiet = SynthAudioTest.pcm(SynthAudioTest.noise(0.08, -80, 8));
        int closedFor = 0;
        for (int k = 0; k < 60; k++) if (f.offer(quiet, false) == 0) closedFor++;
        assertTrue("closed in silence " + closedFor, closedFor > 20);
        int n = f.offer(quiet, true);
        assertEquals(GateFeeder.PRE_ROLL + 1, n);
        assertTrue(f.isCatchUp(0));
        assertFalse(f.isCatchUp(n - 1));
        assertEquals(1, f.offer(quiet, true)); // nothing kept any more
    }

    /** Catch-up after a short closed stretch is whole (exact); after a long one only the last chunks are. */
    @Test
    public void exactScoresAfterShortAndLongGaps() {
        GateFeeder f = new GateFeeder(true, CHUNK);
        short[] quiet = SynthAudioTest.pcm(SynthAudioTest.noise(0.08, -80, 9));
        int closed = 0;
        for (int k = 0; k < 200; k++) if (f.offer(quiet, false) == 0) closed++;
        assertTrue(closed > GateFeeder.PRE_ROLL);
        int n = f.offer(quiet, true);
        assertFalse(f.caughtUpWhole());
        assertFalse(f.exact(0));
        assertFalse(f.exact(GateFeeder.SCORE_SPAN - 2));
        assertTrue(f.exact(GateFeeder.SCORE_SPAN - 1));
        assertTrue(f.exact(n - 1));
        int k = 0;
        while (f.offer(quiet, false) != 0 && k++ < 100) {
            // wait for the hangover to end
        }
        for (int i = 0; i < 5; i++) assertEquals(0, f.offer(quiet, false));
        n = f.offer(quiet, true);
        assertEquals(7, n); // 6 kept + this one
        assertTrue(f.caughtUpWhole());
        for (int i = 0; i < n; i++) assertTrue(f.exact(i));
    }
}
