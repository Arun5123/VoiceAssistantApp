package com.example.voiceassistant.features.phonehealth;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Finds what is worth cleaning in shared storage: the biggest folders in Downloads and WhatsApp media,
 * old large downloads (not changed for 90 days, 20 MB or more) and duplicate WhatsApp media (same size
 * and same content fingerprint; the oldest copy is kept). Only suggests; nothing is deleted here.
 */
final class FileFinder {
    private FileFinder() {}

    static final long OLD_MS = 90L * AppPicks.DAY;
    static final long BIG_DOWNLOAD = 20 * Sizes.MB;
    static final long MIN_DUPLICATE = 100 * 1024L;

    static final class Folder {
        final String path;
        final String name;
        long bytes;
        int files;

        Folder(String path) {
            this.path = path;
            this.name = nameOf(path);
        }
    }

    /** "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Video/Sent/" -> "WhatsApp Video, Sent". */
    static String nameOf(String path) {
        String p = path.replaceAll("/+$", "");
        String[] parts = p.split("/");
        if (parts.length == 0) return p;
        String last = parts[parts.length - 1];
        if (parts.length >= 2 && (last.equalsIgnoreCase("sent") || last.equalsIgnoreCase("private"))) {
            return parts[parts.length - 2] + ", " + last;
        }
        if (last.equalsIgnoreCase("download")) return "Downloads";
        return last;
    }

    /** Folders by total size, biggest first (files counted in the folder they sit in). */
    static List<Folder> biggestFolders(List<MediaFile> files, int max) {
        Map<String, Folder> by = new LinkedHashMap<>();
        for (MediaFile f : files) {
            String key = f.folder.toLowerCase(Locale.ROOT);
            Folder d = by.get(key);
            if (d == null) by.put(key, d = new Folder(f.folder));
            d.bytes += Math.max(0, f.size);
            d.files++;
        }
        List<Folder> out = new ArrayList<>(by.values());
        out.sort(Comparator.comparingLong((Folder d) -> d.bytes).reversed());
        return out.size() > max ? new ArrayList<>(out.subList(0, max)) : out;
    }

    /** Downloads of {@link #BIG_DOWNLOAD}+ not modified for {@link #OLD_MS}, biggest first. */
    static List<MediaFile> oldBigDownloads(List<MediaFile> files, long now) {
        List<MediaFile> out = new ArrayList<>();
        for (MediaFile f : files) {
            if (f.inDownloads() && f.size >= BIG_DOWNLOAD && f.modifiedMs > 0 && now - f.modifiedMs >= OLD_MS) out.add(f);
        }
        out.sort(Comparator.comparingLong((MediaFile f) -> f.size).reversed());
        return out;
    }

    /** WhatsApp files that share a size with another of at least {@link #MIN_DUPLICATE} (need a fingerprint). */
    static List<MediaFile> duplicateCandidates(List<MediaFile> files) {
        Map<Long, List<MediaFile>> bySize = new HashMap<>();
        for (MediaFile f : files) {
            if (!f.inWhatsApp() || f.size < MIN_DUPLICATE) continue;
            bySize.computeIfAbsent(f.size, k -> new ArrayList<>()).add(f);
        }
        List<MediaFile> out = new ArrayList<>();
        for (List<MediaFile> g : bySize.values()) if (g.size() > 1) out.addAll(g);
        return out;
    }

    /**
     * The extra copies among WhatsApp files with the same size and fingerprint: the oldest copy of each
     * group is kept (files without a fingerprint are never called duplicates). Biggest first.
     */
    static List<MediaFile> duplicates(List<MediaFile> files) {
        Map<String, List<MediaFile>> groups = new HashMap<>();
        for (MediaFile f : files) {
            if (!f.inWhatsApp() || f.size < MIN_DUPLICATE || f.fingerprint == null || f.fingerprint.isEmpty()) continue;
            groups.computeIfAbsent(f.size + ":" + f.fingerprint, k -> new ArrayList<>()).add(f);
        }
        List<MediaFile> extra = new ArrayList<>();
        for (List<MediaFile> g : groups.values()) {
            if (g.size() < 2) continue;
            g.sort(Comparator.comparingLong((MediaFile f) -> f.modifiedMs).thenComparing(f -> f.uri));
            extra.addAll(g.subList(1, g.size()));
        }
        extra.sort(Comparator.comparingLong((MediaFile f) -> f.size).reversed().thenComparing(f -> f.uri));
        return extra;
    }

    static long total(List<MediaFile> files) {
        long t = 0;
        for (MediaFile f : files) t += Math.max(0, f.size);
        return t;
    }
}
