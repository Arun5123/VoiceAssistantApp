package com.example.voiceassistant.features.music;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The user's mood tags as one text value: one "key TAB mood" line per song. Plain text rather than
 * JSON so it can be tested without org.json. Keys are content URIs, which never hold tabs or newlines.
 */
public final class MusicTagCodec {
    private MusicTagCodec() {}

    public static String encode(Map<String, String> tags) {
        StringBuilder b = new StringBuilder();
        if (tags == null) return "";
        for (Map.Entry<String, String> e : tags.entrySet()) {
            String k = e.getKey();
            String v = e.getValue();
            if (k == null || v == null || k.indexOf('\t') >= 0 || k.indexOf('\n') >= 0) continue;
            if (!MusicMoods.ALL.contains(v)) continue;
            if (b.length() > 0) b.append('\n');
            b.append(k).append('\t').append(v);
        }
        return b.toString();
    }

    /** Lines that are not "key TAB known-mood" are skipped. Never null. */
    public static Map<String, String> decode(String text) {
        Map<String, String> out = new LinkedHashMap<>();
        if (text == null || text.isEmpty()) return out;
        for (String line : text.split("\n")) {
            int tab = line.lastIndexOf('\t');
            if (tab <= 0 || tab == line.length() - 1) continue;
            String key = line.substring(0, tab);
            String mood = line.substring(tab + 1).trim();
            if (MusicMoods.ALL.contains(mood)) out.put(key, mood);
        }
        return out;
    }
}
