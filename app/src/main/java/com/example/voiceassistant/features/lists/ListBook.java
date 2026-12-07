package com.example.voiceassistant.features.lists;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** All named lists, in memory. Pure Java so the add/remove/dedupe rules are unit tested. */
public final class ListBook {
    /** Ordered name -> items (insertion order). */
    private final Map<String, List<String>> lists = new LinkedHashMap<>();

    public ListBook() {
        ensure(ListsParser.SHOPPING);
        ensure(ListsParser.TODO);
    }

    public static boolean isDefault(String name) {
        return ListsParser.SHOPPING.equals(name) || ListsParser.TODO.equals(name);
    }

    public Map<String, List<String>> all() {
        return lists;
    }

    public boolean exists(String name) {
        return lists.containsKey(name);
    }

    /** Creates the list if needed; returns false when it already existed. */
    public boolean ensure(String name) {
        if (lists.containsKey(name)) return false;
        lists.put(name, new ArrayList<>());
        return true;
    }

    public List<String> items(String name) {
        List<String> l = lists.get(name);
        return l == null ? new ArrayList<>() : l;
    }

    /** Adds items, skipping ones already on the list (case-insensitive). Returns the ones added. */
    public List<String> add(String name, List<String> items) {
        ensure(name);
        List<String> l = lists.get(name);
        List<String> added = new ArrayList<>();
        for (String item : items) {
            if (find(l, item, true) >= 0) continue;
            l.add(item);
            added.add(item);
        }
        return added;
    }

    /**
     * Removes the item that best matches what was said ("eggs" removes "eggs", "egg" removes "eggs").
     * Returns the stored text removed, or null when nothing matched.
     */
    public String remove(String name, String item) {
        List<String> l = lists.get(name);
        if (l == null) return null;
        int i = find(l, item, false);
        return i < 0 ? null : l.remove(i);
    }

    /** The list holding the item (searching the given one first), or null. */
    public String listContaining(String preferred, String item) {
        if (preferred != null && find(items(preferred), item, false) >= 0) return preferred;
        for (Map.Entry<String, List<String>> e : lists.entrySet()) {
            if (find(e.getValue(), item, false) >= 0) return e.getKey();
        }
        return null;
    }

    /** Empties a default list, deletes a custom one. Returns the number of items it had. */
    public int clear(String name) {
        List<String> l = lists.get(name);
        if (l == null) return 0;
        int n = l.size();
        if (isDefault(name)) l.clear();
        else lists.remove(name);
        return n;
    }

    /**
     * Index of the matching item. Exact (ignoring case) first; unless {@code exactOnly}, then a
     * stem match ("egg"/"eggs"), "buy milk" vs "milk", or a close spelling.
     */
    static int find(List<String> items, String wanted, boolean exactOnly) {
        String w = wanted.toLowerCase(Locale.ROOT).trim();
        for (int i = 0; i < items.size(); i++) if (items.get(i).equalsIgnoreCase(w)) return i;
        if (exactOnly) return -1;
        String ws = stemAll(w);
        String wNoVerb = stripVerb(w);
        int best = -1;
        float bestScore = 0f;
        for (int i = 0; i < items.size(); i++) {
            String it = items.get(i).toLowerCase(Locale.ROOT);
            float s;
            if (stemAll(it).equals(ws) || stripVerb(it).equals(wNoVerb)) s = 0.99f;
            else s = Math.max(TextSim.similarity(it, w), TextSim.similarity(stripVerb(it), wNoVerb));
            if (s > bestScore) {
                bestScore = s;
                best = i;
            }
        }
        return bestScore >= 0.75f ? best : -1;
    }

    private static String stemAll(String s) {
        StringBuilder sb = new StringBuilder();
        for (String w : s.split("\\s+")) sb.append(TextSim.stem(w)).append(' ');
        return sb.toString().trim();
    }

    /** "buy milk" and "milk" are the same to-do. */
    private static String stripVerb(String s) {
        return stemAll(s.replaceFirst("^(?:buy|get|pick up|purchase|bring|order|to)\\s+", ""));
    }
}
