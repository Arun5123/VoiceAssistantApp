package com.example.voiceassistant.features.karaoke;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;

/** Streams 16-bit PCM into a RIFF/WAV file; the header sizes are patched on {@link #finish()}. Pure Java. */
public final class WavWriter {
    private final File file;
    private RandomAccessFile out;
    private final int sampleRate;
    private final int channels;
    private long dataBytes;
    private boolean failed;

    public WavWriter(File file, int sampleRate, int channels) {
        this.file = file;
        this.sampleRate = sampleRate;
        this.channels = channels;
        try {
            out = new RandomAccessFile(file, "rw");
            out.setLength(0);
            out.write(header(sampleRate, channels, 0));
        } catch (IOException e) {
            failed = true;
        }
    }

    /** The 44-byte header for {@code dataBytes} bytes of 16-bit PCM. */
    public static byte[] header(int sampleRate, int channels, long dataBytes) {
        byte[] h = new byte[44];
        put(h, 0, "RIFF");
        le32(h, 4, 36 + dataBytes);
        put(h, 8, "WAVE");
        put(h, 12, "fmt ");
        le32(h, 16, 16);
        le16(h, 20, 1);
        le16(h, 22, channels);
        le32(h, 24, sampleRate);
        le32(h, 28, (long) sampleRate * channels * 2);
        le16(h, 32, channels * 2);
        le16(h, 34, 16);
        put(h, 36, "data");
        le32(h, 40, dataBytes);
        return h;
    }

    /** Appends interleaved samples (first {@code count} of them). */
    public void write(short[] samples, int count) {
        if (failed || out == null) return;
        try {
            byte[] b = new byte[count * 2];
            for (int i = 0; i < count; i++) {
                b[2 * i] = (byte) (samples[i] & 0xff);
                b[2 * i + 1] = (byte) ((samples[i] >> 8) & 0xff);
            }
            out.write(b);
            dataBytes += b.length;
        } catch (IOException e) {
            failed = true;
        }
    }

    /** Converts a float sample (-1..1) to 16-bit with clipping. */
    public static short toShort(float v) {
        int s = Math.round(v * 32767f);
        return (short) Math.max(-32768, Math.min(32767, s));
    }

    /** Patches the header and closes. Returns false when any write failed (the file is then deleted). */
    public boolean finish() {
        try {
            if (out != null && !failed) {
                out.seek(0);
                out.write(header(sampleRate, channels, dataBytes));
            }
        } catch (IOException e) {
            failed = true;
        }
        try {
            if (out != null) out.close();
        } catch (IOException e) {
            failed = true;
        }
        if (failed) {
            file.delete();
        }
        return !failed;
    }

    public long dataBytes() {
        return dataBytes;
    }

    private static void put(byte[] h, int at, String s) {
        for (int i = 0; i < s.length(); i++) h[at + i] = (byte) s.charAt(i);
    }

    private static void le16(byte[] h, int at, int v) {
        h[at] = (byte) (v & 0xff);
        h[at + 1] = (byte) ((v >> 8) & 0xff);
    }

    private static void le32(byte[] h, int at, long v) {
        for (int i = 0; i < 4; i++) h[at + i] = (byte) ((v >> (8 * i)) & 0xff);
    }
}
