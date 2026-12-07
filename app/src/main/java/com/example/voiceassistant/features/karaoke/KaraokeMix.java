package com.example.voiceassistant.features.karaoke;

/** Small pure helpers for turning decoder output into interleaved stereo. */
public final class KaraokeMix {
    private KaraokeMix() {
    }

    /** First two channels of interleaved audio as stereo; mono is duplicated. Returns a new array of (frames*2) samples. */
    public static short[] stereoOf(short[] s, int n, int channels) {
        if (channels <= 0) return new short[0];
        int frames = n / channels;
        short[] o = new short[frames * 2];
        for (int i = 0; i < frames; i++) {
            short l = s[i * channels];
            short r = channels > 1 ? s[i * channels + 1] : l;
            o[2 * i] = l;
            o[2 * i + 1] = r;
        }
        return o;
    }

    /** Same as {@link #stereoOf} (name used by the quick path). */
    public static short[] firstTwo(short[] s, int n, int channels) {
        return stereoOf(s, n, channels);
    }

    /** A growing short buffer. */
    public static final class Buf {
        public short[] data;
        public int size;

        public Buf(int capacity) {
            data = new short[Math.max(1024, capacity)];
        }

        public void add(short[] s, int n) {
            if (size + n > data.length) {
                data = java.util.Arrays.copyOf(data, (int) Math.min(Integer.MAX_VALUE - 8, Math.max((long) size + n, data.length * 3L / 2)));
            }
            System.arraycopy(s, 0, data, size, n);
            size += n;
        }
    }
}
