package com.example.voiceassistant.features.datareview;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;

/** The misses list (sentences Jarvis did not understand). */
public final class MissesStore implements DataStore {
    @Override public String id() { return "misses"; }

    @Override
    public String title(boolean tamil) {
        return tamil ? "புரியாமல் போனவை" : "things I didn't understand";
    }

    @Override
    public List<DataItem> list(Context c) {
        List<DataItem> out = new ArrayList<>();
        try {
            for (MissLog.Miss m : MissLog.list(c, System.currentTimeMillis())) out.add(new DataItem(id(), String.valueOf(m.at), m.text, m.at));
        } catch (RuntimeException ignored) {
            // unreadable store
        }
        return out;
    }

    @Override
    public int forget(Context c, List<DataItem> items) {
        List<Long> ats = new ArrayList<>();
        for (String k : Stores.keys(id(), items)) ats.add(Long.parseLong(k));
        return MissLog.remove(c, ats, System.currentTimeMillis());
    }

    @Override
    public int forgetAll(Context c) {
        return MissLog.wipe(c);
    }
}
