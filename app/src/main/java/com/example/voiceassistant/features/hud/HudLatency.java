package com.example.voiceassistant.features.hud;

import java.util.Arrays;
import java.util.function.LongSupplier;

/**
 * Real latency of the last spoken turn: from the end of the owner's speech to Jarvis's first reply.
 * Typed commands have no end of speech, so they are not measured. No fake numbers: before the first measured turn it shows "--".
 */
public final class HudLatency {
    static final long MAX_MS = 120_000L;

    private final LongSupplier clock;
    private long pendingSince = -1L;
    private volatile long lastMs = -1L;
    
    // Ring buffer for latency measurements
    private final long[] ring;
    private final long[] timestamps;
    private int n, next, failures;
    private long coldMs = -1;
    
    // Configurable parameters
    private final int ringSize;
    private final long windowMs;
    
    // Moving average cache
    private double movingAvg50 = -1;
    private double movingAvg95 = -1;
    /** The shared instance the service and speech processor report to. */
    public static final HudLatency GLOBAL = new HudLatency(System::currentTimeMillis);

    private long trendDirection = 0;

    public HudLatency(LongSupplier clock) {
        this(clock, 500, 3_600_000L); // Default: 500 measurements, 1 hour window
    }

    public HudLatency(LongSupplier clock, int ringSize, long windowMs) {
        this.clock = clock;
        this.ringSize = Math.max(1, ringSize);
        this.windowMs = Math.max(1, windowMs);
        this.ring = new long[this.ringSize];
        this.timestamps = new long[this.ringSize];
    }

    public synchronized void endOfSpeech() {
        pendingSince = clock.getAsLong();
    }

    /** The first reply after the end of speech; later replies of the same turn are ignored. */
    public synchronized void firstReply() {
        if (pendingSince < 0) return;
        long ms = clock.getAsLong() - pendingSince;
        pendingSince = -1L;
        if (ms >= 0 && ms <= MAX_MS) {
            lastMs = ms;
            record(ms, true);
        }
    }

    public synchronized void cancel() {
        pendingSince = -1L;
    }

    public synchronized void record(long ms, boolean ok) {
        if (!ok) {
            failures++;
            return;
        }
        long now = clock.getAsLong();
        ring[next] = ms;
        timestamps[next] = now;
        next = (next + 1) % ring.length;
        if (n < ring.length) n++;
        
        updateTrend();
    }

    public synchronized void recordCold(long ms) {
        if (coldMs < 0) coldMs = ms;
    }

    public synchronized long lastMs() {
        return lastMs;
    }

    public synchronized int count() {
        return n;
    }

    public synchronized int failures() {
        return failures;
    }

    public synchronized long coldMs() {
        return coldMs;
    }

    public synchronized void reset() {
        pendingSince = -1L;
        lastMs = -1L;
        n = 0;
        next = 0;
        failures = 0;
        coldMs = -1;
        movingAvg50 = -1;
        movingAvg95 = -1;
        trendDirection = 0;
    }

    public synchronized long percentile(int p) {
        if (n == 0) return -1;
        long[] c = Arrays.copyOf(ring, n);
        Arrays.sort(c);
        int i = (int) Math.min(n - 1, Math.max(0, (int) Math.ceil(p / 100.0 * n) - 1));
        return c[i];
    }

    public synchronized double average() {
        if (n == 0) return -1;
        long sum = 0;
        for (int i = 0; i < n; i++) {
            sum += ring[i];
        }
        return (double) sum / n;
    }

    public synchronized double stdDev() {
        if (n <= 1) return -1;
        double avg = average();
        double sumSq = 0;
        for (int i = 0; i < n; i++) {
            double diff = ring[i] - avg;
            sumSq += diff * diff;
        }
        return Math.sqrt(sumSq / (n - 1));
    }

    public synchronized int countInWindow() {
        if (n == 0) return 0;
        long now = clock.getAsLong();
        long cutoff = now - windowMs;
        int count = 0;
        for (int i = 0; i < n; i++) {
            int idx = (next - n + i + ringSize) % ringSize;
            if (timestamps[idx] >= cutoff) count++;
        }
        return count;
    }

    public synchronized double averageInWindow() {
        long now = clock.getAsLong();
        long cutoff = now - windowMs;
        long sum = 0;
        int count = 0;
        for (int i = 0; i < n; i++) {
            int idx = (next - n + i + ringSize) % ringSize;
            if (timestamps[idx] >= cutoff) {
                sum += ring[idx];
                count++;
            }
        }
        return count > 0 ? (double) sum / count : -1;
    }

