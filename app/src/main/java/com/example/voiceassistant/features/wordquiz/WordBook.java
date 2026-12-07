package com.example.voiceassistant.features.wordquiz;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * The words the user has learned and how the quizzes went. Pure Java: days are
 * LocalDate.toEpochDay(), storage is {@link WordQuiz}'s job, so all the rules are unit-tested.
 */
final class WordBook {
    /** At most this many words are kept (the oldest drop off). */
    static final int MAX_WORDS = 365;

    static final class Entry {
        final String word;
        String meaning;
        String tamil;
        /** The day the word was heard (the latest time, when heard again). */
        long day;
        int right;
        int wrong;
        /** The last day it was quizzed, or -1. */
        long quizDay = -1;

        Entry(String word, String meaning, String tamil, long day) {
            this.word = word;
            this.meaning = meaning == null ? "" : meaning;
            this.tamil = tamil == null ? "" : tamil;
            this.day = day;
        }
    }

    /** Oldest first. */
    final List<Entry> entries = new ArrayList<>();
    /** Quiz questions answered in total, and how many were right. */
    int asked;
    int right;
    /** The day the evening quiz last ran, or -1. */
    long lastEveningDay = -1;

    /** Records that the user heard {@code word} today; hearing it again makes it the newest word. */
    Entry remember(String word, String meaning, String tamil, long day) {
        String w = key(word);
        if (w.isEmpty()) return null;
        Entry e = find(w);
        if (e == null) {
            e = new Entry(w, meaning, tamil, day);
        } else {
            entries.remove(e);
            if (meaning != null && !meaning.trim().isEmpty()) e.meaning = meaning;
            if (tamil != null && !tamil.trim().isEmpty()) e.tamil = tamil;
            e.day = Math.max(e.day, day);
        }
        entries.add(e);
        while (entries.size() > MAX_WORDS) entries.remove(0);
        return e;
    }

    Entry find(String word) {
        String w = key(word);
        for (Entry e : entries) {
            if (e.word.equals(w)) return e;
        }
        return null;
    }

    boolean knows(String word) {
        return find(word) != null;
    }

    /**
     * The word for this evening's quiz: heard yesterday (or the day before, when last evening was
     * missed) and not quizzed since. The newest such word; null when there's none.
     */
    Entry dueForEvening(long today) {
        for (int i = entries.size() - 1; i >= 0; i--) {
            Entry e = entries.get(i);
            if (e.day >= today - 2 && e.day <= today - 1 && e.quizDay < today && e.quizDay <= e.day) return e;
        }
        return null;
    }

    /** The {@code n} most recently heard words, newest first. */
    List<Entry> recent(int n) {
        List<Entry> out = new ArrayList<>();
        for (int i = entries.size() - 1; i >= 0 && out.size() < n; i--) out.add(entries.get(i));
        return out;
    }

    void record(Entry e, boolean correct, long today) {
        if (correct) {
            e.right++;
            right++;
        } else {
            e.wrong++;
        }
        asked++;
        e.quizDay = today;
    }

    int learned() {
        return entries.size();
    }

    /** Words heard in the last 7 days (today included). */
    int learnedThisWeek(long today) {
        int n = 0;
        for (Entry e : entries) {
            if (e.day > today - 7 && e.day <= today) n++;
        }
        return n;
    }

    /** Whole percent of right answers, or -1 before the first quiz. */
    int percent() {
        return asked == 0 ? -1 : Math.round(right * 100f / asked);
    }

    List<Entry> all() {
        return Collections.unmodifiableList(entries);
    }

    static String key(String word) {
        return word == null ? "" : word.trim().toLowerCase(Locale.ROOT);
    }
}
