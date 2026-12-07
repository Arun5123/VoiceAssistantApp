package com.example.voiceassistant.features.music;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Pure queue order logic: shuffle with the chosen song first, and next/previous with repeat modes. */
public final class MusicQueue {
    private MusicQueue() {}

    /** A copy with the song at {@code first} moved to the front and the rest shuffled. */
    public static <T> List<T> shuffled(List<T> src, int first, Random random) {
        List<T> rest = new ArrayList<>(src);
        List<T> out = new ArrayList<>();
        if (first >= 0 && first < rest.size()) out.add(rest.remove(first));
        Collections.shuffle(rest, random == null ? new Random() : random);
        out.addAll(rest);
        return out;
    }

    /**
     * The index to play after {@code index}, or -1 when the queue ends.
     * @param auto true when a song finished by itself (repeat-one replays, repeat-off ends at the last song);
     *             false for a button or voice skip (always steps, wrapping around)
     */
    public static int next(int index, int size, int repeat, boolean forward, boolean auto) {
        if (size <= 0) return -1;
        if (auto) {
            if (repeat == FxState.REPEAT_ONE) return index;
            if (index + 1 >= size) return repeat == FxState.REPEAT_ALL ? 0 : -1;
            return index + 1;
        }
        return ((index + (forward ? 1 : -1)) % size + size) % size;
    }
}
