package com.example.voiceassistant.features.perf;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;

public class LatencyTrackerTest {

    @Before
    public void setUp() {
        LatencyTracker.resetGlobal();
    }

    @Test
    public void singletonInstance() {
        LatencyTracker t1 = LatencyTracker.global();
        LatencyTracker t2 = LatencyTracker.get();
        assertEquals(t1, t2);
    }

    @Test
    public void recordsHttpRequestLatency() {
        LatencyTracker tracker = LatencyTracker.global();
        tracker.recordHttpRequest("api.example.com", 150);
        
        assertEquals(1, tracker.getTotalRequests());
        assertEquals(0, tracker.getTotalFailures());
        assertTrue(tracker.httpRequestTracker().count() > 0);
    }

    @Test
    public void recordsPerEndpointLatency() {
        LatencyTracker tracker = LatencyTracker.global();
        tracker.recordHttpRequest("api.example.com", 100);
        tracker.recordHttpRequest("api.example.com", 200);
        tracker.recordHttpRequest("other.host.com", 150);
        
        RequestLatency endpoint1 = tracker.endpointTracker("api.example.com");
        RequestLatency endpoint2 = tracker.endpointTracker("other.host.com");
        
        assertEquals(2, endpoint1.count());
        assertEquals(1, endpoint2.count());
        assertTrue(tracker.getEndpoints().contains("api.example.com"));
        assertTrue(tracker.getEndpoints().contains("other.host.com"));
    }

    @Test
    public void tracksPerEndpointRingBuffer() {
        LatencyTracker tracker = LatencyTracker.global();
        // Record 600 requests to exceed default ring size of 500
        for (int i = 0; i < 600; i++) {
            tracker.recordHttpRequest("api.example.com", 100 + i);
        }
        
        assertEquals(600, tracker.getTotalRequests());
        // Endpoint tracker should have only last 500
        assertEquals(500, tracker.endpointTracker("api.example.com").count());
    }

    @Test
    public void recordsFailedRequest() {
        LatencyTracker tracker = LatencyTracker.global();
        tracker.recordFailure();
        
        assertEquals(0, tracker.getTotalRequests());
        assertEquals(1, tracker.getTotalFailures());
    }

    @Test
    public void startHandleForStartFinishPattern() {
        LatencyTracker tracker = LatencyTracker.global();
        LatencyTracker.StartHandle handle = tracker.startHttpRequest("test.host.com");
        handle.ok(120);
        
        assertEquals(1, tracker.getTotalRequests());
        assertEquals(1, tracker.endpointTracker("test.host.com").count());
    }

    @Test
    public void startHandleRecordsFailure() {
        LatencyTracker tracker = LatencyTracker.global();
        LatencyTracker.StartHandle handle = tracker.startHttpRequest("test.host.com");
        handle.fail();
        
        assertEquals(0, tracker.getTotalRequests());
        assertEquals(1, tracker.getTotalFailures());
    }

    @Test
    public void startHandleCannotBeFinishedTwice() {
        LatencyTracker tracker = LatencyTracker.global();
        LatencyTracker.StartHandle handle = tracker.startHttpRequest("test.host.com");
        handle.ok(120);
        handle.fail(); // should be ignored
        
        assertEquals(1, tracker.getTotalRequests());
        assertEquals(0, tracker.getTotalFailures());
    }

    @Test
    public void recordsVoiceLatency() {
        LatencyTracker tracker = LatencyTracker.global();
        tracker.recordVoiceLatency(800);
        
        assertTrue(tracker.voiceRequestTracker().count() > 0);
    }

    @Test
    public void voiceLatencyOutsideRangeIsFailure() {
        LatencyTracker tracker = LatencyTracker.global();
        tracker.recordVoiceLatency(-100); // negative
        tracker.recordVoiceLatency(500_000); // too large
        
        // Should not crash, just record as failure
        assertEquals(0, tracker.voiceRequestTracker().count());
        assertEquals(2, tracker.voiceRequestTracker().failures());
    }

