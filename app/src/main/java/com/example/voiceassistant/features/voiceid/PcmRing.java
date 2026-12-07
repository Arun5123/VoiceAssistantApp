package com.example.voiceassistant.features.voiceid;

/**
 * The last few seconds of 16-bit audio, overwritten as new audio comes in. One thread writes (the
 * microphone), others read a copy. Pure Java (unit-tested).
 */
public final class PcmRing {
    private final short[] buffer;
    private int next;
    private long total;

    public PcmRing(int capacity) {
        buffer = new short[Math.max(1, capacity)];
    }

    public synchronized void write(short[] src, int offset, int length) {
        for (int i = 0; i < length; i++) {
            buffer[next] = src[offset + i];
            next = (next + 1) % buffer.length;
        }
        total += length;
    }

    /** Copy of the newest {@code samples} (fewer when less was written), oldest first. */
    public synchronized short[] latest(int samples) {
        int n = (int) Math.min(Math.min(samples, buffer.length), total);
        short[] out = new short[n];
        int start = Math.floorMod(next - n, buffer.length);
        for (int i = 0; i < n; i++) out[i] = buffer[(start + i) % buffer.length];
        return out;
    }

    /** Everything still held, oldest first. */
    public short[] all() {
        return latest(buffer.length);
    }

    /** Samples written since the start (including those already overwritten). */
    public synchronized long total() {
        return total;
    }

    public synchronized void clear() {
        next = 0;
        total = 0;
    }
}
