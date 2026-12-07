package com.example.voiceassistant.features.search;

import com.example.voiceassistant.answers.SentenceRanker;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Finds what the user said or saved about something ("the car loan") across notes, memories, the
 * diary and past requests: word overlap with light stemming, best matches first. On the phone.
 */
final class PersonalSearch {
    private PersonalSearch() {}

    /** One thing found, with where it came from ("note", "diary", ...). */
    static final class Hit {
        final String source;
        final String text;
        final double score;

        Hit(String source, String text, double score) {
            this.source = source;
            this.text = text;
            this.score = score;
        }
    }

    /** "parking", "parked", "parks" -> "park": endings off, then the first five letters. */
    static String root(String w) {
        String r = w.length() > 5 ? w.replaceAll("(ing|ed|es|s)$", "") : w;
        return SentenceRanker.stem(r);
    }

    /** The best {@code limit} matches for {@code topic} in {@code texts} (source -> items, newest last). */
    static List<Hit> search(String topic, java.util.Map<String, List<String>> texts, int limit) {
        List<String> keys = SentenceRanker.keywords(topic);
        List<Hit> hits = new ArrayList<>();
        if (keys.isEmpty()) return hits;
        Set<String> keyStems = new HashSet<>();
        for (String k : keys) keyStems.add(root(k));
        for (java.util.Map.Entry<String, List<String>> e : texts.entrySet()) {
            List<String> items = e.getValue();
            for (int i = 0; i < items.size(); i++) {
                Set<String> stems = new HashSet<>();
                for (String w : SentenceRanker.keywords(items.get(i))) stems.add(root(w));
                int matched = 0;
                for (String k : keyStems) if (stems.contains(k)) matched++;
                if (matched == 0) continue;
                // All the topic's words matter most; newer items break ties.
                double score = (double) matched / keyStems.size() + 0.001 * i / Math.max(1, items.size());
                // "car loan": both words. Longer topics: at least two thirds of them.
                int needed = keyStems.size() <= 2 ? keyStems.size() : (int) Math.ceil(keyStems.size() * 2 / 3.0);
                if (matched >= needed) hits.add(new Hit(e.getKey(), items.get(i), score));
            }
        }
        hits.sort((a, b) -> Double.compare(b.score, a.score));
        return hits.size() > limit ? hits.subList(0, limit) : hits;
    }
}
