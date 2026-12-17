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
        
        assertNotNull(report);
        assertEquals(2, report.totalRequests);
        assertTrue(report.httpSummary.summary().contains("requests"));
    }
    
    @Test
    public void reportIncludesPerEndpoint() {
        LatencyTracker tracker = LatencyTracker.global();
        tracker.recordHttpRequest("host-a.com", 100);
        tracker.recordHttpRequest("host-b.com", 200);
        
        LatencyTracker.LatencyReport report = tracker.generateReport();
        
        assertTrue(report.endpointSummaries.containsKey("host-a.com"));
        assertTrue(report.endpointSummaries.containsKey("host-b.com"));
    }
    
    @Test
    public void reportTextOutput() {
        LatencyTracker tracker = LatencyTracker.global();
        tracker.recordHttpRequest("api.test", 100);
        tracker.recordVoiceLatency(500);
        
        LatencyTracker.LatencyReport report = tracker.generateReport();
        String text = report.generateTextReport();
        
        assertTrue(text.contains("Latency Report"));
        assertTrue(text.contains("HTTP Requests"));
        assertTrue(text.contains("Voice Responses"));
        assertTrue(text.contains("api.test"));
    }
    
    @Test
    public void endpointTrackerReturnsGlobalForUnknownHost() {
        LatencyTracker tracker = LatencyTracker.global();
        RequestLatency tracker1 = tracker.endpointTracker("unknown.host.com");
        
        // Should return the same global tracker for unknown hosts
        assertEquals(tracker.httpRequestTracker(), tracker1);
    }
    
    @Test
    public void negativeLatencyIsFailure() {
        LatencyTracker tracker = LatencyTracker.global();
        tracker.recordHttpRequest("test.com", -1);
        
        assertEquals(0, tracker.getTotalRequests());
        assertEquals(1, tracker.getTotalFailures());
    }
    
    @Test
    public void excessiveLatencyIsFailure() {
        LatencyTracker tracker = LatencyTracker.global();
        tracker.recordHttpRequest("test.com", 400_000); // over 5 minute max
        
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
        
        // Record an invalid (negative) latency - should not increment totalRequests
        tracker.recordHttpRequest("api.test.com", -100);
        assertEquals(1, tracker.getTotalRequests());
        assertEquals(1, tracker.getTotalFailures());
        
        // Record an invalid (excessive) latency - should not increment totalRequests
        tracker.recordHttpRequest("api.test.com", 400_000);
        assertEquals(1, tracker.getTotalRequests());
        assertEquals(2, tracker.getTotalFailures());
    }
    
    @Test
    public void reportIncludesHttpSummary() {
        LatencyTracker tracker = LatencyTracker.global();
        tracker.recordHttpRequest("http.test.com", 100);
        tracker.recordHttpRequest("http.test.com", 200);
        
        LatencyTracker.LatencyReport report = tracker.generateReport();
        
        assertNotNull(report.httpSummary);
        assertEquals(2, report.httpSummary.count);
    }
    
    @Test
    public void reportIncludesVoiceSummary() {
        LatencyTracker tracker = LatencyTracker.global();
        tracker.recordVoiceLatency(500);
        tracker.recordVoiceLatency(600);
        
        LatencyTracker.LatencyReport report = tracker.generateReport();
        
        assertNotNull(report.voiceSummary);
        assertTrue(report.voiceSummary.count > 0);
    }
    
    @Test
    public void reportTotalFailures() {
        LatencyTracker tracker = LatencyTracker.global();
        tracker.recordHttpRequest("test.com", 100); // success
        tracker.recordHttpRequest("test.com", -1);  // failure
        tracker.recordVoiceLatency(-100);           // failure
        
        LatencyTracker.LatencyReport report = tracker.generateReport();
        
        assertEquals(1, report.totalRequests);
        assertEquals(2, report.totalFailures);
    }
}
