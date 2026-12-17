package com.example.voiceassistant.features.perf;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class RequestLatencyTest {
    @Test
    public void recordsSuccessfulRequests() {
        RequestLatency l = new RequestLatency(() -> 0L);
        RequestLatency.Handle h = l.start();
        h.ok(120);
        assertEquals(1, l.count());
        assertEquals(120, l.lastMs());
        assertEquals(120, l.percentile(50));
    }

    @Test
    public void recordsFailuresWithoutLatency() {
        RequestLatency l = new RequestLatency(() -> 0L);
        RequestLatency.Handle h = l.start();
        h.fail();
        assertEquals(0, l.count());
        assertEquals(1, l.failures());
        assertEquals(-1, l.percentile(50));
    }

    @Test
    public void handleCannotBeFinishedTwice() {
        RequestLatency l = new RequestLatency(() -> 0L);
        RequestLatency.Handle h = l.start();
        h.ok(100);
        h.ok(200); // ignored
        h.fail();  // ignored
        assertEquals(1, l.count());
        assertEquals(0, l.failures());
    }

    @Test
    public void coldStartRecordedOnce() {
        RequestLatency l = new RequestLatency(() -> 0L);
        l.recordCold(400);
        assertEquals(400, l.coldMs());
        l.recordCold(500); // ignored
        assertEquals(400, l.coldMs());
    }

    @Test
    public void negativeOrTooSlowMeasurementsAreFailures() {
        RequestLatency l = new RequestLatency(() -> 0L);
        l.start().ok(-5);   // negative -> dropped as failure
        l.start().ok(70_000); // above MAX_MS -> dropped as failure
        assertEquals(0, l.count());
        assertEquals(2, l.failures());
    }

    @Test
    public void ringBufferKeepsLastN() {
        RequestLatency l = new RequestLatency(() -> 0L, 4, 3_600_000L);
        for (int i = 1; i <= 6; i++) l.start().ok(i * 10L);
        assertEquals(4, l.count());
        assertEquals(40, l.percentile(50)); // p50 of 30,40,50,60
    }

    @Test
    public void emptySaysNothingMeasured() {
        RequestLatency l = new RequestLatency(() -> 0L);
        assertEquals("No HTTP request timings measured.", l.summary());
        assertEquals("No HTTP request timings measured yet.", l.detailedSummary());
    }

    @Test
    public void summaryIncludesAllInformation() {
        RequestLatency l = new RequestLatency(() -> 0L);
        l.start().ok(100);
        l.start().ok(200);
        l.start().ok(300);
        l.recordCold(1000);
        String s = l.summary();
        assertTrue(s.contains("median 200 ms"));
        assertTrue(s.contains("3 measured"));
        assertTrue(s.contains("1000 ms"));
    }

    @Test
    public void windowedStatistics() {
        long[] now = {0L};
        RequestLatency l = new RequestLatency(() -> now[0], 100, 50);
        l.start().ok(100);
        now[0] = 30;
        l.start().ok(200);
        now[0] = 60; // first measurement outside window
        l.start().ok(300);

        assertEquals(3, l.count());
        assertEquals(2, l.countInWindow());
        assertEquals(250.0, l.averageInWindow(), 0.01);
    }

    @Test
    public void averageAndStdDev() {
        RequestLatency l = new RequestLatency(() -> 0L);
        l.start().ok(100);
        l.start().ok(200);
        l.start().ok(300);
        assertEquals(200.0, l.average(), 0.01);
        assertEquals(Math.sqrt((10000 + 0 + 10000) / 2.0), l.stdDev(), 0.01);
    }
}
