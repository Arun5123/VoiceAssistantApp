package com.example.voiceassistant.features.datareview;

import android.content.Context;

import com.example.voiceassistant.features.devkit.DevStore;
import com.example.voiceassistant.features.devkit.Tasks;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Devkit: tasks and blockers ("add task: review Ravi's PR"). */
public final class DevTasksStore implements DataStore {
    @Override public String id() { return "dev_tasks"; }

    @Override
    public String title(boolean tamil) {
        return tamil ? "வேலைப் பணிகள்" : "work tasks";
    }

    @Override
    public List<DataItem> list(Context c) {
        List<DataItem> out = new ArrayList<>();
        try {
            for (Tasks.Task t : DevStore.tasks(c)) {
                String text = (t.blocker ? "Blocker: " : "Task: ") + t.text + (t.open() ? "" : " (done)");
                out.add(new DataItem(id(), String.valueOf(t.id), text, java.time.LocalDate.ofEpochDay(t.createdDay).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()));
            }
        } catch (RuntimeException ignored) {
            // unreadable store
        }
        return out;
    }

    @Override
    public int forget(Context c, List<DataItem> items) {
        Set<String> keys = Stores.keys(id(), items);
        List<Tasks.Task> all = DevStore.tasks(c);
        List<Tasks.Task> kept = new ArrayList<>();
        for (Tasks.Task t : all) if (!keys.contains(String.valueOf(t.id))) kept.add(t);
        int n = all.size() - kept.size();
        if (n > 0) DevStore.setTasks(c, kept);
        return n;
    }

    @Override
    public int forgetAll(Context c) {
        int n = DevStore.tasks(c).size();
        DevStore.setTasks(c, new ArrayList<>());
        return n;
    }
}