    public synchronized long percentileInWindow(int p) {
        long now = clock.getAsLong();
        long cutoff = now - windowMs;
        int windowCount = 0;
        for (int i = 0; i < n; i++) {
            int idx = (next - n + i + ringSize) % ringSize;
            if (timestamps[idx] >= cutoff) windowCount++;
        }
        if (windowCount == 0) return -1;
        
        long[] windowData = new long[windowCount];
        int wi = 0;
        for (int i = 0; i < n; i++) {
            int idx = (next - n + i + ringSize) % ringSize;
            if (timestamps[idx] >= cutoff) {
                windowData[wi++] = ring[idx];
            }
        }
        Arrays.sort(windowData);
        int idx = (int) Math.min(windowCount - 1, Math.max(0, (int) Math.ceil(p / 100.0 * windowCount) - 1));
        return windowData[idx];
    }

    public synchronized long trendDirection() {
        return trendDirection;
    }

    public synchronized double movingAvg50() {
        return movingAvg50;
    }

    public synchronized double movingAvg95() {
        return movingAvg95;
    }

    private void updateTrend() {
        if (n < 10) {
            movingAvg50 = percentile(50);
            movingAvg95 = percentile(95);
            trendDirection = 0;
            return;
        }
        
        // Compare recent 10 vs previous 10
        int recentCount = Math.min(10, n);
        int prevCount = Math.min(10, n - recentCount);
        
        if (prevCount < 5) {
            movingAvg50 = percentile(50);
            movingAvg95 = percentile(95);
            trendDirection = 0;
            return;
        }
        
        long recentSum = 0, prevSum = 0;
        for (int i = 0; i < recentCount; i++) {
            int idx = (next - 1 - i + ringSize) % ringSize;
            recentSum += ring[idx];
        }
        for (int i = 0; i < prevCount; i++) {
            int idx = (next - 1 - recentCount - i + ringSize) % ringSize;
            prevSum += ring[idx];
        }
        
        double recentAvg = (double) recentSum / recentCount;
        double prevAvg = (double) prevSum / prevCount;
        
        movingAvg50 = percentile(50);
        movingAvg95 = percentile(95);
        
        double change = (recentAvg - prevAvg) / prevAvg;
        if (change < -0.1) trendDirection = 1;      // Improving (>10% better)
        else if (change > 0.1) trendDirection = -1; // Degrading (>10% worse)
        else trendDirection = 0;                    // Stable
    }

    public int getRingSize() {
        return ringSize;
    }

    public long getWindowMs() {
        return windowMs;
    }

    public static String format(long ms) {
        if (ms < 0) return "--";
        if (ms >= 10_000L) return (ms / 1000L) + "s";
        return ms + "ms";
    }

    public synchronized String summary() {
        if (n == 0 && coldMs < 0 && failures == 0) return "No voice response timings measured.";
        String trendStr = "";
        if (trendDirection == 1) trendStr = ", trend: improving";
        else if (trendDirection == -1) trendStr = ", trend: degrading";
        return "Voice response: " + n + " measured, median " + percentile(50) + " ms, slowest 1 in 20 " + percentile(95)
                + " ms, avg " + String.format("%.0f", average()) + " ms, stdDev " + String.format("%.0f", stdDev()) + " ms, first (cold) call " + (coldMs < 0 ? "not measured" : coldMs + " ms") + ", " + failures + " failed" + trendStr + ".";
    }

    public synchronized String detailedSummary() {
        if (n == 0 && coldMs < 0 && failures == 0) return "No voice response timings measured yet.";
        int windowCount = countInWindow();
        return "Voice response:\n" +
               "  All time: " + n + " measured, median " + percentile(50) + " ms, p95 " + percentile(95) + " ms, " +
               "avg " + String.format("%.0f", average()) + " ms, stdDev " + String.format("%.0f", stdDev()) + " ms\n" +
               "  Last " + (windowMs / 60000) + " min: " + windowCount + " measured, " +
               "median " + percentileInWindow(50) + " ms, p95 " + percentileInWindow(95) + " ms, " +
               "avg " + String.format("%.0f", averageInWindow()) + " ms\n" +
               "  Cold start: " + (coldMs < 0 ? "not measured" : coldMs + " ms") + "\n" +
               "  Failures: " + failures +
               (trendDirection == 1 ? " (improving)" : trendDirection == -1 ? " (degrading)" : " (stable)");
    }
}
