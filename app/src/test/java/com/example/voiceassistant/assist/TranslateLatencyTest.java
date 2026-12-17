package com.example.voiceassistant.assist;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.function.LongSupplier;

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
    
    @Test
    public void customRingSizeAndWindow() {
        LanguageTools.Latency l = new LanguageTools.Latency(10, 1000);
        assertEquals(10, l.getRingSize());
        assertEquals(1000, l.getWindowMs());
        for (int i = 1; i <= 15; i++) l.record(i * 10L, true);
        assertEquals(10, l.count()); // Only last 10 kept
        assertEquals(100, l.percentile(50)); // Median of 60-150
    }
    
    @Test
    public void averageAndStdDev() {
        LanguageTools.Latency l = new LanguageTools.Latency();
        l.record(100, true);
        l.record(200, true);
        l.record(300, true);
        assertEquals(200.0, l.average(), 0.01);
        assertEquals(Math.sqrt((10000 + 0 + 10000) / 2.0), l.stdDev(), 0.01);
    }
    
    @Test
    public void windowedStatistics() {
        // Test with controlled clock for deterministic results
        long[] now = {1000L};
        LongSupplier clock = () -> now[0];
        LanguageTools.Latency l = new LanguageTools.Latency(100, 50, clock); // 50ms window
        l.record(100, true); // timestamp 1000
        now[0] = 1020;       // 20ms later - still in window
        l.record(200, true);
        now[0] = 1080;       // 60ms later - first measurement now outside window (1000 + 50 = 1050 cutoff)
        l.record(300, true);
        
        assertEquals(3, l.count()); // All 3 recorded
        assertEquals(2, l.countInWindow()); // Only last 2 in window
        assertEquals(250.0, l.averageInWindow(), 0.01); // (200+300)/2 = 250
        assertEquals(200, l.percentileInWindow(50)); // median of [200, 300]
        assertEquals(300, l.percentileInWindow(95)); // 95th percentile of [200, 300]
    }
    
    @Test
    public void windowedPercentiles() {
        long[] now = {1000L};
        LongSupplier clock = () -> now[0];
        LanguageTools.Latency l = new LanguageTools.Latency(100, 50, clock);
        l.record(100, true); // timestamp 1000
        now[0] = 1020;      // 20ms later
        l.record(200, true);
        now[0] = 1080;      // 60ms later - first outside window
        l.record(300, true);
        
        assertEquals(200, l.percentileInWindow(50));
        assertEquals(300, l.percentileInWindow(95));
    }
    
    @Test
    public void trendTracking() {
        long[] now = {0L};
        LongSupplier clock = () -> now[0];
        LanguageTools.Latency l = new LanguageTools.Latency(100, 3600000, clock);
        // First 10 measurements: high latency
        for (int i = 0; i < 10; i++) {
            l.record(500, true);
            now[0] += 1000; // Advance time
        }
        // Next 10 measurements: lower latency (improving)
        for (int i = 0; i < 10; i++) {
            l.record(200, true);
            now[0] += 1000;
        }
        
        assertEquals(1, l.trendDirection()); // Improving
        
        // Reset and test degrading
        l.reset();
        for (int i = 0; i < 10; i++) {
            l.record(200, true);
            now[0] += 1000;
        }
        for (int i = 0; i < 10; i++) {
            l.record(500, true);
            now[0] += 1000;
        }
        
        assertEquals(-1, l.trendDirection()); // Degrading
    }
    
    @Test
    public void movingAverages() {
        long[] now = {0L};
        LongSupplier clock = () -> now[0];
        LanguageTools.Latency l = new LanguageTools.Latency(100, 3600000, clock);
        for (int i = 1; i <= 20; i++) {
            l.record(i * 10L, true);
            now[0] += 1000;
        }
        
        assertEquals(100.0, l.movingAvg50(), 0.01);
        assertEquals(190.0, l.movingAvg95(), 0.01);
    }
    
    @Test
    public void detailedSummary() {
        LanguageTools.Latency l = new LanguageTools.Latency();
        l.record(100, true);
        l.record(200, true);
        l.record(300, true);
        l.recordCold(1000);
        String s = l.detailedSummary();
        assertTrue(s.contains("All time"));
        assertTrue(s.contains("Last"));
        assertTrue(s.contains("Cold start"));
        assertTrue(s.contains("Failures"));
    }
    
    @Test
    public void resetClearsAllMeasurements() {
        LanguageTools.Latency l = new LanguageTools.Latency();
        for (int i = 1; i <= 100; i++) l.record(i * 10L, true);
        l.recordCold(500);
        assertEquals(50, l.count()); // Default ring size is 50
        assertTrue(l.percentile(50) > 0);  // median should be positive with data
        l.reset();
        assertEquals(0, l.count());
        assertEquals(-1, l.coldMs());
        assertEquals(-1, l.percentile(50));  // after reset, percentile is -1
    }
}
