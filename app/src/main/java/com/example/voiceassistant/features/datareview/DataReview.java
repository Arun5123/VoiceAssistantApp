package com.example.voiceassistant.features.datareview;

import android.content.Context;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Batch 12 (decision 17): the registry of everything Jarvis keeps about the user. Each store is seen through its own public
 * API by one adapter; no data is copied or migrated. Other packages add theirs with {@link #register} (the flight recorder).
 * <pre>
 *   DataReview.find(ctx, "ravi")            -> what mentions Ravi, per store
 *   DataReview.forget(ctx, found)           -> deletes exactly those (after the caller's spoken confirmation)
 *   DataReview.forgetEverything(ctx)        -> every store, all of it
 * </pre>
 */
public final class DataReview {
    private DataReview() {}

    private static final List<DataStore> STORES = new CopyOnWriteArrayList<>(Arrays.asList(
            new ProfileStore(),
            new FriendEventsStore(),
            new MemoryBookStore(),
            new PersonaStore(),
            new LearnedPhrasesStore(),
            new WorkLogStore(),
            new DevTasksStore(),
            new PriceNotesStore(),
            new MileageStore(),
            new NotesDataStore(),
            new RemindersStore(),
            new LedgerNamesStore(),
            new ShopCardsStore(),
            new MissesStore(),
            new CorpusStore(),
            new FlightDataStore()));

    /** Adds a store (once per id; a second one with the same id replaces the first). */
    public static void register(DataStore s) {
        if (s == null) return;
        for (DataStore old : STORES) if (old.id().equals(s.id())) STORES.remove(old);
        STORES.add(s);
    }

    public static List<DataStore> stores() {
        return Collections.unmodifiableList(new ArrayList<>(STORES));
    }

    public static DataStore store(String id) {
        for (DataStore s : STORES) if (s.id().equals(id)) return s;
        return null;
    }

    /** Every store with what it keeps (stores that keep nothing are left out), in registry order. */
    public static Map<DataStore, List<DataItem>> everything(Context c) {
        Map<DataStore, List<DataItem>> out = new LinkedHashMap<>();
        Set<String> words = new HashSet<>();
        for (DataStore s : STORES) {
            List<DataItem> items = safeList(s, c);
            if (!items.isEmpty()) out.put(s, items);
            for (DataItem d : items) words.addAll(keywords(d.text));
            for (String w : keywords(s.title(false))) words.add(w);
        }
        known = words;
        return out;
    }

    /** What mentions the topic: every key word of the topic is in the item (or in the store's title: "forget my work log"). */
    public static Map<DataStore, List<DataItem>> find(Context c, String topic) {
        List<String> want = keywords(topic);
        Map<DataStore, List<DataItem>> out = new LinkedHashMap<>();
        if (want.isEmpty()) return out;
        for (Map.Entry<DataStore, List<DataItem>> e : everything(c).entrySet()) {
            List<String> title = keywords(e.getKey().title(false) + " " + e.getKey().id().replace('_', ' '));
            if (title.containsAll(want)) {
                out.put(e.getKey(), e.getValue());
                continue;
            }
            List<DataItem> hit = new ArrayList<>();
            for (DataItem d : e.getValue()) if (keywords(d.text).containsAll(want)) hit.add(d);
            if (!hit.isEmpty()) out.put(e.getKey(), hit);
        }
        return out;
    }

    /** What was kept in [from, to) (epoch millis), from the stores that know their times. */
    public static Map<DataStore, List<DataItem>> between(Context c, long from, long to) {
        Map<DataStore, List<DataItem>> out = new LinkedHashMap<>();
        for (Map.Entry<DataStore, List<DataItem>> e : everything(c).entrySet()) {
            if (!e.getKey().timed()) continue;
            List<DataItem> hit = new ArrayList<>();
            for (DataItem d : e.getValue()) if (d.at > 0 && d.at >= from && d.at < to) hit.add(d);
            if (!hit.isEmpty()) out.put(e.getKey(), hit);
        }
        return out;
    }

    /** Deletes exactly what was found; returns how many items went. */
    public static int forget(Context c, Map<DataStore, List<DataItem>> found) {
        int n = 0;
        for (Map.Entry<DataStore, List<DataItem>> e : found.entrySet()) {
            try {
                n += e.getKey().forget(c, e.getValue());
            } catch (RuntimeException ignored) {
                // one store failing doesn't keep the others
            }
        }
        known = null;
        return n;
    }

    /** Deletes everything in every store; returns how many items went. */
    public static int forgetEverything(Context c) {
        int n = 0;
        for (DataStore s : STORES) {
            try {
                n += s.forgetAll(c);
            } catch (RuntimeException ignored) {
                // keep going
            }
        }
        known = null;
        return n;
    }

    public static int count(Map<DataStore, List<DataItem>> found) {
        int n = 0;
        for (List<DataItem> l : found.values()) n += l.size();
        return n;
    }

    private static List<DataItem> safeList(DataStore s, Context c) {
        try {
            List<DataItem> l = s.list(c);
            return l == null ? new ArrayList<>() : l;
        } catch (RuntimeException e) {
            return new ArrayList<>();
        }
    }

    // ------------------------------------------------------------------ words

    private static volatile Set<String> known;

    /** Fills the word index used by the router ("what do you know about Ravi" is ours only if Ravi is kept). Off the main thread. */
    public static void warm(Context c) {
        try {
            everything(c);
        } catch (RuntimeException ignored) {
            // nothing to index
        }
    }

    /** True when every key word of the topic is in something kept (false before the index is warm). */
    public static boolean knows(String topic) {
        Set<String> k = known;
        List<String> want = keywords(topic);
        return k != null && !want.isEmpty() && k.containsAll(want);
    }

    /** Test hook. */
    static void setKnownForTests(Set<String> words) {
        known = words;
    }

    private static final Set<String> FILLER = new HashSet<>(Arrays.asList("my", "the", "a", "an", "our", "your", "about", "all", "any",
            "of", "on", "in", "at", "for", "to", "from", "that", "this", "it", "is", "was", "and", "or", "me", "i", "you", "everything",
            "anything", "thing", "things", "stuff", "with", "by", "s", "do", "did", "what", "know", "remember"));

    /** Lower-case content words, plural "s" dropped: "Ravi's PRs" -> [ravi, pr]. */
    public static List<String> keywords(String text) {
        List<String> out = new ArrayList<>();
        if (text == null) return out;
        for (String t : text.toLowerCase(Locale.ROOT).replaceAll("'s\\b", "").split("[^\\p{L}\\p{N}]+")) {
            if (t.isEmpty() || FILLER.contains(t)) continue;
            if (t.length() > 3 && t.endsWith("s") && !t.endsWith("ss")) t = t.substring(0, t.length() - 1);
            out.add(t);
        }
        return out;
    }
}
