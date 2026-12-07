package com.example.voiceassistant.features.datareview;

import android.content.Context;

import com.example.voiceassistant.features.flight.Flight;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * The flight recorder (batch 12, decision 9): the usage log (handler, outcome, timing; words only as a salted hash unless
 * the 24 h debug switch was on) and the user's "log: ..." notes. The recorder deletes only all of it at once
 * ({@link Flight#wipe()}), so this store shows one item; it reads only the files' sizes, never the records, so it stays
 * cheap on the main thread.
 */
public final class FlightDataStore implements DataStore {
    @Override public String id() { return "usage_log"; }

    @Override
    public String title(boolean tamil) {
        return tamil ? "பயன்பாட்டுப் பதிவு" : "usage log";
    }

    @Override
    public boolean timed() {
        return false;
    }

    private static long bytes(Context c) {
        try {
            File dir = new File(c.getApplicationContext().getFilesDir(), "flight");
            long n = 0;
            for (String name : new String[] {"flight.log", "flight.old.log"}) {
                File f = new File(dir, name);
                if (f.isFile()) n += f.length();
            }
            return n;
        } catch (RuntimeException e) {
            return 0;
        }
    }

    @Override
    public List<DataItem> list(Context c) {
        List<DataItem> out = new ArrayList<>();
        long b = bytes(c);
        if (b > 0) {
            out.add(new DataItem(id(), "all", "Usage log of what you used and when, and your \"log:\" notes (" + Math.max(1, b / 1024) + " KB)", 0));
        }
        return out;
    }

    @Override
    public int forget(Context c, List<DataItem> items) {
        if (Stores.keys(id(), items).isEmpty()) return 0;
        return forgetAll(c);
    }

    @Override
    public int forgetAll(Context c) {
        if (bytes(c) == 0) return 0;
        try {
            Flight.wipe();
        } catch (RuntimeException e) {
            return 0;
        }
        return 1;
    }
}
