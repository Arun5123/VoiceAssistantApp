package com.example.voiceassistant.features.datareview;

import android.content.Context;

import com.example.voiceassistant.features.lists.MemoryData;

import java.util.ArrayList;
import java.util.List;

/** Lists: the memory book ("remember that my locker number is ..."). */
public final class MemoryBookStore implements DataStore {
    @Override public String id() { return "memory_book"; }

    @Override
    public String title(boolean tamil) {
        return tamil ? "நினைவில் வைக்கச் சொன்னவை" : "things you asked me to remember";
    }

    @Override
    public List<DataItem> list(Context c) {
        List<DataItem> out = new ArrayList<>();
        try {
            for (MemoryData.Entry e : MemoryData.entries(c)) out.add(new DataItem(id(), e.key, e.text, e.at));
        } catch (RuntimeException ignored) {
            // unreadable store
        }
        return out;
    }

    @Override
    public int forget(Context c, List<DataItem> items) {
        return MemoryData.forget(c, Stores.keys(id(), items));
    }

    @Override
    public int forgetAll(Context c) {
        return MemoryData.forgetAll(c);
    }
}
