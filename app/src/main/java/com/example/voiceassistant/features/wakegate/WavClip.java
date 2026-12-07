package com.example.voiceassistant.features.wakegate;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Reads and writes 16-bit PCM WAV files for the wake-gate clip check (JVM only; the phone never uses it). Any channel
 * count is mixed to mono and any sample rate is resampled (linear) to 16 kHz, the wake word's rate.
 */
public final class WavClip {
    public static final int RATE = 16_000;

    private WavClip() {
    }

    /** 16 kHz mono samples, or null with a reason in {@code error[0]} (when given) if the file can't be used. */
    public static short[] read(File file, String[] error) {
        byte[] b;
        try (InputStream in = new FileInputStream(file)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            b = out.toByteArray();
        } catch (java.io.IOException e) {
            return fail(error, "can't read: " + e.getMessage());
        }
        return parse(b, error);
    }

    static short[] parse(byte[] b, String[] error) {
        if (b.length < 12 || !tag(b, 0, "RIFF") || !tag(b, 8, "WAVE")) return fail(error, "not a WAV file");
        int channels = 0;
        int rate = 0;
        int bits = 0;
        int format = 0;
        int pos = 12;
        while (pos + 8 <= b.length) {
            int size = le32(b, pos + 4);
            int body = pos + 8;
            if (size < 0 || body + size > b.length) size = b.length - body; // tolerate a wrong length in the last chunk
            if (tag(b, pos, "fmt ") && size >= 16) {
                format = le16(b, body);
                channels = le16(b, body + 2);
                rate = le32(b, body + 4);
                bits = le16(b, body + 14);
                if (format == 0xFFFE && size >= 26) format = le16(b, body + 24); // WAVE_FORMAT_EXTENSIBLE
            } else if (tag(b, pos, "data")) {
                if (format != 1 || bits != 16) return fail(error, "needs 16-bit PCM (has format " + format + ", " + bits + " bit)");
                if (channels < 1 || rate < 1000) return fail(error, "bad header");
                int frames = size / (2 * channels);
                short[] mono = new short[frames];
                for (int f = 0; f < frames; f++) {
                    int sum = 0;
                    for (int c = 0; c < channels; c++) sum += (short) le16(b, body + 2 * (f * channels + c));
                    mono[f] = (short) (sum / channels);
                }
                return rate == RATE ? mono : resample(mono, rate);
            }
            pos = body + size + (size & 1);
        }
        return fail(error, "no audio data");
    }

    /** Linear resampling to 16 kHz. */
    static short[] resample(short[] in, int rate) {
        int n = (int) ((long) in.length * RATE / rate);
        short[] out = new short[n];
        for (int i = 0; i < n; i++) {
            double src = (double) i * rate / RATE;
            int a = (int) src;
            double t = src - a;
            int x = in[Math.min(a, in.length - 1)];
            int y = in[Math.min(a + 1, in.length - 1)];
            out[i] = (short) Math.round(x + (y - x) * t);
        }
        return out;
    }

    /** Writes 16 kHz mono 16-bit PCM (used by the tests to make synthetic clips). */
    public static boolean write(File file, short[] pcm) {
        byte[] b = new byte[44 + pcm.length * 2];
        put(b, 0, "RIFF");
        put32(b, 4, 36 + pcm.length * 2);
        put(b, 8, "WAVE");
        put(b, 12, "fmt ");
        put32(b, 16, 16);
        put16(b, 20, 1);
        put16(b, 22, 1);
        put32(b, 24, RATE);
        put32(b, 28, RATE * 2);
        put16(b, 32, 2);
        put16(b, 34, 16);
        put(b, 36, "data");
        put32(b, 40, pcm.length * 2);
        for (int i = 0; i < pcm.length; i++) put16(b, 44 + 2 * i, pcm[i]);
        try (OutputStream out = new FileOutputStream(file)) {
            out.write(b);
            return true;
        } catch (java.io.IOException e) {
            return false;
        }
    }

    private static short[] fail(String[] error, String why) {
        if (error != null && error.length > 0) error[0] = why;
        return null;
    }

    private static boolean tag(byte[] b, int at, String t) {
        if (at + 4 > b.length) return false;
        for (int i = 0; i < 4; i++) if (b[at + i] != t.charAt(i)) return false;
        return true;
    }

    private static int le16(byte[] b, int at) {
        return (b[at] & 0xFF) | (b[at + 1] & 0xFF) << 8;
    }

    private static int le32(byte[] b, int at) {
        return (b[at] & 0xFF) | (b[at + 1] & 0xFF) << 8 | (b[at + 2] & 0xFF) << 16 | (b[at + 3] & 0xFF) << 24;
    }

    private static void put(byte[] b, int at, String t) {
        for (int i = 0; i < 4; i++) b[at + i] = (byte) t.charAt(i);
    }

    private static void put16(byte[] b, int at, int v) {
        b[at] = (byte) v;
        b[at + 1] = (byte) (v >> 8);
    }

    private static void put32(byte[] b, int at, int v) {
        put16(b, at, v);
        put16(b, at + 2, v >> 16);
    }
}
