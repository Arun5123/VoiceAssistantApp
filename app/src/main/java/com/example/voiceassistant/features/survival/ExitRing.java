package com.example.voiceassistant.features.survival;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** The bounded, de-duplicated, oldest-first list of process exits kept on the phone. */
public final class ExitRing {
    public static final int CAPACITY = 30;

    private ExitRing() {}

    /** Adds {@code incoming} to {@code existing}: no duplicates, oldest first, only the newest {@code cap} kept. */
    public static List<ExitRecord> merge(List<ExitRecord> existing, List<ExitRecord> incoming, int cap) {
        List<ExitRecord> all = new ArrayList<>();
        if (existing != null) for (ExitRecord r : existing) if (r != null && !all.contains(r)) all.add(r);
        if (incoming != null) for (ExitRecord r : incoming) if (r != null && !all.contains(r)) all.add(r);
        Collections.sort(all, Comparator.comparingLong(r -> r.timestamp));
        while (all.size() > Math.max(1, cap)) all.remove(0);
        return all;
    }

    public static String encode(List<ExitRecord> list) {
        StringBuilder sb = new StringBuilder();
        for (ExitRecord r : list) sb.append(r.encode()).append('\n');
        return sb.toString();
    }

    /** Skips damaged lines. */
    public static List<ExitRecord> decode(String text) {
        List<ExitRecord> out = new ArrayList<>();
        if (text == null) return out;
        for (String line : text.split("\n")) {
            ExitRecord r = ExitRecord.decode(line);
            if (r != null) out.add(r);
        }
        return out;
    }
}
