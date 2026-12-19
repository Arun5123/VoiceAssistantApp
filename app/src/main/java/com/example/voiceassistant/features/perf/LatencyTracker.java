package com.example.voiceassistant.features.perf;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Aggregates latency metrics from various API endpoints and request types.
 * Tracks HTTP request latencies, voice response latencies, and provides aggregated reporting.
 * Thread-safe for concurrent recording and reporting.
 */
public final class LatencyTracker {
    private static final long MAX_MS = 300_000L; // 5 minutes max
    private static final int DEFAULT_RING_SIZE = 500;
    private static final long DEFAULT_WINDOW_MS = 3_600_000L; // 1 hour
    
    private static final LatencyTracker INSTANCE = new LatencyTracker();
    
    private final ConcurrentHashMap<String, RequestLatency> endpointTrackers = new ConcurrentHashMap<>();
    private final RequestLatency globalHttpTracker;
    private final RequestLatency voiceTracker;
    private final AtomicLong totalRequests = new AtomicLong(0);
    private final AtomicLong failedRequests = new AtomicLong(0);
    
    private LatencyTracker() {
        this.globalHttpTracker = new RequestLatency(System::currentTimeMillis, DEFAULT_RING_SIZE, DEFAULT_WINDOW_MS);
        this.voiceTracker = new RequestLatency(System::currentTimeMillis, DEFAULT_RING_SIZE, DEFAULT_WINDOW_MS);
    }
    
    public static LatencyTracker global() {
        return INSTANCE;
    }
    
    /** Get or create a tracker for a specific API endpoint (hostname). */
    public RequestLatency endpoint(String host) {
        return endpointTrackers.computeIfAbsent(host, h -> 
            new RequestLatency(System::currentTimeMillis, DEFAULT_RING_SIZE, DEFAULT_WINDOW_MS));
    }
    
    /**
     * Record an HTTP request latency.
     * @param host The API endpoint hostname
     * @param latencyMs The latency in milliseconds
     */
    public void recordHttpRequest(String host, long latencyMs) {
        RequestLatency.Handle endpointHandle = endpoint(host).start();
        RequestLatency.Handle globalHandle = globalHttpTracker.start();
        if (latencyMs >= 0 && latencyMs <= MAX_MS) {
            totalRequests.incrementAndGet();
            endpointHandle.ok(latencyMs);
            globalHandle.ok(latencyMs);
        } else {
            endpointHandle.fail();
            globalHandle.fail();
            failedRequests.incrementAndGet();
        }
    }
    
    /**
     * Record an HTTP request with start/finish semantics.
     * @param host The API endpoint hostname
     * @return A Handle for endpoint tracker, global tracker is also updated on finish
     */
    public StartHandle startHttpRequest(String host) {
        return new StartHandle(host);
    }
    
    /** Record a voice response latency (from speech end to first reply). */
    public void recordVoiceLatency(long latencyMs) {
        if (latencyMs >= 0 && latencyMs <= MAX_MS) {
            voiceTracker.start().ok(latencyMs);
        } else {
            voiceTracker.start().fail();
        }
    }
    
    /** Record a failed request. */
    public void recordFailure() {
        failedRequests.incrementAndGet();
    }
    
    /** Get the global HTTP request tracker. */
    public RequestLatency httpRequestTracker() {
        return globalHttpTracker;
    }
    
    /** Get the voice response tracker. */
    public RequestLatency voiceRequestTracker() {
        return voiceTracker;
    }
    
    /** Get a specific endpoint's tracker. */
    public RequestLatency endpointTracker(String host) {
        return endpointTrackers.getOrDefault(host, globalHttpTracker);
    }
    
    /** Get all tracked endpoints. */
    public List<String> getEndpoints() {
        return new ArrayList<>(endpointTrackers.keySet());
    }
    
    /** Get total number of HTTP requests recorded. */
    public long getTotalRequests() {
        return totalRequests.get();
    }
    
    /** Get total number of failed requests. */
    public long getTotalFailures() {
        return failedRequests.get();
    }
    
    /** Reset all trackers. */
    public void reset() {
        endpointTrackers.clear();
        globalHttpTracker.reset();
        voiceTracker.reset();
        totalRequests.set(0);
        failedRequests.set(0);
    }
    
