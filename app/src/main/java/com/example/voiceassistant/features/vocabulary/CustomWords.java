package com.example.voiceassistant.features.vocabulary;

import java.util.ArrayList;
import java.util.List;

/**
 * The words the user taught Jarvis, newest first, without duplicates ("kaushik" and "Kaushik" are
 * one word) and capped so the recogniser hints stay small. Pure Java; {@link VocabularyStore}
 * saves it.
 */
final class CustomWords {
    static final int MAX = 100;

    enum Added { NEW, ALREADY, INVALID }

    private final List<String> words = new ArrayList<>();

    CustomWords(List<String> saved) {
        if (saved == null) return;
        for (String w : saved) {
            String clean = HintRanker.clean(w);
            if (clean != null && indexOf(clean) < 0 && words.size() < MAX) words.add(clean);
        }
    }

    /** Adds {@code word} at the front; the oldest word goes when the list is full. */
    Added add(String word) {
        String clean = HintRanker.clean(word);
        if (clean == null) return Added.INVALID;
        int i = indexOf(clean);
        if (i >= 0) {
            // Keep the newest spelling ("Kaushik" over "kaushik") and move it to the front.
            words.remove(i);
            words.add(0, clean);
            return Added.ALREADY;
        }
        words.add(0, clean);
        while (words.size() > MAX) words.remove(words.size() - 1);
        return Added.NEW;
    }

    /** Replaces {@code old} with {@code word} in place (a corrected spelling); adds it when {@code old} is gone. */
    Added replace(String old, String word) {
        String clean = HintRanker.clean(word);
        if (clean == null) return Added.INVALID;
        int i = old == null ? -1 : indexOf(old);
        int same = indexOf(clean);
        if (i < 0) return add(clean);
        if (same >= 0 && same != i) {
            words.remove(i);
            return Added.ALREADY;
        }
        words.set(i, clean);
        return Added.NEW;
    }

    /** Removes the word, ignoring case; the removed spelling, or null when it wasn't there. */
    String remove(String word) {
        String found = find(word);
        if (found != null) words.remove(found);
        return found;
    }

    /** The saved spelling of {@code word} (case, dots and dashes ignored), or null. */
    String find(String word) {
        String clean = HintRanker.clean(word);
        int i = clean == null ? -1 : indexOf(clean);
        if (i >= 0) return words.get(i);
        // "learn the name k a u s h i k" saved "Kaushik"; "forget kaushik" should find it.
        String spelled = Spelling.spelledWord(word);
        if (spelled != null) {
            i = indexOf(spelled);
            if (i >= 0) return words.get(i);
        }
        return null;
    }

    List<String> all() {
        return new ArrayList<>(words);
    }

    int size() {
        return words.size();
    }

    private int indexOf(String clean) {
        String key = HintRanker.key(clean);
        for (int i = 0; i < words.size(); i++) if (HintRanker.key(words.get(i)).equals(key)) return i;
        return -1;
    }
}
