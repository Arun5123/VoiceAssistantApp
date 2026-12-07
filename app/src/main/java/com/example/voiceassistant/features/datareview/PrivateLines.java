package com.example.voiceassistant.features.datareview;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/**
 * A short list of tab-separated lines in the private preferences file "datareview_private" (the misses list and the replay
 * corpus). That file is excluded from cloud backup and device transfer (backup_rules.xml / data_extraction_rules.xml, see
 * NEEDS-owner.md), so these words never leave the phone.
 */
final class PrivateLines {
    static final String PREFS = "datareview_private";

    private final String key;
    private final int max;

    PrivateLines(String key, int max) {
        this.key = key;
        this.max = max;
    }

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    synchronized List<String> all(Context c) {
        List<String> out = new ArrayList<>();
        String raw = prefs(c).getString(key, "");
        if (raw == null || raw.isEmpty()) return out;
        for (String line : raw.split("\n")) if (!line.isEmpty()) out.add(line);
        return out;
    }

    synchronized void save(Context c, List<String> lines) {
        int from = Math.max(0, lines.size() - max);
        StringBuilder sb = new StringBuilder();
        for (String l : lines.subList(from, lines.size())) sb.append(l.replace('\n', ' ')).append('\n');
        // commit, not apply: a wipe the user asked for must be on disk before Jarvis says it's gone
        prefs(c).edit().putString(key, sb.toString()).commit();
    }

    synchronized void add(Context c, String line) {
        List<String> all = all(c);
        all.add(line);
        save(c, all);
    }

    synchronized int wipe(Context c) {
        int n = all(c).size();
        prefs(c).edit().remove(key).commit();
        return n;
    }

    static String clean(String s) {
        return s == null ? "" : s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim();
    }
}
