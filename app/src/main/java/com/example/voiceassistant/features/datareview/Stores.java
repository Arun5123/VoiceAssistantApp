package com.example.voiceassistant.features.datareview;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Small helpers the adapters share. */
final class Stores {
    private Stores() {}

    /** The keys of the items that belong to this store. */
    static Set<String> keys(String store, List<DataItem> items) {
        Set<String> out = new HashSet<>();
        if (items == null) return out;
        for (DataItem d : items) if (d.store.equals(store)) out.add(d.key);
        return out;
    }
}
