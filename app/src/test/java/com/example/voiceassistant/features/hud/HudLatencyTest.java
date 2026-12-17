package com.example.voiceassistant.features.hud;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Latency metrics for the voice assistant's speech-to-speech response time. */
public class HudLatencyTest {

    @Test
    public void latencyIsMeasuredFromEndOfSpeechToFirstReplyOnly() {
        long[] now = {1000L};
        HudLatency l = new HudLatency(() -> now[0]);
        l.endOfSpeech();
        now[0] = 1500L; // 500ms elapsed
        l.firstReply();
        assertEquals(500, l.lastMs());
        l.firstReply(); // second reply ignored
        assertEquals(500, l.lastMs());
    }

    @Test
    public void percentileReturnsMinusOneWhenEmpty() {
        HudLatency l = new HudLatency(() -> 0L);
        assertEquals(-1, l.percentile(50));
    }

    @Test
    public void medianTailAndColdAndFailures() {
        HudLatency l = new HudLatency(() -> 0L);
        for (int i = 1; i <= 20; i++) l.record(i * 10L, true);
        l.record(0, false);
        l.recordCold(2400);
        assertEquals(20, l.count()); // 20 measurements recorded
        assertEquals(100, l.percentile(50));
        assertEquals(190, l.percentile(95));
        assertEquals(1, l.failures());
        assertEquals(2400, l.coldMs());
        String s = l.summary();
        assertTrue(s.contains("median 100 ms") && s.contains("190 ms") && s.contains("2400 ms") && s.contains("1 failed"));
    }

    @Test
    public void onlyTheLast500AreKeptInRingBuffer() {
        HudLatency l = new HudLatency(() -> 0L);
        for (int i = 0; i < 800; i++) l.record(i < 300 ? 5000 : 100, true);
        assertEquals(500, l.count()); // Default ring size is 500
        assertEquals(100, l.percentile(95));
    }

    @Test
    public void resetClearsAllMeasurements() {
        HudLatency l = new HudLatency(() -> 0L);
        for (int i = 1; i <= 100; i++) l.record(i * 10L, true);
        l.recordCold(500);
        assertEquals(100, l.count()); // 100 measurements recorded
        assertTrue(l.percentile(50) > 0);  // median should be positive with data
        l.reset();
        assertEquals(0, l.count());
        assertEquals(-1, l.coldMs());
        assertEquals(-1, l.lastMs());
        assertEquals(-1, l.percentile(50));  // after reset, percentile is -1
    }

    @Test
    public void emptyLatencySaysNothingWasMeasured() {
        HudLatency l = new HudLatency(() -> 0L);
        assertEquals(-1, l.percentile(50));
        assertTrue(l.summary().contains("No voice response timings measured"));
    }

    @Test
    public void coldStartOnlyRecordedOnce() {
        HudLatency l = new HudLatency(() -> 0L);
        l.recordCold(500);
        assertEquals(500, l.coldMs());
        l.recordCold(600); // second call ignored
        assertEquals(500, l.coldMs());
    }

    @Test
    public void summaryIncludesAllInformation() {
        HudLatency l = new HudLatency(() -> 0L);
        l.record(100, true);
        l.record(200, true);
        l.record(300, true);
        l.recordCold(1000);
        String s = l.summary();
        assertTrue(s.contains("median 200 ms"));
        assertTrue(s.contains("3 measured"));
        assertTrue(s.contains("1000 ms"));
    }
    
    @Test
    public void customRingSizeAndWindow() {
        HudLatency l = new HudLatency(() -> 0L, 10, 1000);
        assertEquals(10, l.getRingSize());
        assertEquals(1000, l.getWindowMs());
        for (int i = 1; i <= 15; i++) l.record(i * 10L, true);
        assertEquals(10, l.count()); // Only last 10 kept
        assertEquals(100, l.percentile(50)); // Median of 60-150
    }
    
    @Test
    public void averageAndStdDev() {
        HudLatency l = new HudLatency(() -> 0L);
        l.record(100, true);
        l.record(200, true);
        l.record(300, true);
        assertEquals(200.0, l.average(), 0.01);
        assertEquals(Math.sqrt((10000 + 0 + 10000) / 2.0), l.stdDev(), 0.01);
    }
    
    @Test
    public void windowedStatistics() {
        long[] now = {0L};
        HudLatency l = new HudLatency(() -> now[0], 100, 50); // 50ms window
        l.record(100, true);
        now[0] = 30;
        l.record(200, true);
        now[0] = 60; // First measurement now outside window
        l.record(300, true);
        
        assertEquals(3, l.count());
        assertEquals(2, l.countInWindow()); // Only last 2 in window
        assertEquals(250.0, l.averageInWindow(), 0.01);
    }
    
    @Test
    public void windowedPercentiles() {
        long[] now = {0L};
        HudLatency l = new HudLatency(() -> now[0], 100, 50);
        l.record(100, true);
        now[0] = 30;
        l.record(200, true);
        now[0] = 60;
        l.record(300, true);
        
        assertEquals(200, l.percentileInWindow(50));
        assertEquals(300, l.percentileInWindow(95));
    }
    
    @Test
    public void trendTracking() {
        HudLatency l = new HudLatency(() -> 0L);
        // First 10 measurements: high latency
        for (int i = 0; i < 10; i++) l.record(500, true);
        // Next 10 measurements: lower latency (improving)
        for (int i = 0; i < 10; i++) l.record(200, true);
        
        assertEquals(1, l.trendDirection()); // Improving
        
        // Reset and test degrading
        l.reset();
        for (int i = 0; i < 10; i++) l.record(200, true);
        for (int i = 0; i < 10; i++) l.record(500, true);
        
        assertEquals(-1, l.trendDirection()); // Degrading
    }
    
    @Test
    public void movingAverages() {
        HudLatency l = new HudLatency(() -> 0L);
        for (int i = 1; i <= 20; i++) l.record(i * 10L, true);
        
        assertEquals(100.0, l.movingAvg50(), 0.01);
        assertEquals(190.0, l.movingAvg95(), 0.01);
    }
    
    @Test
    public void detailedSummary() {
        HudLatency l = new HudLatency(() -> 0L);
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
}
