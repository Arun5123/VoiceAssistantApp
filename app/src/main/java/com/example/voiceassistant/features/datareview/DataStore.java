package com.example.voiceassistant.features.datareview;

import android.content.Context;

import java.util.List;

/**
 * Something Jarvis keeps about the user, seen through the store's own public API (no migration, no second copy). The data
 * review ("what do you remember about me", "forget X", the Settings screen) asks every registered store the same questions.
 * An adapter never throws: a store it cannot read lists nothing.
 */
public interface DataStore {
    /** Short stable id, e.g. "friend_events". */
    String id();

    /** What the store is called in a sentence: "life events" / "வாழ்க்கை நிகழ்வுகள்". */
    String title(boolean tamil);

    /** Everything it keeps, oldest first where the store knows the order. */
    List<DataItem> list(Context c);

    /** Deletes exactly these items (taken from {@link #list}); returns how many went. Asks nothing: the caller confirmed. */
    int forget(Context c, List<DataItem> items);

    /** Deletes everything this store keeps; returns how many items went. */
    int forgetAll(Context c);

    /** True when the items carry a real time, so "forget everything about last week" can pick from this store. */
    default boolean timed() {
        return true;
    }
}
