package com.example.voiceassistant.features.callanswer;

/** Did anything loud enough to be speech reach the mic. Used when the recogniser fails, only to note that the caller spoke. */
final class Loudness {
    private Loudness() {}

    /** Mean absolute level (0..32767) of the samples. */
    static int level(short[] samples, int count) {
        if (samples == null || count <= 0) return 0;
        long sum = 0;
        int n = Math.min(count, samples.length);
        for (int i = 0; i < n; i++) sum += Math.abs((int) samples[i]);
        return (int) (sum / Math.max(1, n));
    }

    /** Root-mean-square level (0..32767) of the samples. */
    static double rms(short[] samples, int count) {
        if (samples == null || count <= 0) return 0;
        int n = Math.min(count, samples.length);
        double sum = 0;
        for (int i = 0; i < n; i++) sum += (double) samples[i] * samples[i];
        return Math.sqrt(sum / Math.max(1, n));
    }

    /** True when at least {@code minLoudChunks} chunks were above {@code threshold}. */
    static boolean heardSpeech(int[] chunkLevels, int threshold, int minLoudChunks) {
        int loud = 0;
        for (int l : chunkLevels) if (l >= threshold) loud++;
        return loud >= minLoudChunks;
    }
}
