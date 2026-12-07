package com.example.voiceassistant.features.datareview;

import android.content.Context;

import com.example.voiceassistant.features.persona.Persona;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Persona: "I'm a developer", "I'm a trader", "keep it simple". Forgetting one turns it off. */
public final class PersonaStore implements DataStore {
    private static final int[] ALL = {Persona.DEVELOPER, Persona.TRADER, Persona.SIMPLE};

    @Override public String id() { return "persona"; }

    @Override
    public String title(boolean tamil) {
        return tamil ? "நீங்கள் யார் என்ற அமைப்பு" : "who you told me you are";
    }

    @Override
    public boolean timed() {
        return false;
    }

    @Override
    public List<DataItem> list(Context c) {
        List<DataItem> out = new ArrayList<>();
        try {
            int mask = Persona.mask(c);
            for (int p : ALL) {
                if ((mask & p) != 0) out.add(new DataItem(id(), String.valueOf(p), p == Persona.SIMPLE ? "You asked for simple mode"
                        : "You told me you are a " + Persona.name(p, false), 0));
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
        int mask = Persona.mask(c);
        for (int p : ALL) {
            if ((mask & p) != 0 && keys.contains(String.valueOf(p))) {
                Persona.set(c, p, false);
                n++;
            }
        }
        return n;
    }

    @Override
    public int forgetAll(Context c) {
        return forget(c, list(c));
    }
}
