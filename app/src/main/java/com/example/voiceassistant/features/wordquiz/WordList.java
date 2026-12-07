package com.example.voiceassistant.features.wordquiz;

import com.example.voiceassistant.features.language.WordOfTheDay;

import java.util.Locale;

/**
 * The curated word list of {@link WordOfTheDay}, reached only through its public API: finding a
 * word's Tamil meaning and example, and picking a new word the user hasn't learned yet. Pure Java.
 */
final class WordList {
    private WordList() {}

    /** The curated entry for {@code word}, or null when it isn't in the list (e.g. a looked-up word). */
    static WordOfTheDay.Word find(String word) {
        String w = word == null ? "" : word.trim().toLowerCase(Locale.ROOT);
        for (int i = 0; i < WordOfTheDay.size(); i++) {
            WordOfTheDay.Word x = WordOfTheDay.random(i);
            if (x.word.equals(w)) return x;
        }
        return null;
    }

    /** Today's word of the day, unless it's already learned; then another unlearned word. */
    static WordOfTheDay.Word next(WordBook book, long today) {
        WordOfTheDay.Word w = WordOfTheDay.forDay(today);
        if (!book.knows(w.word)) return w;
        int n = WordOfTheDay.size();
        for (int i = 1; i <= n; i++) {
            WordOfTheDay.Word x = WordOfTheDay.random(today * 11 + i);
            if (!book.knows(x.word)) return x;
        }
        return w; // every word learned: start again
    }
}
