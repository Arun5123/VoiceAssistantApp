package com.example.voiceassistant.features.wakegate;

/**
 * Wake-word energy gate (meeting 2026-12-02, action 6): decides, for each 80 ms chunk of microphone audio, whether it is
 * worth running the wake-word models on it. Clear silence and steady noise (a fan, an AC) close the gate; anything that
 * rises above the room's noise floor opens it. Pure Java, no allocation per chunk.
 *
 * <p>Built to fail open: when in doubt the gate is open, which only costs battery. It never decides that something was
 * not "Hey Jarvis"; it only skips audio that is clearly no louder than the room. {@link GateFeeder} adds the catch-up
 * replay that makes a late opening lossless.
 *
 * <ul>
 *   <li>Level: the loudest and the quietest 20 ms sub-frame of the chunk (dB below full scale, DC removed).</li>
 *   <li>Noise floor: follows the chunk's mean level; falls fast, rises slowly, but quickly when the level has been steady
 *   for 2 s (steady noise is not speech).</li>
 *   <li>Opens when the loudest sub-frame is {@link #OPEN_DB} above the floor, or above the quietest the room has been in
 *   the last ~10 s (so soft speech right after a loud noise still opens it).</li>
 *   <li>Re-learns (stays open ~1 s) when the room suddenly gets much quieter, and stays open {@link #HANGOVER} chunks
 *   after the last loud chunk so the end of "Jarvis" and the scores after it are always run.</li>
 * </ul>
 */
public final class EnergyGate {
    /** Sub-frame length: 20 ms at 16 kHz. */
    static final int SUB = 320;
    /** Open margin over the noise floor, in dB. */
    static final float OPEN_DB = 6f;
    /** Chunks the gate stays open after the last loud chunk (1.2 s at 80 ms). */
    static final int HANGOVER = 15;
    /** Chunks the gate stays open at start and after a sudden drop, while it learns the room (about 1 s). */
    static final int LEARN = 12;
    /** A drop of this many dB below the floor means "the noise just stopped": re-learn. */
    static final float DROP_DB = 12f;
    /** Steady-noise window (2 s) and the spread under which the level counts as steady. */
    static final int STEADY_CHUNKS = 25;
    static final float STEADY_DB = 3f;
    /** Floor rise per chunk: normal (speech must not lift it) and when the level is steady. */
    static final float RISE_SLOW = 0.05f;
    static final float RISE_STEADY = 0.5f;
    /** Floor fall: share of the gap closed per chunk. */
    static final float FALL = 0.5f;
    /** Long memory of the quiet room: {@link #BLOCKS} blocks of {@link #BLOCK} chunks (2 s each, 10 s in all). */
    static final int BLOCK = 25;
    static final int BLOCKS = 5;
    /** Lowest level used, so digital silence does not give minus infinity. */
    static final float MIN_DB = -100f;

    private float floor = 0f;
    private int learnLeft = LEARN;
    private int hangLeft;
    private boolean open = true;
    private final float[] recent = new float[STEADY_CHUNKS];
    private int recentNext;
    private int recentCount;
    private final float[] blockMin = new float[BLOCKS];
    private int blockIndex;
    private int inBlock;
    private int blocksFilled;
    private final float[] level = new float[3];
    private float lastMax = MIN_DB;
    private float lastMean = MIN_DB;

    // Counters (for logs and the clip check).
    private long chunks;
    private long openChunks;

    public EnergyGate() {
        java.util.Arrays.fill(blockMin, 0f);
    }

    /** Feeds one chunk; true when it should go to the wake-word models. */
    public boolean offer(short[] pcm, int offset, int length) {
        measure(pcm, offset, length);
        chunks++;
        float max = lastMax;
        float mean = lastMean;
        trackSteady(max);
        float longQuiet = longQuiet();

        boolean loud;
        if (learnLeft > 0) {
            // Learning the room: open, and take the quietest level seen as the floor.
            floor = chunks == 1 ? mean : Math.min(floor, mean);
            learnLeft--;
            loud = true;
        } else {
            loud = max > floor + OPEN_DB || (blocksFilled > 0 && max > longQuiet + OPEN_DB);
            if (mean < floor - DROP_DB) {
                learnLeft = LEARN - 1; // the noise just stopped: open while the floor settles
                floor = mean;
                loud = true;
            } else if (mean < floor) {
                floor += (mean - floor) * FALL;
            } else {
                float rise = steady() ? RISE_STEADY : RISE_SLOW;
                floor = Math.min(mean, floor + rise);
            }
        }
        trackLongQuiet(mean);
        if (loud) hangLeft = HANGOVER;
        else if (hangLeft > 0) hangLeft--;
        open = loud || hangLeft > 0;
        if (open) openChunks++;
        return open;
    }

