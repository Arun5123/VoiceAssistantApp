package com.example.voiceassistant.features.datareview;

import android.content.Context;

import com.example.voiceassistant.features.routines.ReminderCommands;
import com.example.voiceassistant.features.routines.ReminderListFeature;
import com.example.voiceassistant.features.routines.RoutineScheduler;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Reminders, one-time and recurring, through the reminder list's own loader and the scheduler's cancel calls. */
public final class RemindersStore implements DataStore {
    /** How a reminder is cancelled; the real one also cancels its alarm (tests swap in a recorder). */
    public interface Canceller {
        void cancel(Context c, boolean recurring, int id);
    }

    static final Canceller REAL = (c, recurring, id) -> {
        if (recurring) RoutineScheduler.cancelRoutine(c, id);
        else RoutineScheduler.cancelOneTime(c, id);
    };

    private final Canceller canceller;

    public RemindersStore() {
        this(REAL);
    }

    public RemindersStore(Canceller canceller) {
        this.canceller = canceller;
    }

    @Override public String id() { return "reminders"; }

    @Override
    public String title(boolean tamil) {
        return tamil ? "நினைவூட்டல்கள்" : "reminders";
    }

    @Override
    public boolean timed() {
        return false; // the time is when it rings, not when it was kept
    }

    private static String key(ReminderCommands.Item it) {
        return (it.recurring ? "r:" : "o:") + it.id;
    }

    @Override
    public List<DataItem> list(Context c) {
        List<DataItem> out = new ArrayList<>();
        try {
            for (ReminderCommands.Item it : ReminderListFeature.load(c)) {
                out.add(new DataItem(id(), key(it), "Reminder: " + it.text + (it.when == null || it.when.isEmpty() ? "" : ", " + it.when), 0));
            }
        } catch (RuntimeException ignored) {
            // unreadable store
        }
        return out;
    }

    @Override
    public int forget(Context c, List<DataItem> items) {
        Set<String> keys = Stores.keys(id(), items);
        int n = 0;
        for (ReminderCommands.Item it : ReminderListFeature.load(c)) {
            if (!keys.contains(key(it))) continue;
            try {
                canceller.cancel(c, it.recurring, it.id);
                n++;
            } catch (RuntimeException ignored) {
                // one reminder that can't be cancelled doesn't stop the rest
            }
        }
        return n;
    }

    @Override
    public int forgetAll(Context c) {
        return forget(c, list(c));
    }
}
