package com.example.voiceassistant.features.lists;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Persists the named lists: one JSON array per list in SharedPreferences "feature_lists". */
final class ListsStore {
    static final String PREFS = "feature_lists";
    private static final String PREFIX = "list:";
    /** List names in creation order, so "what lists do I have" is stable. */
    private static final String ORDER = "list_order";
    /** Last loaded/saved lists, so matches() can check "I bought X" without a Context. */
    private static volatile ListBook cache;

    private ListsStore() {}

    static synchronized ListBook load(Context context) {
        SharedPreferences p = prefs(context);
        ListBook book = new ListBook();
        List<String> names = new ArrayList<>();
        try {
            JSONArray order = new JSONArray(p.getString(ORDER, "[]"));
            for (int i = 0; i < order.length(); i++) names.add(order.optString(i));
        } catch (Exception ignored) {
            // Corrupt order: fall back to whatever lists exist.
        }
        for (String key : p.getAll().keySet()) {
            if (key.startsWith(PREFIX) && !names.contains(key.substring(PREFIX.length()))) names.add(key.substring(PREFIX.length()));
        }
        for (String name : names) {
            String json = p.getString(PREFIX + name, null);
            if (json == null) continue;
            book.ensure(name);
            try {
                JSONArray arr = new JSONArray(json);
                List<String> items = new ArrayList<>();
                for (int i = 0; i < arr.length(); i++) items.add(arr.optString(i));
                book.add(name, items);
            } catch (Exception ignored) {
                // Skip a corrupt list rather than losing all of them.
            }
        }
        cache = book;
        return book;
    }

    /** The cached lists, or null before the first load. */
    static ListBook cached() {
        return cache;
    }

    static synchronized void save(Context context, ListBook book) {
        SharedPreferences.Editor e = prefs(context).edit();
        for (String key : prefs(context).getAll().keySet()) if (key.startsWith(PREFIX)) e.remove(key);
        JSONArray order = new JSONArray();
        for (Map.Entry<String, List<String>> list : book.all().entrySet()) {
            JSONArray arr = new JSONArray();
            for (String item : list.getValue()) arr.put(item);
            e.putString(PREFIX + list.getKey(), arr.toString());
            order.put(list.getKey());
        }
        e.putString(ORDER, order.toString());
        e.apply();
        cache = book;
    }

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
