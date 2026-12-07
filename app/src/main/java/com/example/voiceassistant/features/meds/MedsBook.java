package com.example.voiceassistant.features.meds;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The medicines and the taken log (pure Java; {@link MedsStore} saves it). Answers "what's due
 * today", "did I take it" and "how regular was I this week" from the doses and the marks.
 */
final class MedsBook {
    enum Mark { TAKEN, SKIPPED }

    /** A dose counts as missed this long after its time, unless marked. */
    static final long GRACE = 2 * MedsTime.HOUR;
    /** "I took my tablet" marks doses due up to this long from now (taken a little early). */
    static final long EARLY = 2 * MedsTime.HOUR;
    static final int MAX_DOSES = 30;
    private static final int KEEP_DAYS = 60;

    final List<Dose> doses = new ArrayList<>();
    /** "id@day" -> mark. */
    final Map<String, Mark> marks = new LinkedHashMap<>();
    int nextId = 1;

    static String key(int id, int day) {
        return id + "@" + day;
    }

    // ------------------------------------------------------------------ medicines

    Dose add(String name, int hour, int minute, long now) {
        int id = nextId;
        nextId = nextId >= 4000 ? 1 : nextId + 1;
        while (byId(id) != null) id++;
        Dose d = new Dose(id, name.trim().toLowerCase(Locale.ROOT), hour, minute, now);
        doses.add(d);
        doses.sort((a, b) -> Integer.compare(a.clock(), b.clock()));
        return d;
    }

    Dose byId(int id) {
        for (Dose d : doses) if (d.id == id) return d;
        return null;
    }

    /**
     * Doses whose medicine is called {@code name} ("vitamin d" finds "vitamin D tablet" too). An exact
     * match wins, so "vitamin d" doesn't also find "vitamin d3 drops"; a looser one ("vitamin")
     * may find several medicines (see {@link #distinctNames}).
     */
    List<Dose> find(String name) {
        List<Dose> out = new ArrayList<>();
        if (name == null || name.trim().isEmpty()) return out;
        String k = MedsParser.key(name);
        if (!k.isEmpty()) {
            for (Dose d : doses) if (MedsParser.key(d.name).equals(k)) out.add(d);
            if (!out.isEmpty()) return out;
        }
        for (Dose d : doses) if (sameMedicine(d.name, name)) out.add(d);
        return out;
    }

    /** The different medicine names among {@code ds}, in order. */
    static List<String> distinctNames(List<Dose> ds) {
        List<String> out = new ArrayList<>();
        for (Dose d : ds) if (!out.contains(d.name)) out.add(d.name);
        return out;
    }

    List<Dose> remove(String name) {
        List<Dose> gone = find(name);
        doses.removeAll(gone);
        return gone;
    }

    /** Distinct medicine names, by time of day. */
    List<String> names() {
        List<String> out = new ArrayList<>();
        for (Dose d : doses) if (!out.contains(d.name)) out.add(d.name);
        return out;
    }

    /** Doses for {@code name}, or all doses when name is null. */
    List<Dose> select(String name) {
        return name == null ? new ArrayList<>(doses) : find(name);
    }

    static boolean sameMedicine(String a, String b) {
        String ka = MedsParser.key(a);
        String kb = MedsParser.key(b);
        if (ka.isEmpty() || kb.isEmpty()) {
            ka = a.trim().toLowerCase(Locale.ROOT);
            kb = b.trim().toLowerCase(Locale.ROOT);
        }
        if (ka.equals(kb)) return true;
        return (" " + ka + " ").contains(" " + kb + " ") || (" " + kb + " ").contains(" " + ka + " ");
    }

    // ------------------------------------------------------------------ marks

    Mark mark(Dose d, int day) {
        return marks.get(key(d.id, day));
    }

    void mark(Dose d, int day, Mark m) {
        marks.put(key(d.id, day), m);
    }

