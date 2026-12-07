package com.example.voiceassistant.assist;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Batch 12, decision 14(4): the latency hook keeps only timings (never text) and reports a median, a slow tail and failures. */
public class TranslateLatencyTest {
    @Test
    public void emptyHookSaysNothingWasMeasured() {
        LanguageTools.Latency l = new LanguageTools.Latency();
        assertEquals(-1, l.percentile(50));
        assertTrue(l.summary(), l.summary().startsWith("No Tamil translations measured"));
    }

    @Test
    public void medianTailColdAndFailures() {
        LanguageTools.Latency l = new LanguageTools.Latency();
        for (int i = 1; i <= 20; i++) l.record(i * 10L, true);
        l.record(0, false);
        l.recordCold(2400);
        assertEquals(20, l.count());
        assertEquals(100, l.percentile(50));
        assertEquals(190, l.percentile(95));
        assertEquals(1, l.failures());
        String s = l.summary();
        assertTrue(s, s.contains("median 100 ms") && s.contains("2400 ms") && s.contains("1 failed"));
    }

    @Test
    public void onlyTheLastFiftyAreKept() {
        LanguageTools.Latency l = new LanguageTools.Latency();
        for (int i = 0; i < 80; i++) l.record(i < 30 ? 5000 : 100, true);
        assertEquals(50, l.count());
        assertEquals(100, l.percentile(95));
    }
}
