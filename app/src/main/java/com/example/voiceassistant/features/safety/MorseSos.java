package com.example.voiceassistant.features.safety;

import java.util.ArrayList;
import java.util.List;

/** Morse "SOS" timing for the torch. Pure Java. */
public final class MorseSos {
    /** One Morse unit; 200 ms is slow enough for a torch to read clearly from a distance. */
    public static final long UNIT_MS = 200;

    private MorseSos() {}

    /**
     * Alternating on/off durations starting with "on": ... --- ... repeated {@code times}, with a
     * word gap (7 units) between repetitions. The final element is an "on" (no trailing gap).
     */
    public static long[] pattern(int times) {
        List<Long> steps = new ArrayList<>();
        String sos = "...---...";
        for (int r = 0; r < times; r++) {
            if (r > 0) steps.add(7 * UNIT_MS);
            for (int i = 0; i < sos.length(); i++) {
                if (i > 0) steps.add((i == 3 || i == 6) ? 3 * UNIT_MS : UNIT_MS);
                steps.add(sos.charAt(i) == '.' ? UNIT_MS : 3 * UNIT_MS);
            }
        }
        long[] out = new long[steps.size()];
        for (int i = 0; i < out.length; i++) out[i] = steps.get(i);
        return out;
    }

    public static long totalMs(long[] pattern) {
        long sum = 0;
        for (long p : pattern) sum += p;
        return sum;
    }
}
