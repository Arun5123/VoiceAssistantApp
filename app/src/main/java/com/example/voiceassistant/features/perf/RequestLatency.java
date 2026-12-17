package com.example.voiceassistant.features.perf;

import java.util.Arrays;
import java.util.Locale;
import java.util.function.LongSupplier;

/**
 * Latency of every HTTP request the app makes: time from starting a request to getting its first byte (or failure).
 * Only real measurements: before the first request it shows "--". A 500-entry ring buffer keeps the last N
 * measurements, with moving averages and a one-hour sliding window for reports.
 */
public final class RequestLatency {
    static final long MAX_MS = 60_000L; // above this, treat the measurement as unusable

    private final LongSupplier clock;
    private final long[] ring;
    private final long[] timestamps;
    private final int ringSize;
    private final long windowMs;
    private int n, next, failures;
    private long coldMs = -1;
    private long lastMs = -1;
    private double movingAvg50 = -1;
    private double movingAvg95 = -1;
    private long trendDirection = 0;

    /** The shared instance every HTTP client reports to. */
    public static final RequestLatency GLOBAL = new RequestLatency(System::currentTimeMillis);

    public RequestLatency(LongSupplier clock) {
        this(clock, 500, 3_600_000L); // 500 measurements, 1 hour window
    }

    public RequestLatency(LongSupplier clock, int ringSize, long windowMs) {
        this.clock = clock;
        this.ringSize = Math.max(1, ringSize);
        this.windowMs = Math.max(1, windowMs);
        this.ring = new long[this.ringSize];
        this.timestamps = new long[this.ringSize];
    }

    /** Call just before the request is sent; returns a handle whose {@link #finish} records the latency. */
    public Handle start() {
        return new Handle(clock.getAsLong());
    }

    /** A single in-flight request: started at {@code startedAt}, finished with {@code ok} in {@code ms}. */
    public final class Handle {
        private final long startedAt;
        private boolean finished;
        Handle(long startedAt) {
            this.startedAt = startedAt;
        }

        /** Record success in {@code ms} (may be negative if clock went backwards -> dropped). */
        public void ok(long ms) {
            if (finished) return;
            finished = true;
            RequestLatency.this.record(ms, true);
        }

        /** Record failure (no usable latency). */
        public void fail() {
            if (finished) return;
            finished = true;
            RequestLatency.this.record(-1L, false);
        }
    }

    private synchronized void record(long ms, boolean ok) {
        if (!ok || ms < 0 || ms > MAX_MS) {
            failures++;
            return;
        }
        long now = clock.getAsLong();
        lastMs = ms;
        ring[next] = ms;
        timestamps[next] = now;
        next = (next + 1) % ring.length;
        if (n < ring.length) n++;
        updateTrend();
    }

    /** Record the first (cold) request latency; later calls ignored. */
    public synchronized void recordCold(long ms) {
        if (coldMs < 0 && ms >= 0 && ms <= MAX_MS) coldMs = ms;
    }

    public synchronized long lastMs() { return lastMs; }

    public synchronized int count() { return n; }
    public synchronized int failures() { return failures; }
    public synchronized long coldMs() { return coldMs; }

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
        for (int i = 0; i < n; i++) sum += ring[i];
        return (double) sum / n;
    }

    public synchronized double stdDev() {
        if (n <= 1) return -1;
        double avg = average();
        double sumSq = 0;
        for (int i = 0; i < n; i++) { double d = ring[i] - avg; sumSq += d * d; }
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
            if (timestamps[idx] >= cutoff) { sum += ring[idx]; count++; }
        }
        return count > 0 ? (double) sum / count : -1;
    }

    public synchronized long percentileInWindow(int p) {
        long now = clock.getAsLong();
        long cutoff = now - windowMs;
        long[] wd = new long[n];
        int wc = 0;
        for (int i = 0; i < n; i++) {
            int idx = (next - n + i + ringSize) % ringSize;
            if (timestamps[idx] >= cutoff) wd[wc++] = ring[idx];
        }
        if (wc == 0) return -1;
        long[] c = Arrays.copyOf(wd, wc);
        Arrays.sort(c);
        int idx = (int) Math.min(wc - 1, Math.max(0, (int) Math.ceil(p / 100.0 * wc) - 1));
        return c[idx];
    }

    public synchronized long trendDirection() { return trendDirection; }
    public synchronized double movingAvg50() { return movingAvg50; }
    public synchronized double movingAvg95() { return movingAvg95; }
    public int getRingSize() { return ringSize; }
    public long getWindowMs() { return windowMs; }

    public synchronized void reset() {
        lastMs = -1; n = 0; next = 0; failures = 0; coldMs = -1;
        movingAvg50 = -1; movingAvg95 = -1; trendDirection = 0;
    }

    private void updateTrend() {
        if (n < 10) { movingAvg50 = percentile(50); movingAvg95 = percentile(95); trendDirection = 0; return; }
        int recentCount = Math.min(10, n);
        int prevCount = Math.min(10, n - recentCount);
        if (prevCount < 5) { movingAvg50 = percentile(50); movingAvg95 = percentile(95); trendDirection = 0; return; }
        long recentSum = 0, prevSum = 0;
        for (int i = 0; i < recentCount; i++) recentSum += ring[(next - 1 - i + ringSize) % ringSize];
        for (int i = 0; i < prevCount; i++) prevSum += ring[(next - 1 - recentCount - i + ringSize) % ringSize];
        double recentAvg = (double) recentSum / recentCount;
        double prevAvg = (double) prevSum / prevCount;
        movingAvg50 = percentile(50);
        movingAvg95 = percentile(95);
        double change = (recentAvg - prevAvg) / prevAvg;
        if (change < -0.1) trendDirection = 1;
        else if (change > 0.1) trendDirection = -1;
        else trendDirection = 0;
    }

    public synchronized String summary() {
        if (n == 0 && coldMs < 0 && failures == 0) return "No HTTP request timings measured.";
        String trendStr = trendDirection == 1 ? ", trend: improving"
                : trendDirection == -1 ? ", trend: degrading" : "";
        return "HTTP requests: " + n + " measured, median " + percentile(50) + " ms, slowest 1 in 20 "
                + percentile(95) + " ms, avg " + String.format(Locale.ROOT, "%.0f", average()) + " ms, stdDev "
                + String.format(Locale.ROOT, "%.0f", stdDev()) + " ms, first (cold) call "
                + (coldMs < 0 ? "not measured" : coldMs + " ms") + ", " + failures + " failed" + trendStr + ".";
    }

    public synchronized String detailedSummary() {
        if (n == 0 && coldMs < 0 && failures == 0) return "No HTTP request timings measured yet.";
        int wc = countInWindow();
        return "HTTP requests:\n"
                + "  All time: " + n + " measured, median " + percentile(50) + " ms, p95 " + percentile(95) + " ms, "
                + "avg " + String.format(Locale.ROOT, "%.0f", average()) + " ms, stdDev " + String.format(Locale.ROOT, "%.0f", stdDev()) + " ms\n"
                + "  Last " + (windowMs / 60000) + " min: " + wc + " measured, median " + percentileInWindow(50) + " ms, p95 " + percentileInWindow(95) + " ms, "
                + "avg " + String.format(Locale.ROOT, "%.0f", averageInWindow()) + " ms\n"
                + "  Cold start: " + (coldMs < 0 ? "not measured" : coldMs + " ms") + "\n"
                + "  Failures: " + failures
                + (trendDirection == 1 ? " (improving)" : trendDirection == -1 ? " (degrading)" : " (stable)");
    }
}