    /** Forgets marks older than two months and of removed doses. */
    void prune(long now) {
        int oldest = MedsTime.minusDays(MedsTime.dayKey(now), KEEP_DAYS);
        marks.keySet().removeIf(k -> {
            int at = k.indexOf('@');
            try {
                int id = Integer.parseInt(k.substring(0, at));
                int day = Integer.parseInt(k.substring(at + 1));
                return day < oldest || byId(id) == null;
            } catch (RuntimeException e) {
                return true;
            }
        });
    }

    // ------------------------------------------------------------------ today

    /** Today's doses (for {@code name}, or all): taken, due but not marked, and still to come. */
    static final class Today {
        final List<Dose> taken = new ArrayList<>();
        final List<Dose> skipped = new ArrayList<>();
        final List<Dose> pending = new ArrayList<>();
        final List<Dose> upcoming = new ArrayList<>();
    }

    Today today(String name, long now) {
        return day(name, MedsTime.dayKey(now), now);
    }

    /** The doses of {@code day} (today or an earlier day): taken, skipped, due but unmarked, still to come. */
    Today day(String name, int day, long now) {
        Today t = new Today();
        for (Dose d : select(name)) {
            Mark m = mark(d, day);
            long at = MedsTime.at(day, d.hour, d.minute);
            if (m == Mark.TAKEN) t.taken.add(d);
            else if (m == Mark.SKIPPED) t.skipped.add(d);
            else if (at > now) t.upcoming.add(d);
            else if (at >= d.since - MedsTime.MINUTE) t.pending.add(d);
            // a dose earlier today than when it was added isn't expected today
        }
        return t;
    }

    /**
     * "I took my BP tablet": for each medicine (the named one, or all), the dose nearest to now among
     * today's doses due so far or within the next two hours (taken a little early) is marked, if it
     * isn't yet. One tablet taken at 7 PM is the 8 PM dose, not also the forgotten 8 AM one. Returns
     * the doses marked.
     */
    List<Dose> markTakenNow(String name, long now) {
        List<Dose> marked = new ArrayList<>();
        int day = MedsTime.dayKey(now);
        Map<String, Dose> nearest = new LinkedHashMap<>();
        for (Dose d : select(name)) {
            long at = MedsTime.at(day, d.hour, d.minute);
            if (at > now + EARLY) continue;
            Dose best = nearest.get(d.name);
            if (best == null || Math.abs(at - now) < Math.abs(MedsTime.at(day, best.hour, best.minute) - now)) nearest.put(d.name, d);
        }
        for (Dose d : nearest.values()) {
            if (mark(d, day) != null) continue;
            mark(d, day, Mark.TAKEN);
            marked.add(d);
        }
        return marked;
    }

    // ------------------------------------------------------------------ adherence

    /** How regular the last {@code days} days were (only doses whose time has passed count). */
    static final class Adherence {
        int expected;
        int taken;
        /** medicine name -> day keys it was missed on (oldest first). */
        final Map<String, List<Integer>> missed = new LinkedHashMap<>();
        final List<Integer> missedDays = new ArrayList<>();

        int percent() {
            return expected == 0 ? 100 : Math.round(taken * 100f / expected);
        }
    }

    Adherence adherence(String name, long now, int days) {
        Adherence a = new Adherence();
        int today = MedsTime.dayKey(now);
        for (int back = days - 1; back >= 0; back--) {
            int day = MedsTime.minusDays(today, back);
            for (Dose d : select(name)) {
                long at = MedsTime.at(day, d.hour, d.minute);
                Mark m = mark(d, day);
                if (at < d.since - MedsTime.MINUTE) continue;      // before it was added
                if (m == null && at + GRACE > now) continue;       // not due yet / still in time
                a.expected++;
                if (m == Mark.TAKEN) {
                    a.taken++;
                } else {
                    a.missed.computeIfAbsent(d.name, k -> new ArrayList<>());
                    if (!a.missed.get(d.name).contains(day)) a.missed.get(d.name).add(day);
                    if (!a.missedDays.contains(day)) a.missedDays.add(day);
                }
            }
        }
        return a;
    }
}
