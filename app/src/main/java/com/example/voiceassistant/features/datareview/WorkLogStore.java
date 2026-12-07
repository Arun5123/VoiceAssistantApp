package com.example.voiceassistant.features.datareview;

import android.content.Context;

import com.example.voiceassistant.features.devkit.DevStore;
import com.example.voiceassistant.features.devkit.WorkLog;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Devkit: the work log ("log work: fixed the login bug"). */
public final class WorkLogStore implements DataStore {
    @Override public String id() { return "work_log"; }

    @Override
    public String title(boolean tamil) {
        return tamil ? "வேலைப் பதிவு" : "work log";
    }

    @Override
    public List<DataItem> list(Context c) {
        List<DataItem> out = new ArrayList<>();
        try {
            for (WorkLog.Entry e : DevStore.log(c)) out.add(new DataItem(id(), String.valueOf(e.id), e.text, e.at));
        } catch (RuntimeException ignored) {
            // unreadable store
        }
        return out;
    }

    @Override
    public int forget(Context c, List<DataItem> items) {
        Set<String> keys = Stores.keys(id(), items);
        List<WorkLog.Entry> all = DevStore.log(c);
        List<WorkLog.Entry> kept = new ArrayList<>();
        for (WorkLog.Entry e : all) if (!keys.contains(String.valueOf(e.id))) kept.add(e);
        int n = all.size() - kept.size();
        if (n > 0) DevStore.setLog(c, kept);
        return n;
    }

    @Override
    public int forgetAll(Context c) {
        int n = DevStore.log(c).size();
        DevStore.setLog(c, new ArrayList<>());
        return n;
    }
}
