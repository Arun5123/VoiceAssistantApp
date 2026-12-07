package com.example.voiceassistant.features.voicenote;

/** The format of a PCM .wav file (what TextToSpeech.synthesizeToFile writes). Pure Java. */
public final class WavInfo {
    public final int sampleRate;
    public final int channels;
    public final int bitsPerSample;
    /** Where the samples start, and how many bytes of them there are. */
    public final int dataOffset;
    public final long dataLength;

    private WavInfo(int sampleRate, int channels, int bitsPerSample, int dataOffset, long dataLength) {
        this.sampleRate = sampleRate;
        this.channels = channels;
        this.bitsPerSample = bitsPerSample;
        this.dataOffset = dataOffset;
        this.dataLength = dataLength;
    }

    /**
     * Reads the header from the first bytes of the file ({@code fileLength} caps a data size the
     * engine left as 0 or too big while streaming). Null when it isn't a PCM wav.
     */
    public static WavInfo parse(byte[] head, int headLength, long fileLength) {
        if (head == null || headLength < 44 || !tag(head, 0, "RIFF") || !tag(head, 8, "WAVE")) return null;
        int pos = 12;
        int rate = 0, channels = 0, bits = 0, format = 0;
        while (pos + 8 <= headLength) {
            long size = le32(head, pos + 4);
            if (tag(head, pos, "fmt ")) {
                if (pos + 24 > headLength) return null;
                format = le16(head, pos + 8);
                channels = le16(head, pos + 10);
                rate = (int) le32(head, pos + 12);
                bits = le16(head, pos + 22);
            } else if (tag(head, pos, "data")) {
                int offset = pos + 8;
                long available = Math.max(0, fileLength - offset);
                long length = size <= 0 || size > available ? available : size;
                if (format != 1 || rate <= 0 || channels <= 0 || bits <= 0) return null;
                return new WavInfo(rate, channels, bits, offset, length);
            }
            if (size > headLength) return null; // a header chunk can't be bigger than what we read
            pos += 8 + (int) size + (int) (size & 1);
        }
        return null;
    }

    public int bytesPerSecond() {
        return sampleRate * channels * bitsPerSample / 8;
    }

    /** Whole seconds, at least 1. */
    public int seconds() {
        int bps = bytesPerSecond();
        return bps <= 0 ? 0 : (int) Math.max(1, Math.round(dataLength / (double) bps));
    }

    private static boolean tag(byte[] b, int at, String t) {
        for (int i = 0; i < 4; i++) if (b[at + i] != (byte) t.charAt(i)) return false;
        return true;
    }

    static int le16(byte[] b, int at) {
        return (b[at] & 0xff) | (b[at + 1] & 0xff) << 8;
    }

    static long le32(byte[] b, int at) {
        return (b[at] & 0xffL) | (b[at + 1] & 0xffL) << 8 | (b[at + 2] & 0xffL) << 16 | (b[at + 3] & 0xffL) << 24;
    }
}
