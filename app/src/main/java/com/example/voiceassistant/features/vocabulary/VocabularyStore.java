package com.example.voiceassistant.features.vocabulary;

import android.content.Context;

import com.example.voiceassistant.features.api.JsonStore;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;

/**
 * The taught words in the feature's own store ("feature_vocabulary", key "custom", a JSON array,
 * newest first; included in backups). Every change refreshes the recogniser hints.
 */
final class VocabularyStore implements WordBook {
    private static final String KEY = "custom";
    private static final Object LOCK = new Object();

    private final Context context;

    VocabularyStore(Context context) {
        this.context = context.getApplicationContext();
    }

    /** The taught words (SharedPreferences read: cheap after the first load). */
    static List<String> load(Context context) {
        synchronized (LOCK) {
            return read(context).all();
        }
    }

    private static CustomWords read(Context context) {
        JSONArray a = JsonStore.of(context, "vocabulary").array(KEY);
        List<String> saved = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            String w = a.optString(i, "");
            if (!w.isEmpty()) saved.add(w);
        }
        return new CustomWords(saved);
    }

    private void write(CustomWords words) {
        JSONArray a = new JSONArray();
        for (String w : words.all()) a.put(w);
        JsonStore.of(context, "vocabulary").put(KEY, a);
        Vocabulary.refreshSoon(context);
    }

    @Override
    public List<String> words() {
        return load(context);
    }

    @Override
    public CustomWords.Added add(String word) {
        synchronized (LOCK) {
            CustomWords words = read(context);
            CustomWords.Added r = words.add(word);
            if (r != CustomWords.Added.INVALID) write(words);
            return r;
        }
    }

    @Override
    public CustomWords.Added replace(String old, String word) {
        synchronized (LOCK) {
            CustomWords words = read(context);
            CustomWords.Added r = words.replace(old, word);
            if (r != CustomWords.Added.INVALID) write(words);
            return r;
        }
    }

    @Override
    public String find(String word) {
        synchronized (LOCK) {
            return read(context).find(word);
        }
    }

    @Override
    public String remove(String word) {
        synchronized (LOCK) {
            CustomWords words = read(context);
            String removed = words.remove(word);
            if (removed != null) write(words);
            return removed;
        }
    }

    @Override
    public List<String> automatic() {
        return Vocabulary.automatic();
    }
}
