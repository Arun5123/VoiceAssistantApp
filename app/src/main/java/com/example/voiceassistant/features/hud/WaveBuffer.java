package com.example.voiceassistant.features.hud;

/** A fixed ring of recent levels (0..1) that the waveform line is drawn from; pushing never allocates. */
public final class WaveBuffer {
    private final float[] data;
    private int head;

    public WaveBuffer(int size) {
        data = new float[Math.max(8, size)];
    }

    public int size() {
        return data.length;
    }

    public void push(float level) {
        float v = Float.isNaN(level) ? 0f : Math.max(0f, Math.min(1f, level));
        data[head] = v;
        head = (head + 1) % data.length;
    }

    /** 0 = oldest, size-1 = newest. */
    public float get(int i) {
        return data[(head + i) % data.length];
    }

    /** Fades to zero at both ends so the line starts and ends flat. */
    public static float taper(int i, int n) {
        if (n < 2) return 0f;
        float x = (float) i / (n - 1);
        float e = Math.min(x, 1f - x) * 2f; // 0 at edges, 1 in the middle
        return e * e * (3f - 2f * e);
    }

    /** Signed height (-1..1) of point i: level history x taper x a travelling carrier, plus a small idle shimmer. */
    public float height(int i, float t, float shimmer) {
        float carrier = (float) Math.sin(i * 0.9f - t * 14f);
        float jitter = (float) Math.sin(i * 2.3f + t * 5f) * shimmer;
        float v = get(i) * carrier + jitter;
        return Math.max(-1f, Math.min(1f, v)) * taper(i, data.length);
    }
}
