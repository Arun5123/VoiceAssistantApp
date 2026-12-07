package com.example.voiceassistant.features.money;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Sums and lookups over recorded entries. Pure Java. */
public final class Ledger {
    private Ledger() {}

    /** Which entries a query is about: a category ("food"), a word in the note ("petrol"), or all. */
    public static final class Filter {
        public final String category;
        public final String term;

        public Filter(String category, String term) {
            this.category = category;
            this.term = term == null || term.isEmpty() ? null : term.toLowerCase(Locale.ROOT);
        }

        public static final Filter NONE = new Filter(null, null);

        boolean accepts(Entry e) {
            if (category != null && !category.equals(e.category)) return false;
            if (term != null) {
                return Pattern.compile("\\b" + Pattern.quote(term) + "(s|es)?\\b", Pattern.CASE_INSENSITIVE)
                        .matcher(e.note).find() || e.note.toLowerCase(Locale.ROOT).contains(term);
            }
            return true;
        }

        public boolean isNone() {
            return category == null && term == null;
        }
    }

    /** Entries of one kind (expense or income) in [from, to) passing the filter, oldest first. */
    public static List<Entry> select(List<Entry> all, boolean income, long from, long to, Filter filter) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : all) {
            if (e.income != income || e.at < from || e.at >= to) continue;
            if (!income && Categories.TRANSFER.equals(e.category) && (filter == null || filter.isNone())) continue;
            if (filter != null && !filter.accepts(e)) continue;
            out.add(e);
        }
        return out;
    }

    public static double sum(List<Entry> entries) {
        double s = 0;
        for (Entry e : entries) s += e.amount;
        return s;
    }

    public static Entry biggest(List<Entry> entries) {
        Entry best = null;
        for (Entry e : entries) if (best == null || e.amount > best.amount) best = e;
        return best;
    }

    /** Category -> total, largest first. */
    public static Map<String, Double> byCategory(List<Entry> expenses) {
        Map<String, Double> sums = new LinkedHashMap<>();
        for (Entry e : expenses) sums.merge(e.category, e.amount, Double::sum);
        List<Map.Entry<String, Double>> list = new ArrayList<>(sums.entrySet());
        list.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
        Map<String, Double> sorted = new LinkedHashMap<>();
        for (Map.Entry<String, Double> e : list) sorted.put(e.getKey(), e.getValue());
        return sorted;
    }

    /** The newest entry of the given scope (null = either kind), or null. */
    public static Entry last(List<Entry> all, Boolean income) {
        Entry best = null;
        for (Entry e : all) {
            if (income != null && e.income != income) continue;
            if (best == null || e.id > best.id) best = e;
        }
        return best;
    }

    /** Newest first, at most {@code limit}. */
    public static List<Entry> newest(List<Entry> entries, int limit) {
        List<Entry> copy = new ArrayList<>(entries);
        copy.sort((a, b) -> Long.compare(b.at, a.at));
        return copy.size() > limit ? copy.subList(0, limit) : copy;
    }

    public static List<Entry> without(List<Entry> all, long id) {
        List<Entry> out = new ArrayList<>(all);
        out.removeIf(e -> e.id == id);
        return Collections.unmodifiableList(out);
    }
}
