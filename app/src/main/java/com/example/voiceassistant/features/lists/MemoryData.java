package com.example.voiceassistant.features.lists;

import android.content.Context;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Batch 12 (decision 17): the public read and delete view of the memory book ("remember that ...") for the owner data review.
 * A NEW file: MemoryStore and MemoryBook are not changed, only called.
 */
public final class MemoryData {
    private MemoryData() {}

    public static final class Entry {
        public final String key;
        public final String text;
        public final long at;

        Entry(String key, String text, long at) {
            this.key = key;
            this.text = text;
            this.at = at;
        }
    }

    private static String key(MemoryBook.Fact f) {
        return f.at + ":" + f.text;
    }

    public static synchronized List<Entry> entries(Context c) {
        List<Entry> out = new ArrayList<>();
        for (MemoryBook.Fact f : MemoryStore.load(c).all()) out.add(new Entry(key(f), f.text, f.at));
        return out;
    }

    public static synchronized int forget(Context c, Collection<String> keys) {
        MemoryBook book = MemoryStore.load(c);
        int n = 0;
        for (int i = book.all().size() - 1; i >= 0; i--) {
            if (keys.contains(key(book.all().get(i)))) {
                book.remove(i);
                n++;
            }
        }
        if (n > 0) MemoryStore.save(c, book);
        return n;
    }

    public static synchronized int forgetAll(Context c) {
        MemoryBook book = MemoryStore.load(c);
        int n = book.all().size();
        book.clear();
        MemoryStore.save(c, book);
        return n;
    }
}
