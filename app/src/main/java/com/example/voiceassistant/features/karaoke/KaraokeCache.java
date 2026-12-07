package com.example.voiceassistant.features.karaoke;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Cache file names and the least-recently-used clean-up plan. Pure Java. */
public final class KaraokeCache {
    private KaraokeCache() {
    }

    /** Bump when the quick or AI algorithm changes, so old copies are rebuilt. */
    public static final int VERSION = 1;
    public static final long CAP_BYTES = 1_500_000_000L;

    /** Stable file name for a song and mode: "q-" (quick) or "a-" (AI) plus 24 hex chars of the song key's hash. */
    public static String fileName(String trackKey, long durationMs, int mode) {
        String prefix = mode == 2 ? "a-" : "q-";
        String h = sha256Hex((trackKey == null ? "" : trackKey) + "|" + durationMs + "|" + mode + "|v" + VERSION);
        return prefix + h.substring(0, 24) + ".wav";
    }

    public static final class Entry {
        public final String name;
        public final long size;
        public final long lastUsed;

        public Entry(String name, long size, long lastUsed) {
            this.name = name;
            this.size = size;
            this.lastUsed = lastUsed;
        }
    }

    /** Names to delete (oldest first) so the total fits {@code cap}; {@code keep} (the copy just made or playing) is never listed. */
    public static List<String> evict(List<Entry> entries, long cap, String keep) {
        List<Entry> sorted = new ArrayList<>(entries);
        sorted.sort(Comparator.comparingLong(e -> e.lastUsed));
        long total = 0;
        for (Entry e : sorted) total += e.size;
        List<String> out = new ArrayList<>();
        for (Entry e : sorted) {
            if (total <= cap) break;
            if (e.name.equals(keep)) continue;
            out.add(e.name);
            total -= e.size;
        }
        return out;
    }

    public static String sha256Hex(String s) {
        return hex(digest(s.getBytes(StandardCharsets.UTF_8)));
    }

    static byte[] digest(byte[] data) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(data);
        } catch (NoSuchAlgorithmException e) {
            return new byte[32];
        }
    }

    public static String hex(byte[] b) {
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format("%02x", x & 0xff));
        return sb.toString();
    }
}
