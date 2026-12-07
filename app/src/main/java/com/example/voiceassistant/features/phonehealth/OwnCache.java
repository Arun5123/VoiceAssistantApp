package com.example.voiceassistant.features.phonehealth;

import java.io.File;
import java.util.Set;

/**
 * Jarvis's own cache: measured and cleared directly (the only cache Android lets an app clear
 * itself). Files changed in the last {@link #RECENT_MS} are kept (a voice message may be being
 * shared right now), and so are the folders in {@code keep} (exported backups).
 */
final class OwnCache {
    private OwnCache() {}

    static final long RECENT_MS = 15 * 60_000L;

    static long size(File dir) {
        if (dir == null || !dir.exists()) return 0;
        if (dir.isFile()) return dir.length();
        long t = 0;
        File[] kids = dir.listFiles();
        if (kids == null) return 0;
        for (File k : kids) t += size(k);
        return t;
    }

    /** Deletes what can go under {@code dir} (never {@code dir} itself); returns the bytes freed. */
    static long clear(File dir, long now, Set<String> keep) {
        if (dir == null || !dir.isDirectory()) return 0;
        long freed = 0;
        File[] kids = dir.listFiles();
        if (kids == null) return 0;
        for (File k : kids) {
            if (keep.contains(k.getName())) continue;
            freed += remove(k, now);
        }
        return freed;
    }

    private static long remove(File f, long now) {
        if (f.isDirectory()) {
            long freed = 0;
            File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) freed += remove(k, now);
            File[] left = f.listFiles();
            if (left != null && left.length == 0) f.delete();
            return freed;
        }
        if (now - f.lastModified() < RECENT_MS) return 0;
        long len = f.length();
        return f.delete() ? len : 0;
    }
}