    @Test
    public void resetClearsAllTrackers() {
        LatencyTracker tracker = LatencyTracker.global();
        tracker.recordHttpRequest("host1.com", 100);
        tracker.recordHttpRequest("host2.com", 200);
        tracker.recordVoiceLatency(300);
        tracker.recordFailure();
        
        tracker.reset();
        
        assertEquals(0, tracker.getTotalRequests());
        assertEquals(0, tracker.getTotalFailures());
        assertEquals(0, tracker.voiceRequestTracker().count());
        assertEquals(0, tracker.httpRequestTracker().count());
    }

    @Test
    public void generateReport() {
        LatencyTracker tracker = LatencyTracker.global();
        tracker.recordHttpRequest("api.example.com", 150);
        tracker.recordHttpRequest("api.example.com", 250);
        tracker.recordVoiceLatency(500);
        
        LatencyTracker.LatencyReport report = tracker.generateReport();
        
        assertTrue(report.httpSummary.count > 0);
        assertTrue(report.voiceSummary.count > 0);
    }

    @Test
    public void reportIncludesPerEndpoint() {
        LatencyTracker tracker = LatencyTracker.global();
        tracker.recordHttpRequest("host-a.com", 100);
        tracker.recordHttpRequest("host-b.com", 200);
        
        LatencyTracker.LatencyReport report = tracker.generateReport();
        
        assertTrue(report.endpointSummaries.containsKey("host-b.com"));
    }

    @Test
    public void reportTextOutput() {
        LatencyTracker tracker = LatencyTracker.global();
        tracker.recordHttpRequest("api.test", 100);
        tracker.recordVoiceLatency(500);
        
        LatencyTracker.LatencyReport report = tracker.generateReport();
        
        assertEquals(0, tracker.getTotalRequests());
        assertEquals(1, tracker.getTotalFailures());
    }

    @Test
    public void recordHttpRequestOnlyCountsSuccess() {
        // Test that recordHttpRequest only increments totalRequests for valid latencies
        LatencyTracker tracker = LatencyTracker.global();
        
        // Record a valid request
        tracker.recordHttpRequest("api.test.com", 150);
        assertEquals(1, tracker.getTotalRequests());
        assertEquals(0, tracker.getTotalFailures());
        
        // Record an invalid request
        tracker.recordHttpRequest("api.test.com", -1);
        assertEquals(1, tracker.getTotalRequests());
        assertEquals(1, tracker.getTotalFailures());
    }

    @Test
    public void reportIncludesHttpSummary() {
        LatencyTracker tracker = LatencyTracker.global();
        tracker.recordHttpRequest("http.test.com", 100);
        tracker.recordHttpRequest("http.test.com", 200);
        
        LatencyTracker.LatencyReport report = tracker.generateReport();
        
        assertEquals(2, report.httpSummary.count);
    }

    @Test
    public void reportIncludesVoiceSummary() {
        LatencyTracker tracker = LatencyTracker.global();
        tracker.recordVoiceLatency(500);
        tracker.recordVoiceLatency(600);
        
        LatencyTracker.LatencyReport report = tracker.generateReport();
        
        assertTrue(report.voiceSummary.count > 0);
    }

    @Test
    public void getAverageLatency_NoMetrics_ReturnsZero() {
        LatencyTracker tracker = LatencyTracker.global();
        assertEquals(0.0, tracker.getAverageLatency("non-existent-action"));
    }

    @Test
    public void getAverageLatency_WithMetrics_ReturnsCorrectAverage() {
        LatencyTracker tracker = LatencyTracker.global();
        tracker.recordHttpRequest("test-action", 100);
        tracker.recordHttpRequest("test-action", 200);
        tracker.recordHttpRequest("test-action", 300);
        assertEquals(200.0, tracker.getAverageLatency("test-action"), 0.01);
    }

    @Test
    public void getAverageLatency_DifferentActions_ReturnsCorrectAverages() {
        LatencyTracker tracker = LatencyTracker.global();
        tracker.recordHttpRequest("action-a", 50);
        tracker.recordHttpRequest("action-a", 150);
        tracker.recordHttpRequest("action-b", 100);
        assertEquals(100.0, tracker.getAverageLatency("action-a"), 0.01);
        assertEquals(100.0, tracker.getAverageLatency("action-b"), 0.01);
    }

