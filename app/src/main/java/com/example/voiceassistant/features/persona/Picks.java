package com.example.voiceassistant.features.persona;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Which catalogue entry is today's tip or the next "something new" (pure Java). */
public final class Picks {
    private Picks() {}

    /** Entries for the personas that are on plus the everyday ones (never another persona's area). */
    public static List<Catalogue.Entry> candidates(int mask) {
        List<Catalogue.Entry> out = new ArrayList<>();
        for (Catalogue.Entry e : Catalogue.ALL) {
            if (e.area.persona == 0 || (mask & e.area.persona) != 0) out.add(e);
        }
        return out;
    }

    /** Same entry all day, a different one tomorrow. Entries of the user's persona areas come twice as often. */
    public static Catalogue.Entry tipForDay(int mask, long epochDay) {
        List<Catalogue.Entry> c = candidates(mask);
        List<Catalogue.Entry> weighted = new ArrayList<>(c);
        for (Catalogue.Entry e : c) if (e.area.persona != 0) weighted.add(e);
        int i = (int) Math.floorMod(epochDay * 7919 + 13, (long) weighted.size());
        return weighted.get(i);
    }

    /** The index in {@link Catalogue#ALL} of an entry not shown yet, starting after {@code salt}; -1 when all were shown. */
    public static int nextNew(int mask, Set<Integer> seen, int salt) {
        List<Catalogue.Entry> c = candidates(mask);
        if (c.isEmpty()) return -1;
        int start = Math.floorMod(salt, c.size());
        for (int k = 0; k < c.size(); k++) {
            Catalogue.Entry e = c.get((start + k) % c.size());
            int idx = Catalogue.ALL.indexOf(e);
            if (!seen.contains(idx)) return idx;
        }
        return -1;
    }
}
