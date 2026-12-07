package com.example.voiceassistant.features.games;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Chooses content without repeating the last few picks, and a stable "of the day" item. */
public final class Picker {
    private Picker() {}

    /** A random index in [0, size) not among {@code recentCsv} ("3,7,1") when possible. */
    public static int fresh(int size, String recentCsv, Random r) {
        List<Integer> recent = parse(recentCsv);
        List<Integer> options = new ArrayList<>();
        for (int i = 0; i < size; i++) if (!recent.contains(i)) options.add(i);
        if (options.isEmpty()) return r.nextInt(size);
        return options.get(r.nextInt(options.size()));
    }

    /** Adds {@code index} to the recent list, keeping at most {@code keep} entries. */
    public static String remember(String recentCsv, int index, int keep) {
        List<Integer> recent = parse(recentCsv);
        recent.remove(Integer.valueOf(index));
        recent.add(index);
        while (recent.size() > Math.max(0, keep)) recent.remove(0);
        StringBuilder sb = new StringBuilder();
        for (int i : recent) {
            if (sb.length() > 0) sb.append(',');
            sb.append(i);
        }
        return sb.toString();
    }

    /** The same index all day, a different one tomorrow. */
    public static int daily(int size, long epochDay) {
        // Multiply by a prime so consecutive days don't walk the list in order.
        return (int) Math.floorMod(epochDay * 7919L, (long) size);
    }

    static List<Integer> parse(String csv) {
        List<Integer> out = new ArrayList<>();
        if (csv == null || csv.isEmpty()) return out;
        for (String p : csv.split(",")) {
            try {
                out.add(Integer.parseInt(p.trim()));
            } catch (NumberFormatException ignored) {
                // A corrupted entry just isn't remembered.
            }
        }
        return out;
    }
}