    @Test
    public void getAverageLatency_ZeroMetrics_ReturnsZero() {
        LatencyTracker tracker = LatencyTracker.global();
        // No metrics recorded
        assertEquals(0.0, tracker.getAverageLatency("any-action"));
    }

    @Test
    public void getAverageLatency_NonExistentAction_ReturnsZero() {
        LatencyTracker tracker = LatencyTracker.global();
        // Action never recorded
        assertEquals(0.0, tracker.getAverageLatency("non-existent-action"));
    }

    @Test
        LatencyTracker tracker = LatencyTracker.global();
        tracker.recordHttpRequest("single-metric", 150);
        assertEquals(150.0, tracker.getAverageLatency("single-metric"), 0.0);
    }

    @Test
    public void getAverageLatency_TwoMetrics_ReturnsCorrectAverage() {
        LatencyTracker tracker = LatencyTracker.global();
        tracker.recordHttpRequest("two-metrics", 100);
        tracker.recordHttpRequest("two-metrics", 200);
        assertEquals(150.0, tracker.getAverageLatency("two-metrics"), 0.0);
    }

    @Test
    public void getAverageLatency_MultipleMetrics_ReturnsCorrectAverage() {
        LatencyTracker tracker = LatencyTracker.global();
        tracker.recordHttpRequest("multi-metrics", 50);
        tracker.recordHttpRequest("multi-metrics", 150);
        tracker.recordHttpRequest("multi-metrics", 250);
        assertEquals(150.0, tracker.getAverageLatency("multi-metrics"), 0.0);
    }

    @Test
    public void getAverageLatency_ActionWithNoMetrics_ReturnsZero() {
        LatencyTracker tracker = LatencyTracker.global();
        // Action exists but has no metrics
        assertEquals(0.0, tracker.getAverageLatency("no-metrics-action"));
    }

    @Test
    public void getAverageLatency_NullAction_ReturnsZero() {
        LatencyTracker tracker = LatencyTracker.global();
        assertEquals(0.0, tracker.getAverageLatency(null));
    }

    @Test
    public void getAverageLatency_EmptyAction_ReturnsZero() {
        LatencyTracker tracker = LatencyTracker.global();
        assertEquals(0.0, tracker.getAverageLatency(""));
    }

    @Test
    public void getAverageLatency_NoMetrics_ReturnsZero() {
        LatencyTracker tracker = LatencyTracker.global();
        assertEquals(0.0, tracker.getAverageLatency("non-existent-action"));
    }

    @Test
    public void getAverageLatency_WithMetrics_ReturnsCorrectAverage() {
        LatencyTracker tracker = LatencyTracker.global();
        tracker.recordHttpRequest("test-action", 100);
        tracker.recordHttpRequest("test-action", 200);
        tracker.recordHttpRequest("test-action", 300);
        assertEquals(200.0, tracker.getAverageLatency("test-action"), 0.01);
    }

    @Test
    public void getAverageLatency_DifferentActions_ReturnsCorrectAverages() {
        LatencyTracker tracker = LatencyTracker.global();
        tracker.recordHttpRequest("action-a", 50);
        tracker.recordHttpRequest("action-a", 150);
        tracker.recordHttpRequest("action-b", 100);
        assertEquals(100.0, tracker.getAverageLatency("action-a"), 0.01);
        assertEquals(100.0, tracker.getAverageLatency("action-b"), 0.01);
    }

    @Test
    public void getAverageLatency_ZeroMetrics_ReturnsZero() {
        LatencyTracker tracker = LatencyTracker.global();
        // No metrics recorded
        assertEquals(0.0, tracker.getAverageLatency("any-action"));
    }

    @Test
    public void getAverageLatency_NonExistentAction_ReturnsZero() {
        LatencyTracker tracker = LatencyTracker.global();
        // Action never recorded
        assertEquals(0.0, tracker.getAverageLatency("non-existent-action"));
    }
}
