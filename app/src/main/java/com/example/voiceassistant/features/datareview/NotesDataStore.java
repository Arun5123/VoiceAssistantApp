package com.example.voiceassistant.features.datareview;

import android.content.Context;

import com.example.voiceassistant.utils.NotesStore;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * Notes ("note down buy milk"). NotesStore's public API has no per-note delete and no times, so a partial delete rewrites the
 * notes that stay (their saved times become now; see NEEDS-owner.md for the accessor that keeps them).
 */
public final class NotesDataStore implements DataStore {
    private static final int MAX = 1000;

    @Override public String id() { return "notes"; }

    @Override
    public String title(boolean tamil) {
        return tamil ? "குறிப்புகள்" : "notes";
    }

    @Override
    public boolean timed() {
        return false;
    }

    /** Oldest first; the key is the position plus the words, so a changed list never deletes the wrong note. */
    @Override
    public List<DataItem> list(Context c) {
        List<DataItem> out = new ArrayList<>();
        try {
            List<String> recent = new ArrayList<>(NotesStore.recent(c, MAX));
            Collections.reverse(recent);
            for (int i = 0; i < recent.size(); i++) out.add(new DataItem(id(), i + ":" + recent.get(i), recent.get(i), 0));
        } catch (RuntimeException ignored) {
            // unreadable store
        }
        return out;
    }

    @Override
    public int forget(Context c, List<DataItem> items) {
        Set<String> keys = Stores.keys(id(), items);
        List<DataItem> all = list(c);
        List<String> kept = new ArrayList<>();
        for (DataItem d : all) if (!keys.contains(d.key)) kept.add(d.text);
        int n = all.size() - kept.size();
        if (n == 0) return 0;
        NotesStore.clear(c);
        for (String t : kept) NotesStore.add(c, t);
        return n;
    }

    @Override
    public int forgetAll(Context c) {
        int n = NotesStore.count(c);
        NotesStore.clear(c);
        return n;
    }
}
