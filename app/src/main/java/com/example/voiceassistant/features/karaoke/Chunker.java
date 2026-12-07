package com.example.voiceassistant.features.karaoke;

import java.util.ArrayList;
import java.util.List;

/** Splits a long song into overlapping chunks for the AI model and joins the results with a linear cross-fade. Pure Java. */
public final class Chunker {
    private Chunker() {
    }

    /** Chunk starts and lengths ({start, length}) covering {@code total} frames; every chunk after the first overlaps by {@code overlap}. */
    public static List<int[]> plan(int total, int chunk, int overlap) {
        List<int[]> out = new ArrayList<>();
        if (total <= 0 || chunk <= overlap || overlap < 0) return out;
        int hop = chunk - overlap;
        for (int s = 0; ; s += hop) {
            int len = Math.min(chunk, total - s);
            out.add(new int[] {s, len});
            if (s + chunk >= total) break;
        }
        return out;
    }

    /** Streaming overlap-add: feed chunks in order, get finished samples back as soon as they are final. */
    public static final class Joiner {
        private final int overlap;
        private float[] tail;

        public Joiner(int overlap) {
            this.overlap = overlap;
        }

        /** Adds the next chunk; returns the samples that are final now (the last chunk returns everything left). */
        public float[] add(float[] chunk, boolean last) {
            int n = chunk.length;
            float[] work = chunk.clone();
            if (tail != null) {
                int o = Math.min(tail.length, n);
                for (int i = 0; i < o; i++) {
                    float rise = (i + 1f) / (o + 1f);
                    work[i] = tail[i] + chunk[i] * rise;
                }
            }
            if (last) {
                tail = null;
                return work;
            }
            int o = Math.min(overlap, n);
            float[] emit = new float[n - o];
            System.arraycopy(work, 0, emit, 0, emit.length);
            float[] t = new float[o];
            for (int i = 0; i < o; i++) {
                float fall = 1f - (i + 1f) / (o + 1f);
                t[i] = work[n - o + i] * fall;
            }
            tail = t;
            return emit;
        }
    }
}
