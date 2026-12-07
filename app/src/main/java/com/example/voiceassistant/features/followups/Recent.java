package com.example.voiceassistant.features.followups;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * What the matcher may know without reading the store: the names with open promises (so "Ravi sent
 * it" is ours only when Ravi owes something) and the promise Jarvis talked about last (for "forget
 * that" a few minutes later). Kept fresh by {@link FollowUps} whenever the book is saved.
 */
final class Recent {
    private Recent() {}

    /** "Forget that" refers to the last promise for this long. */
    static final long CONTEXT_MS = 5 * 60_000L;

    private static volatile Set<String> names = Collections.emptySet();
    private static volatile String lastId = "";
    private static volatile long lastAt;

    static void names(List<Promise> open) {
        Set<String> s = new HashSet<>();
        for (Promise p : open) s.add(p.who);
        names = Collections.unmodifiableSet(s);
    }

    static boolean knows(String who) {
        for (String n : names) if (People.same(n, who)) return true;
        return false;
    }

    static void mentioned(Promise p, long nowMs) {
        lastId = p == null ? "" : p.id;
        lastAt = nowMs;
    }

    /** The promise just talked about, or "" when it was too long ago. */
    static String lastId(long nowMs) {
        return nowMs - lastAt <= CONTEXT_MS ? lastId : "";
    }
}
