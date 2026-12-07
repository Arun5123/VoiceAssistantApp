package com.example.voiceassistant.features.karaoke;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

/** Runs the AI separation over decoded stereo audio in overlapping chunks and streams the instrumental into a WAV. Pure Java + seam. */
public final class AiPipeline {
    private AiPipeline() {
    }

    public static final int CHUNK_SECONDS = 15;
    public static final int OVERLAP_SECONDS = 1;

    /**
     * @param stereo interleaved 16-bit stereo, {@code count} samples
     * @param progress percent 0..100, called when it changes
     * @return true when the whole song was written
     */
    public static boolean separate(short[] stereo, int count, int rate, StemEngine engine, WavWriter out, IntConsumer progress,
            BooleanSupplier cancelled) {
        int frames = count / 2;
        int chunk = CHUNK_SECONDS * rate;
        int overlap = OVERLAP_SECONDS * rate;
        List<int[]> plan = Chunker.plan(frames, chunk, overlap);
        if (plan.isEmpty()) return false;
        Chunker.Joiner jl = new Chunker.Joiner(overlap);
        Chunker.Joiner jr = new Chunker.Joiner(overlap);
        int lastPct = -1;
        for (int p = 0; p < plan.size(); p++) {
            if (cancelled.getAsBoolean()) return false;
            int start = plan.get(p)[0];
            int len = plan.get(p)[1];
            float[] l = new float[len];
            float[] r = new float[len];
            for (int i = 0; i < len; i++) {
                l[i] = stereo[2 * (start + i)] / 32768f;
                r[i] = stereo[2 * (start + i) + 1] / 32768f;
            }
            float[][] res = engine.instrumental(l, r, rate);
            if (res == null || res.length < 2 || res[0].length != len || res[1].length != len) return false;
            boolean last = p == plan.size() - 1;
            float[] ol = jl.add(res[0], last);
            float[] or = jr.add(res[1], last);
            short[] inter = new short[ol.length * 2];
            for (int i = 0; i < ol.length; i++) {
                inter[2 * i] = WavWriter.toShort(ol[i]);
                inter[2 * i + 1] = WavWriter.toShort(or[i]);
            }
            out.write(inter, inter.length);
            int pct = (p + 1) * 100 / plan.size();
            if (pct != lastPct) {
                lastPct = pct;
                progress.accept(pct);
            }
        }
        return true;
    }
}