    public boolean offer(short[] pcm) {
        return offer(pcm, 0, pcm.length);
    }

    public boolean isOpen() {
        return open;
    }

    /** The current noise floor (dBFS). */
    public float floorDb() {
        return floor;
    }

    /** Loudest 20 ms sub-frame of the last chunk (dBFS). */
    public float lastMaxDb() {
        return lastMax;
    }

    public long chunks() {
        return chunks;
    }

    public long openChunks() {
        return openChunks;
    }

    /** Starts over (a new listening session). */
    public void reset() {
        floor = 0f;
        learnLeft = LEARN;
        hangLeft = 0;
        open = true;
        recentNext = recentCount = 0;
        java.util.Arrays.fill(blockMin, 0f);
        blockIndex = inBlock = blocksFilled = 0;
        chunks = openChunks = 0;
    }

    /** Level of the loudest and quietest 20 ms sub-frame, DC removed. */
    private void measure(short[] pcm, int offset, int length) {
        levels(pcm, offset, length, level);
        lastMax = level[0];
        lastMean = level[2];
    }

    /**
     * The loudest ({@code out[0]}) and quietest ({@code out[1]}) 20 ms sub-frame of {@code length} samples and, when
     * {@code out} has room, the mean energy of them all ({@code out[2]}); dB below full scale, DC removed. Also used by
     * {@link ClipCheck}.
     */
    static void levels(short[] pcm, int offset, int length, float[] out) {
        float max = MIN_DB;
        float min = Float.MAX_VALUE;
        double energy = 0;
        int subs = 0;
        int end = offset + length;
        for (int s = offset; s < end; s += SUB) {
            int e = Math.min(end, s + SUB);
            int n = e - s;
            if (n < SUB / 4 && s > offset) break; // a tiny tail says nothing
            long sum = 0;
            long sumSq = 0;
            for (int i = s; i < e; i++) {
                int v = pcm[i];
                sum += v;
                sumSq += (long) v * v;
            }
            double mean = (double) sum / n;
            double var = (double) sumSq / n - mean * mean;
            energy += Math.max(0, var);
            subs++;
            float db = db(var);
            if (db > max) max = db;
            if (db < min) min = db;
        }
        if (min == Float.MAX_VALUE) min = MIN_DB;
        out[0] = max;
        out[1] = min;
        if (out.length > 2) out[2] = db(subs == 0 ? 0 : energy / subs);
    }

    private static float db(double var) {
        return var <= 0 ? MIN_DB : (float) Math.max(MIN_DB, 10.0 * Math.log10(var / (32768.0 * 32768.0)));
    }

    private void trackSteady(float level) {
        recent[recentNext] = level;
        recentNext = (recentNext + 1) % STEADY_CHUNKS;
        if (recentCount < STEADY_CHUNKS) recentCount++;
    }

    /** True when the loudest level has stayed within {@link #STEADY_DB} for the last 2 s. */
    private boolean steady() {
        if (recentCount < STEADY_CHUNKS) return false;
        float lo = Float.MAX_VALUE;
        float hi = -Float.MAX_VALUE;
        for (float v : recent) {
            if (v < lo) lo = v;
            if (v > hi) hi = v;
        }
        return hi - lo < STEADY_DB;
    }

    private void trackLongQuiet(float level) {
        if (inBlock == 0 || level < blockMin[blockIndex]) blockMin[blockIndex] = level;
        if (++inBlock == BLOCK) {
            inBlock = 0;
            blockIndex = (blockIndex + 1) % BLOCKS;
            if (blocksFilled < BLOCKS) blocksFilled++;
        }
    }

    /** The quietest the room has been over the last ~10 s (complete blocks only). */
    private float longQuiet() {
        float q = Float.MAX_VALUE;
        for (int i = 0; i < blocksFilled; i++) {
            int idx = Math.floorMod(blockIndex - 1 - i, BLOCKS);
            if (blockMin[idx] < q) q = blockMin[idx];
        }
        return q == Float.MAX_VALUE ? 0f : q;
    }
}
