package com.example.voiceassistant.features.datareview;

import android.content.Context;

import com.example.voiceassistant.utils.Secrets;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Batch 12 (decision 16.3): the user's own phrasings that he explicitly asked to keep as tests ("add this to the test list",
 * then "yes"). Nothing enters without that confirmation (the feature asks; this class never decides). Masked ({@link Masker}),
 * never a sentence the secret detector flags, backup-excluded, wiped by "wipe the test list". QA exports it from the debug
 * build and appends the lines to the pinned routing suites (see NEEDS-owner.md).
 */
public final class ReplayCorpus {
    private ReplayCorpus() {}

    public static final int MAX = 300;
    static final PrivateLines LINES = new PrivateLines("corpus", MAX);

    public static final class Entry {
        public final long at;
        /** The masked sentence as said. */
        public final String phrase;
        /** What it should do (masked), "" when the user didn't say. */
        public final String expected;

        Entry(long at, String phrase, String expected) {
            this.at = at;
            this.phrase = phrase;
            this.expected = expected;
        }

        static Entry parse(String line) {
            String[] f = line.split("\t", -1);
            if (f.length < 3 || f[1].isEmpty()) return null;
            try {
                return new Entry(Long.parseLong(f[0]), f[1], f[2]);
            } catch (NumberFormatException e) {
                return null;
            }
        }
    }

    /** The masked form that would be stored, or null when the sentence may never be stored (a secret, empty). Pure. */
    public static String preview(String sentence) {
        if (sentence == null || sentence.trim().isEmpty()) return null;
        if (Secrets.isSecret(sentence) || Secrets.containsPrivate(sentence)) return null;
        String m = PrivateLines.clean(Masker.mask(sentence));
        return m.isEmpty() || Secrets.isSecret(m) ? null : m;
    }

    /**
     * Stores a CONFIRMED phrase (call only after the user said yes to the read-back of {@link #preview}). Returns the stored
     * masked form, or null when refused.
     */
    public static String addConfirmed(Context c, String sentence, String expected, long now) {
        String p = preview(sentence);
        if (p == null) return null;
        String e = expected == null || expected.trim().isEmpty() ? "" : preview(expected);
        for (Entry old : list(c)) if (old.phrase.equals(p)) return p;
        LINES.add(c, now + "\t" + p + "\t" + (e == null ? "" : e));
        return p;
    }

    public static List<Entry> list(Context c) {
        List<Entry> out = new ArrayList<>();
        for (String line : LINES.all(c)) {
            Entry e = Entry.parse(line);
            if (e != null) out.add(e);
        }
        return out;
    }

    public static int remove(Context c, Collection<Long> ats) {
        List<String> kept = new ArrayList<>();
        int n = 0;
        for (Entry e : list(c)) {
            if (ats.contains(e.at)) n++;
            else kept.add(e.at + "\t" + e.phrase + "\t" + e.expected);
        }
        if (n > 0) LINES.save(c, kept);
        return n;
    }

    public static int wipe(Context c) {
        return LINES.wipe(c);
    }

    /** One line per entry, "phrase<TAB>expected", for the debug export into the pinned suites. */
    public static String export(Context c) {
        StringBuilder sb = new StringBuilder();
        for (Entry e : list(c)) sb.append(e.phrase).append('\t').append(e.expected).append('\n');
        return sb.toString();
    }
}
