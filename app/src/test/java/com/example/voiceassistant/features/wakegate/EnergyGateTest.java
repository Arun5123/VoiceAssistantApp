package com.example.voiceassistant.features.wakegate;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class EnergyGateTest {
    private static int openCount(EnergyGate g, short[] pcm, int fromChunk, int toChunk) {
        int open = 0;
        for (int k = fromChunk; k < toChunk; k++) if (g.offer(pcm, k * 1280, 1280)) open++;
        return open;
    }

    @Test
    public void opensWhileLearningThenClosesInSilence() {
        EnergyGate g = new EnergyGate();
        short[] pcm = SynthAudioTest.pcm(SynthAudioTest.noise(5, -75, 1));
        for (int k = 0; k < EnergyGate.LEARN; k++) assertTrue(g.offer(pcm, k * 1280, 1280));
        int open = openCount(g, pcm, EnergyGate.LEARN, pcm.length / 1280);
        assertTrue("open " + open, open <= EnergyGate.HANGOVER + 2);
        assertFalse(g.isOpen());
    }

    @Test
    public void digitalSilenceIsHandled() {
        EnergyGate g = new EnergyGate();
        short[] zero = new short[1280];
        for (int k = 0; k < 100; k++) g.offer(zero);
        assertFalse(g.isOpen());
        assertTrue(g.offer(SynthAudioTest.pcm(SynthAudioTest.noise(0.08, -60, 2))));
    }

    @Test
    public void steadyFanIsLearnedAndSkipped() {
        EnergyGate g = new EnergyGate();
        short[] quiet = SynthAudioTest.pcm(SynthAudioTest.noise(5, -75, 3));
        openCount(g, quiet, 0, quiet.length / 1280);
        short[] fan = SynthAudioTest.pcm(SynthAudioTest.fan(30, -40, 4));
        int chunks = fan.length / 1280;
        int firstHalf = openCount(g, fan, 0, chunks / 2);
        int secondHalf = openCount(g, fan, chunks / 2, chunks);
        assertTrue("fan opens it at first " + firstHalf, firstHalf > 0);
        assertTrue("then a steady fan is skipped: open " + secondHalf + " of " + (chunks - chunks / 2), secondHalf < chunks / 10);
    }

    @Test
    public void counters() {
        EnergyGate g = new EnergyGate();
        short[] pcm = SynthAudioTest.pcm(SynthAudioTest.noise(5, -75, 5));
        openCount(g, pcm, 0, pcm.length / 1280);
        assertTrue(g.chunks() == pcm.length / 1280);
        assertTrue(g.openChunks() + " of " + g.chunks(), g.openChunks() >= EnergyGate.LEARN && g.openChunks() < g.chunks());
        g.reset();
        assertTrue(g.chunks() == 0 && g.isOpen());
    }
}
