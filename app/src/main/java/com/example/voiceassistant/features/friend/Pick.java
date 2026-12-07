package com.example.voiceassistant.features.friend;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * Chooses one of several phrasings so a friend's reply never sounds like a recording: per key
 * ("sad.work", "win") the previous choice is never repeated. Same idea as utils/PhraseRotator, but
 * keyed, so one object serves every group of lines, and seedable for tests.
 */
final class Pick {
    static final Pick SHARED = new Pick(new Random());

    private final Random random;
    private final Map<String, Integer> last = new HashMap<>();

    Pick(Random random) {
        this.random = random;
    }

    /** An index below {@code n}, different from the one returned last time for this key. */
    synchronized int index(String key, int n) {
        if (n <= 1) return 0;
        Integer prev = last.get(key);
        int pick = random.nextInt(prev == null ? n : n - 1);
        if (prev != null && pick >= prev) pick++;
        last.put(key, pick);
        return pick;
    }

    Line of(String key, Line... options) {
        return options[index(key, options.length)];
    }

    String of(String key, String... options) {
        return options[index(key, options.length)];
    }
}
