package com.example.voiceassistant.features.datareview;

import android.content.Context;

import com.example.voiceassistant.features.understand.UnderstandData;

import java.util.ArrayList;
import java.util.List;

/** Understand: the phrasings the user taught ("buzz Ravi means call Ravi"). */
public final class LearnedPhrasesStore implements DataStore {
    @Override public String id() { return "learned_phrases"; }

    @Override
    public String title(boolean tamil) {
        return tamil ? "நீங்கள் கற்றுக்கொடுத்த சொற்றொடர்கள்" : "phrases you taught me";
    }

    @Override
    public boolean timed() {
        return false;
    }

    @Override
    public List<DataItem> list(Context c) {
        List<DataItem> out = new ArrayList<>();
        try {
            for (UnderstandData.Entry e : UnderstandData.entries(c)) out.add(new DataItem(id(), e.key, e.text, 0));
        } catch (RuntimeException ignored) {
            // unreadable store
        }
        return out;
    }

    @Override
    public int forget(Context c, List<DataItem> items) {
        return UnderstandData.forget(c, Stores.keys(id(), items));
    }

    @Override
    public int forgetAll(Context c) {
        return UnderstandData.forgetAll(c);
    }
}
