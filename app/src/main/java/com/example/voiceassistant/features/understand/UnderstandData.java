package com.example.voiceassistant.features.understand;

import android.content.Context;

import com.example.voiceassistant.features.api.JsonStore;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Batch 12 (decisions 16 and 17): the public view of the learned-phrase store for the owner data review and the misses list:
 * list, forget some or all, "teach this", and the nearest intents of a sentence that fell to the web. A NEW file: Learned and
 * Understand are not changed, only called.
 */
public final class UnderstandData {
    private UnderstandData() {}

    private static final String STORE = "understand", KEY = "learned";

    /** One learned phrasing: its stored line (the key), and "buzz ravi means call ravi" to show. */
    public static final class Entry {
        public final String key;
        public final String text;

        Entry(String key, String text) {
            this.key = key;
            this.text = text;
        }
    }

    /** What the user taught, in the order it was learned. */
    public static synchronized List<Entry> entries(Context c) {
        Understand.learnedFor(c); // the store is created on first use
        List<Entry> out = new ArrayList<>();
        for (String line : raw(c).split("\n")) {
            String[] f = line.split("\t");
            if (f.length != 3 || f[1].isEmpty() || f[2].isEmpty()) continue;
            String phrase = f[1].replace("{", "").replace("}", "");
            String meaning = f[2].replace("{", "").replace("}", "");
            out.add(new Entry(line, (f[0].equals("P") ? phrase + " ..." : phrase) + " means " + (f[0].equals("P") ? meaning + " ..." : meaning)));
        }
        return out;
    }

    /** Forgets the phrasings with these keys; returns how many went. */
    public static synchronized int forget(Context c, Collection<String> keys) {
        List<Entry> all = entries(c);
        int gone = 0;
        StringBuilder kept = new StringBuilder();
        for (Entry e : all) {
            if (keys.contains(e.key)) gone++;
            else kept.append(e.key).append('\n');
        }
        if (gone == 0) return 0;
        if (gone == all.size()) {
            Understand.learnedFor(c).clear();
            return gone;
        }
        // Learned has no per-phrase delete yet (see NEEDS-owner.md): rewrite its store and let it load again.
        JsonStore.of(c, STORE).put(KEY, kept.toString());
        Understand.resetForTests();
        return gone;
    }

    public static synchronized int forgetAll(Context c) {
        int n = Understand.learnedFor(c).size();
        Understand.learnedFor(c).clear();
        return n;
    }

    /** "Teach this": the phrase now means the command (same rules as "no, I meant ..."; secrets are refused). */
    public static boolean teach(Context c, String phrase, String command) {
        String routed = Understand.asRouted(command == null ? "" : command);
        if (routed.isEmpty() || routed.split("\\s+").length > 16) return false;
        return Understand.learnedFor(c).learn(phrase, routed);
    }

    /** The {@code n} nearest intents of a sentence as "template=score" (best first), for the misses list. Never throws. */
    public static List<String> nearest(String sentence, int n) {
        List<String> out = new ArrayList<>();
        try {
            if (sentence == null || sentence.trim().isEmpty()) return out;
            for (IntentMatcher.Match m : IntentMatcher.match(sentence.trim(), null, s -> false)) {
                if (out.size() >= n) break;
                out.add(m.command + "=" + String.format(java.util.Locale.ROOT, "%.2f", m.score));
            }
        } catch (RuntimeException e) {
            // a sentence the matcher can't take has no neighbours
        }
        return out;
    }

    /** Test hook: the next call builds the learned store again from the given context. */
    public static void resetForTests() {
        Understand.resetForTests();
    }

    private static String raw(Context c) {
        String s = JsonStore.of(c, STORE).string(KEY, "");
        return s == null ? "" : s;
    }
}