    /** Generate a summary report of all latency metrics. */
    public LatencyReport generateReport() {
        return new LatencyReport();
    }
    
    /** Get the global instance for quick access. */
    public static LatencyTracker get() {
        return INSTANCE;
    }
    
    /** Reset the global instance (useful for testing). */
    /**
     * Calculate average latency for a specific action
     * @param actionName the name of the action to calculate for
     * @return average latency in milliseconds, or 0 if no metrics exist
     */
    public double getAverageLatency(String actionName) {
        if (actionName == null) {
            return 0.0;
        }
        RequestLatency latencyTracker = endpointTrackers.get(actionName);
        if (latencyTracker == null) {
            return 0.0;
        }
        double average = latencyTracker.average();
        return (average < 0) ? 0.0 : average;
    }

    public static void resetGlobal() {
        INSTANCE.reset();
    }
    
    /**
     * Handle for recording request completion with endpoint tracking.
     */
    public final class StartHandle {
        private final String host;
        private final RequestLatency.Handle endpointHandle;
        private final RequestLatency.Handle globalHandle;
        private boolean finished;
        
        private StartHandle(String host) {
            this.host = host;
            this.endpointHandle = endpoint(host).start();
            this.globalHandle = globalHttpTracker.start();
        }
        
        /** Record successful completion with latency in milliseconds. */
        public void ok(long latencyMs) {
            if (finished) return;
            finished = true;
            totalRequests.incrementAndGet();
            endpointHandle.ok(latencyMs);
            globalHandle.ok(latencyMs);
        }
        
        /** Record failure (no successful latency measurement). */
        public void fail() {
            if (finished) return;
            finished = true;
            failedRequests.incrementAndGet();
            endpointHandle.fail();
            globalHandle.fail();
        }
    }
    
    /**
     * Report class that holds aggregated latency metrics.
     */
    public final class LatencyReport {
        public final RequestLatencySummary httpSummary;
        public final RequestLatencySummary voiceSummary;
        public final SortedMap<String, RequestLatencySummary> endpointSummaries;
        public final long totalRequests;
        public final long totalFailures;
        
        LatencyReport() {
            this.httpSummary = new RequestLatencySummary(globalHttpTracker);
            this.voiceSummary = new RequestLatencySummary(voiceTracker);
            this.endpointSummaries = new TreeMap<>();
            for (Map.Entry<String, RequestLatency> entry : endpointTrackers.entrySet()) {
                endpointSummaries.put(entry.getKey(), new RequestLatencySummary(entry.getValue()));
            }
            this.totalRequests = LatencyTracker.this.totalRequests.get();
            this.totalFailures = LatencyTracker.this.failedRequests.get();
        }
        
        public String generateTextReport() {
            StringBuilder sb = new StringBuilder();
            sb.append("=== Latency Report ===\n");
            sb.append("HTTP Requests (all endpoints): ").append(httpSummary.summary()).append("\n");
            sb.append("Voice Responses: ").append(voiceSummary.summary()).append("\n");
            sb.append("Total requests: ").append(totalRequests).append(", failed: ").append(totalFailures).append("\n");
            
            if (!endpointSummaries.isEmpty()) {
                sb.append("\n--- Per-Endpoint Latency ---\n");
                for (Map.Entry<String, RequestLatencySummary> e : endpointSummaries.entrySet()) {
                    sb.append(e.getKey()).append(": ").append(e.getValue().summary()).append("\n");
                }
            }
            return sb.toString();
        }
    }
    
    /**
     * Summary of a RequestLatency instance.
     */
    public static final class RequestLatencySummary {
        public final int count;
        public final long medianMs;
        public final long p95Ms;
        public final double averageMs;
        public final long coldStartMs;
        public final int failures;
        
        RequestLatencySummary(RequestLatency tracker) {
            this.count = tracker.count();
            this.medianMs = tracker.percentile(50);
            this.p95Ms = tracker.percentile(95);
            this.averageMs = tracker.average();
            this.coldStartMs = tracker.coldMs();
            this.failures = tracker.failures();
        }
        
        public String summary() {
            if (count == 0 && coldStartMs < 0 && failures == 0) {
                return "No measurements";
            }
            return String.format(Locale.ROOT, "%d requests, median %dms, p95 %dms, avg %.0fms, failures %d",
                count, medianMs, p95Ms, averageMs, failures);
        }
    }
}
