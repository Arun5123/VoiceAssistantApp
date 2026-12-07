package com.example.voiceassistant.features.phonehealth;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * A quick content fingerprint for duplicate checks: SHA-256 of the first and last 64 KB plus the size.
 * Two WhatsApp copies of the same photo or video match; different files of equal size don't.
 */
final class Fingerprint {
    private Fingerprint() {}

    static final int CHUNK = 64 * 1024;

    /** Reads from {@code in} (closed by the caller); null when it can't be read. */
    static String of(InputStream in, long size) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[8192];
            long head = Math.min(size, CHUNK);
            long read = readInto(in, md, buf, head);
            if (read < head) return null;
            if (size > 2L * CHUNK) {
                long toSkip = size - CHUNK - read;
                while (toSkip > 0) {
                    long k = in.skip(toSkip);
                    if (k <= 0) {
                        if (in.read() < 0) return null;
                        k = 1;
                    }
                    toSkip -= k;
                }
                if (readInto(in, md, buf, CHUNK) < CHUNK) return null;
            } else if (size > read) {
                if (readInto(in, md, buf, size - read) < size - read) return null;
            }
            md.update(Long.toString(size).getBytes(java.nio.charset.StandardCharsets.US_ASCII));
            StringBuilder hex = new StringBuilder();
            for (byte b : md.digest()) hex.append(String.format("%02x", b));
            return hex.toString();
        } catch (IOException | NoSuchAlgorithmException | RuntimeException e) {
            return null;
        }
    }

    private static long readInto(InputStream in, MessageDigest md, byte[] buf, long want) throws IOException {
        long got = 0;
        while (got < want) {
            int n = in.read(buf, 0, (int) Math.min(buf.length, want - got));
            if (n < 0) break;
            md.update(buf, 0, n);
            got += n;
        }
        return got;
    }
}
