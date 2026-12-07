package com.example.voiceassistant.features.datareview;

/**
 * One thing Jarvis keeps about the user, as the data review shows and deletes it: which store, a key the store can find it
 * by again, the words to show or say, and when it was kept (0 when the store doesn't know). Immutable.
 */
public final class DataItem {
    /** The {@link DataStore#id()} it came from. */
    public final String store;
    /** The store's own key for it (stable while nothing else changes the store). */
    public final String key;
    /** What it says, ready to show ("Interview on 2026-11-20", "Fixed the login bug"). */
    public final String text;
    /** Epoch millis when it was kept or when it happened, 0 when unknown. */
    public final long at;

    public DataItem(String store, String key, String text, long at) {
        this.store = store == null ? "" : store;
        this.key = key == null ? "" : key;
        this.text = text == null ? "" : text.trim();
        this.at = Math.max(0, at);
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof DataItem)) return false;
        DataItem d = (DataItem) o;
        return store.equals(d.store) && key.equals(d.key);
    }

    @Override
    public int hashCode() {
        return store.hashCode() * 31 + key.hashCode();
    }

    @Override
    public String toString() {
        return store + ":" + key + " " + text;
    }
}
