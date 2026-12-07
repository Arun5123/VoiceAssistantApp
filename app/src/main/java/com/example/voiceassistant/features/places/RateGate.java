package com.example.voiceassistant.features.places;

/**
 * Spaces out requests to one service. Nominatim's usage policy allows at most one request per
 * second from an application, so every Nominatim call passes through one of these.
 */
public final class RateGate {
    public interface Clock {
        long now();

        void sleep(long millis) throws InterruptedException;
    }

    private static final Clock SYSTEM = new Clock() {
        @Override
        public long now() {
            return System.currentTimeMillis();
        }

        @Override
        public void sleep(long millis) throws InterruptedException {
            Thread.sleep(millis);
        }
    };

    private final long intervalMs;
    private final Clock clock;
    private long last = Long.MIN_VALUE / 2;

    public RateGate(long intervalMs) {
        this(intervalMs, SYSTEM);
    }

    RateGate(long intervalMs, Clock clock) {
        this.intervalMs = intervalMs;
        this.clock = clock;
    }

    /** Blocks (background threads only) until a request may be sent; false if interrupted. */
    public synchronized boolean acquire() {
        long wait = last + intervalMs - clock.now();
        if (wait > 0) {
            try {
                clock.sleep(wait);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        last = clock.now();
        return true;
    }
}
