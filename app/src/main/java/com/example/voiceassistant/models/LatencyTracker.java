package com.example.voiceassistant.models;

import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Interface for tracking and reporting latency metrics.
 * Implementations should be thread-safe and provide methods to record latency measurements
 * and retrieve aggregated statistics.
 */
public interface LatencyTracker {
    /**
     * Record a latency measurement for a specific action
     * @param actionName the name of the action being measured
     * @param latencyMs the measured latency in milliseconds
     * @param metadata optional additional context information
     */
    void recordLatency(String actionName, long latencyMs, String metadata);

    /**
     * Get all recorded latency metrics
     * @return list of all tracked latency metrics
     */
    List<LatencyMetric> getAllMetrics();

    /**
     * Calculate average latency for a specific action
     * @param actionName the name of the action to calculate for
     * @return average latency in milliseconds, or 0 if no metrics exist
     */
    double getAverageLatency(String actionName);

    /**
     * Calculate the 95th percentile latency for a specific action
     * @param actionName the name of the action to calculate for
     * @return 95th percentile latency in milliseconds, or 0 if no metrics exist
     */
    double getPercentileLatency(String actionName, double percentile);

    /**
     * Get total number of latency measurements recorded
     * @return count of all tracked latency metrics
     */
    long getTotalCount();

    /**
     * Reset all recorded latency metrics
     */
    void reset();
}
