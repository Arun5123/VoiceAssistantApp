package com.example.voiceassistant.features.vocabulary;

import java.util.List;

/** What the learn/list/forget flows need from storage; tests use an in-memory one. */
interface WordBook {
    /** The words the user taught, newest first. */
    List<String> words();

    CustomWords.Added add(String word);

    /** Swaps a word for its corrected spelling. */
    CustomWords.Added replace(String old, String word);

    /** The saved spelling of {@code word}, or null. */
    String find(String word);

    /** Removes the word; the removed spelling, or null. */
    String remove(String word);

    /** Phrases picked up automatically (contacts, apps, lists, places), best first; empty before the first refresh. */
    List<String> automatic();
}
