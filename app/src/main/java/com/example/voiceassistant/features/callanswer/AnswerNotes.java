package com.example.voiceassistant.features.callanswer;

import android.content.Context;

import com.example.voiceassistant.features.api.JsonStore;

/**
 * Writes the answered call into the call notes in their own file format (store "callnotes", key "notes": one line per note,
 * tab-separated: time, seconds, name, number, text; newest last; at most 300), so "what did Ravi say on the call" and
 * "read my call notes" find it. The format is the one features/callnotes/CallNote uses.
 */
final class AnswerNotes {
    private AnswerNotes() {}

    static final int MAX = 300;

    /** The line for one note. */
    static String line(long at, long seconds, String name, String number, String text) {
        return at + "\t" + seconds + "\t" + safe(name) + "\t" + safe(number) + "\t" + safe(text) + "\n";
    }

    /** {@code existing} with {@code line} added and trimmed to the newest {@link #MAX} lines. */
    static String append(String existing, String line) {
        String all = (existing == null ? "" : existing) + line;
        String[] lines = all.split("\n");
        if (lines.length <= MAX) return all;
        StringBuilder sb = new StringBuilder();
        for (int i = lines.length - MAX; i < lines.length; i++) sb.append(lines[i]).append('\n');
        return sb.toString();
    }

    static synchronized void save(Context c, long at, long seconds, String name, String number, String text) {
        JsonStore s = JsonStore.of(c, "callnotes");
        s.put("notes", append(s.string("notes", ""), line(at, seconds, name, number, text)));
    }

    private static String safe(String s) {
        return s == null ? "" : s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim();
    }
}
