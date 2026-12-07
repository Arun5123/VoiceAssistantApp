package com.example.voiceassistant.features.callnotes;

import java.util.ArrayList;
import java.util.List;

/**
 * One thing the user wanted to remember from a phone call ("Ravi will send the papers by Friday"),
 * tied to the person. Stored as tab-separated lines so the format is unit-tested without org.json.
 */
final class CallNote {
    /** Contact name, or "" for an unsaved number. */
    final String name;
    final String number;
    /** When the call ended. */
    final long at;
    final long seconds;
    final String text;

    CallNote(String name, String number, long at, long seconds, String text) {
        this.name = name == null ? "" : name.trim();
        this.number = number == null ? "" : number.trim();
        this.at = at;
        this.seconds = seconds;
        this.text = text == null ? "" : text.trim();
    }

    /** At most this many notes are kept (oldest dropped). */
    static final int MAX = 300;

    static String encode(List<CallNote> notes) {
        StringBuilder sb = new StringBuilder();
        for (CallNote n : notes) {
            sb.append(n.at).append('\t').append(n.seconds).append('\t').append(safe(n.name)).append('\t')
                    .append(safe(n.number)).append('\t').append(safe(n.text)).append('\n');
        }
        return sb.toString();
    }

    static List<CallNote> decode(String text) {
        List<CallNote> out = new ArrayList<>();
        if (text == null) return out;
        for (String line : text.split("\n")) {
            String[] f = line.split("\t", -1);
            if (f.length < 5) continue;
            try {
                out.add(new CallNote(f[2], f[3], Long.parseLong(f[0]), Long.parseLong(f[1]), f[4]));
            } catch (NumberFormatException ignored) {
                // a damaged line is dropped, the rest survive
            }
        }
        return out;
    }

    /** Appends {@code note}, keeping the newest {@link #MAX}. */
    static List<CallNote> add(List<CallNote> notes, CallNote note) {
        List<CallNote> out = new ArrayList<>(notes);
        out.add(note);
        while (out.size() > MAX) out.remove(0);
        return out;
    }

    private static String safe(String s) {
        return s == null ? "" : s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ');
    }
}
