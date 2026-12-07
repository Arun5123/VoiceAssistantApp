package com.example.voiceassistant.features.voiceid;

import java.util.Arrays;

/**
 * Picks the spoken parts of a 16 kHz recording by loudness, so pauses and room noise don't water
 * down a voice print. Pure Java (unit-tested).
 */
final class SpeechFrames {
    private SpeechFrames() {}

    static final int RATE = 16_000;
    /** 20 ms frames. */
    static final int FRAME = 320;
    /** Frames kept on each side of speech, so word edges aren't cut (60 ms). */
    static final int HANG = 3;
    /** Quieter than this (about -49 dBFS) is never speech. */
    static final double MIN_RMS = 120;
    /** Speech is at least this many times louder than the room's noise (about 10 dB). */
    static final double MIN_OVER_NOISE = 3;

    /**
     * The speech in {@code pcm[0..length)}, joined: frames at least three times louder than the
     * room's noise (its quietest fifth). Empty when nothing stands out: steady or crackly room noise
     * (a fan, traffic, this phone's own microphone hiss) is never taken for speech, however loud the
     * floor is. In a clip that is speech from end to end only the louder syllables are kept, which
     * is plenty for a voice print.
     */
    static short[] speech(short[] pcm, int length) {
        int frames = Math.min(length, pcm.length) / FRAME;
        if (frames == 0) return new short[0];
        double[] rms = new double[frames];
        for (int f = 0; f < frames; f++) {
            double sum = 0;
            for (int i = f * FRAME; i < (f + 1) * FRAME; i++) sum += pcm[i] * (double) pcm[i];
            rms[f] = Math.sqrt(sum / FRAME);
        }
        double[] sorted = rms.clone();
        Arrays.sort(sorted);
        double noise = sorted[frames / 5];
        double gate = Math.max(MIN_RMS, noise * MIN_OVER_NOISE);
        boolean[] keep = new boolean[frames];
        int kept = 0;
        for (int f = 0; f < frames; f++) {
            if (rms[f] < gate) continue;
            for (int k = Math.max(0, f - HANG); k <= Math.min(frames - 1, f + HANG); k++) keep[k] = true;
        }
        for (boolean k : keep) if (k) kept++;
        short[] out = new short[kept * FRAME];
        int at = 0;
        for (int f = 0; f < frames; f++) {
            if (!keep[f]) continue;
            System.arraycopy(pcm, f * FRAME, out, at, FRAME);
            at += FRAME;
        }
        return out;
    }

    static float seconds(int samples) {
        return samples / (float) RATE;
    }

    /** The last {@code samples} of a clip (all of it when shorter). */
    static short[] tail(short[] pcm, int samples) {
        return pcm.length <= samples ? pcm : Arrays.copyOfRange(pcm, pcm.length - samples, pcm.length);
    }
}
