package com.example.voiceassistant.features.datareview;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;

/** The replay corpus (the test list the user confirmed phrases into). */
public final class CorpusStore implements DataStore {
    @Override public String id() { return "test_list"; }

    @Override
    public String title(boolean tamil) {
        return tamil ? "சோதனைப் பட்டியல்" : "test list";
    }

    @Override
    public List<DataItem> list(Context c) {
        List<DataItem> out = new ArrayList<>();
        try {
            for (ReplayCorpus.Entry e : ReplayCorpus.list(c)) {
                out.add(new DataItem(id(), String.valueOf(e.at), e.phrase + (e.expected.isEmpty() ? "" : " (should: " + e.expected + ")"), e.at));
            }
        } catch (RuntimeException ignored) {
            // unreadable store
        }
        return out;
    }

    @Override
    public int forget(Context c, List<DataItem> items) {
        List<Long> ats = new ArrayList<>();
        for (String k : Stores.keys(id(), items)) ats.add(Long.parseLong(k));
        return ReplayCorpus.remove(c, ats);
    }

    @Override
    public int forgetAll(Context c) {
        return ReplayCorpus.wipe(c);
    }
}
