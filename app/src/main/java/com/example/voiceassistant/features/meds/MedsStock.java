package com.example.voiceassistant.features.meds;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Tablet counts and the pharmacy (pure Java; {@link RefillStore} saves it). A count is never
 * decremented by hand: what's left is the count the user gave minus the doses marked taken since
 * then in the {@link MedsBook}, so every way of marking a dose ("I took my Metformin", the
 * medicine-time question, "did I take it?" yes) counts down on its own. Doses already marked when
 * the count was given are remembered in {@code skip} so they aren't subtracted twice.
 */
final class MedsStock {
    /** "You have about 5 days left" once at this many days, and once more at {@link #LAST_DAYS}. */
    static final int LOW_DAYS = 5;
    static final int LAST_DAYS = 2;
    /** Counts older than this are folded into a fresh count, before the book prunes its old marks. */
    static final int REBASE_DAYS = 30;
    static final int MAX_COUNT = 2000;

    static final class Entry {
        final String name;
        int count;
        long since;
        int perDose = 1;
        final Set<String> skip = new HashSet<>();
        /** Highest warning given since the last count: 0 none, 1 about five days, 2 about two days. */
        int warned;
        /** Tablets bought at the last refill (what to order next time), 0 when unknown. */
        int lastRefill;

        Entry(String name) {
            this.name = name;
        }
    }

    final Map<String, Entry> entries = new LinkedHashMap<>();
    String pharmacyName;
    String pharmacyNumber = "";
    boolean pharmacyWhatsapp;

    boolean hasPharmacy() {
        return pharmacyName != null && !pharmacyName.isEmpty() || pharmacyNumber != null && !pharmacyNumber.isEmpty();
    }

    /** "Apollo", or the number when no name was said. */
    String pharmacyLabel() {
        if (pharmacyName != null && !pharmacyName.isEmpty()) return Dose.display(capitalised(pharmacyName));
        return pharmacyNumber;
    }

    /** The entry for a medicine name ("metformin 500" finds "metformin 500"; "metformin" finds it too). */
    Entry find(String name) {
        if (name == null) return null;
        Entry e = entries.get(norm(name));
        if (e != null) return e;
        for (Entry x : entries.values()) if (MedsBook.sameMedicine(x.name, name)) return x;
        return null;
    }

    /** The name the book uses for this medicine, so counts follow its doses. */
    static String canonical(MedsBook book, String said) {
        List<String> names = MedsBook.distinctNames(book.find(said));
        return names.size() == 1 ? names.get(0) : norm(said);
    }

    /** Sets the count to {@code count} tablets from {@code now}; a refill also remembers it for the next order. */
    Entry set(MedsBook book, String name, int count, long now, boolean refill) {
        String key = canonical(book, name);
        Entry old = find(key);
        Entry e = new Entry(old != null ? old.name : key);
        if (old != null) {
            e.perDose = old.perDose;
            e.lastRefill = old.lastRefill;
            entries.remove(old.name);
        }
        e.count = Math.max(0, Math.min(MAX_COUNT, count));
        e.since = now;
        int today = MedsTime.dayKey(now);
        for (Dose d : doses(book, e)) {
            if (book.mark(d, today) != null) e.skip.add(MedsBook.key(d.id, today));
        }
        entries.put(e.name, e);
        return e;
    }

    /** Adds {@code tablets} to what's left ("I bought 60 more"); returns the entry. */
    Entry refill(MedsBook book, String name, int tablets, boolean total, long now) {
        Entry old = find(canonical(book, name));
        int left = old == null || total ? 0 : remaining(book, old);
        Entry e = set(book, name, left + tablets, now, true);
        e.lastRefill = tablets;
        return e;
    }

    Entry remove(String name) {
        Entry e = find(name);
        if (e != null) entries.remove(e.name);
        return e;
    }

    /** The doses (all times of day) of this entry's medicine. */
    static List<Dose> doses(MedsBook book, Entry e) {
        List<Dose> out = new ArrayList<>();
        for (Dose d : book.find(e.name)) if (d.name.equals(e.name) || MedsBook.distinctNames(book.find(e.name)).size() == 1) out.add(d);
        return out;
    }

    /** Doses marked taken since the count was given. */
    static int taken(MedsBook book, Entry e) {
        int from = MedsTime.dayKey(e.since);
        int n = 0;
        for (Dose d : doses(book, e)) {
            for (Map.Entry<String, MedsBook.Mark> m : book.marks.entrySet()) {
                if (m.getValue() != MedsBook.Mark.TAKEN) continue;
                String k = m.getKey();
                int at = k.indexOf('@');
                if (at < 0 || !k.substring(0, at).equals(String.valueOf(d.id))) continue;
                int day;
                try {
                    day = Integer.parseInt(k.substring(at + 1));
                } catch (NumberFormatException ex) {
                    continue;
                }
                if (day >= from && !e.skip.contains(k)) n++;
            }
        }
        return n;
    }

    static int remaining(MedsBook book, Entry e) {
        return Math.max(0, e.count - e.perDose * taken(book, e));
    }

    /** Tablets a day from the scheduled doses; 0 when the medicine has no dose times. */
    static int perDay(MedsBook book, Entry e) {
        return doses(book, e).size() * e.perDose;
    }

    /** Whole days the tablets last at the scheduled doses, -1 when there are no dose times. */
    static int daysLeft(MedsBook book, Entry e) {
        int perDay = perDay(book, e);
        return perDay == 0 ? -1 : remaining(book, e) / perDay;
    }

    /** 2 when about two days are left, 1 at about five, else 0. */
    static int level(MedsBook book, Entry e) {
        int days = daysLeft(book, e);
        if (days < 0) return 0;
        if (days <= LAST_DAYS) return 2;
        if (days <= LOW_DAYS) return 1;
        return 0;
    }

    /** Running-low medicines not yet warned about at their level. */
    List<Entry> needWarning(MedsBook book) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : entries.values()) if (level(book, e) > e.warned) out.add(e);
        return out;
    }

    /** Medicines at five days or fewer, warned or not. */
    List<Entry> low(MedsBook book) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : entries.values()) if (level(book, e) > 0) out.add(e);
        return out;
    }

    void markWarned(MedsBook book, List<Entry> list) {
        for (Entry e : list) {
            Entry live = find(e.name);
            if (live != null) live.warned = Math.max(live.warned, level(book, live));
        }
    }

    /** Folds counts older than {@link #REBASE_DAYS} into fresh ones; true when anything changed. */
    boolean rebase(MedsBook book, long now) {
        boolean changed = false;
        for (Entry e : new ArrayList<>(entries.values())) {
            if (now - e.since < REBASE_DAYS * MedsTime.DAY) continue;
            int warned = e.warned;
            Entry fresh = set(book, e.name, remaining(book, e), now, false);
            fresh.warned = warned;
            changed = true;
        }
        return changed;
    }

    /** What to ask the pharmacy for: the last refill, else 30 days at the scheduled doses, else 0 (unspecified). */
    static int orderAmount(MedsBook book, Entry e) {
        if (e.lastRefill > 0) return e.lastRefill;
        int perDay = perDay(book, e);
        return perDay > 0 ? perDay * 30 : 0;
    }

    static String norm(String name) {
        return name == null ? "" : name.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    private static String capitalised(String s) {
        StringBuilder sb = new StringBuilder();
        for (String w : s.trim().split("\\s+")) {
            if (w.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return sb.toString();
    }
}
