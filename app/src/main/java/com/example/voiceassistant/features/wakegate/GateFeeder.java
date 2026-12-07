package com.example.voiceassistant.features.wakegate;

/**
 * Sits between the microphone and the wake-word models and says which chunks to run, in order. Pure Java, no allocation
 * per chunk (the ring is made once).
 *
 * <p>Gate off ({@code enabled == false}): every chunk is passed straight through, the same array, at once: the models
 * see exactly what they saw before the gate existed.
 *
 * <p>Gate on: chunks the {@link EnergyGate} closes on are kept (up to {@link #PRE_ROLL}). When the gate opens again,
 * the kept chunks are handed out first, oldest first, then the new chunk. openWakeWord's score depends on about the
 * last 2 s of audio (16 embeddings of 76 mel frames, about 26 chunks), so with {@link #PRE_ROLL} chunks of catch-up:
 * <ul>
 *   <li>a closed stretch of up to {@link #PRE_ROLL} chunks is caught up whole: every score is the same as without the
 *   gate ({@link #caughtUpWhole()});</li>
 *   <li>after a longer one, the score of the new chunk and of everything after it is the same as without the gate; the
 *   oldest catch-up scores mix in older (quiet) audio.</li>
 * </ul>
 * The start of "Jarvis" is never cut; a wake word is only missed if the gate stays closed through it and until long
 * after it.
 *
 * <p>Use: {@code int n = feeder.offer(chunk, force); for (i < n) run(feeder.chunk(i));}. The arrays returned stay valid
 * until the next {@code offer}.
 */
public final class GateFeeder {
    /** Catch-up chunks kept while closed: 32 x 80 ms = 2.56 s; after a long closed stretch the last 7 are scored exactly. */
    public static final int PRE_ROLL = 32;
    /**
     * Chunks one wake-word score depends on: 16 embeddings, each of 76 mel frames (8 per chunk, so 10 chunks), plus the
     * mel context from the chunk before: 15 + 10 + 1 = 26.
     */
    public static final int SCORE_SPAN = 26;

    private final boolean enabled;
    private final int chunkSize;
    private final EnergyGate gate = new EnergyGate();
    private final short[][] ring;
    private int ringStart;
    private int pending;
    private boolean drain; // the last offer handed the pending chunks out: forget them on the next one
    private boolean dropped; // chunks fell out of the ring since the last hand-out
    private boolean whole = true;
    private short[] current;
    private int out;

    private long offered;
    private long ranLive;
    private long replayed;

    public GateFeeder(boolean enabled, int chunkSize) {
        this.enabled = enabled;
        this.chunkSize = chunkSize;
        ring = enabled ? new short[PRE_ROLL][chunkSize] : new short[0][0];
    }

    public boolean enabled() {
        return enabled;
    }

    /**
     * Offers one chunk ({@code chunkSize} samples). {@code force} opens the gate whatever the level (training, a voice
     * check in progress, models not yet primed). Returns how many chunks to run now, read with {@link #chunk(int)}.
     */
    public int offer(short[] pcm, boolean force) {
        offered++;
        if (drain) {
            pending = 0;
            ringStart = 0;
            drain = false;
            dropped = false;
        }
        if (!enabled) {
            current = pcm;
            out = 1;
            ranLive++;
            return 1;
        }
        boolean open = gate.offer(pcm, 0, chunkSize) || force;
        if (!open) {
            // Keep it for catch-up; when full, the oldest falls out (it is never run).
            int slot;
            if (pending < PRE_ROLL) {
                slot = (ringStart + pending) % PRE_ROLL;
                pending++;
            } else {
                slot = ringStart;
                ringStart = (ringStart + 1) % PRE_ROLL;
                dropped = true;
            }
            System.arraycopy(pcm, 0, ring[slot], 0, chunkSize);
            out = 0;
            return 0;
        }
        current = pcm;
        out = pending + 1;
        whole = !dropped;
        replayed += pending;
        ranLive++;
        drain = true;
        return out;
    }

    /** The {@code i}-th chunk to run (0 = oldest); the last one is the chunk just offered. */
    public short[] chunk(int i) {
        if (i < 0 || i >= out) throw new IndexOutOfBoundsException("chunk " + i + " of " + out);
        if (i == out - 1) return current;
        return ring[(ringStart + i) % PRE_ROLL];
    }

    /** Whether the {@code i}-th chunk handed out is a catch-up (replayed) one. */
    public boolean isCatchUp(int i) {
        return i < out - 1;
    }

    /**
     * Whether the last hand-out caught up the whole closed stretch (nothing fell out of the ring), so its catch-up
     * scores are exactly those without the gate.
     */
    public boolean caughtUpWhole() {
        return whole;
    }

    /**
     * Whether the {@code i}-th chunk of the last hand-out is scored exactly as without the gate: all of them after a
     * whole catch-up; after a longer closed stretch, those with {@link #SCORE_SPAN} - 1 fresh chunks before them, and
     * the new chunk.
     */
    public boolean exact(int i) {
        return whole || i >= SCORE_SPAN - 1 || i == out - 1;
    }

    public EnergyGate gate() {
        return gate;
    }

    public long offered() {
        return offered;
    }

    /** Chunks run through the models (live plus catch-up). */
    public long ran() {
        return ranLive + replayed;
    }

    public long replayed() {
        return replayed;
    }

    /** Share of chunks never run through the models (0 to 1): the battery saving on the model side. */
    public double skippedShare() {
        return offered == 0 ? 0 : (offered - ran()) / (double) offered;
    }

    /** One line for the log, e.g. "gate on: 1250 chunks, 87% skipped, 120 caught up". */
    public String summary() {
        if (!enabled) return "gate off: " + offered + " chunks, all run";
        return "gate on: " + offered + " chunks, " + Math.round(skippedShare() * 100) + "% skipped, " + replayed
                + " caught up, floor " + Math.round(gate.floorDb()) + " dB";
    }
}
