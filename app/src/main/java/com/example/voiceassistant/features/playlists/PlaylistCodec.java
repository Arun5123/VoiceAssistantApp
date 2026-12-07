package com.example.voiceassistant.features.playlists;

import com.example.voiceassistant.features.playlists.PlaylistModel.Group;
import com.example.voiceassistant.features.playlists.PlaylistModel.Song;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure text codec for play groups, one record per line, tab-separated:
 * {@code G<TAB>name} starts a group, {@code S<TAB>key<TAB>title<TAB>artist} adds a song to the last group.
 * Tabs, newlines and backslashes inside a field are escaped, so any name survives. Reading is tolerant:
 * a bad line is skipped, never an exception.
 */
public final class PlaylistCodec {
    private PlaylistCodec() {
    }

    public static String encode(List<Group> groups) {
        StringBuilder b = new StringBuilder();
        for (Group g : groups) {
            b.append("G\t").append(esc(g.name())).append('\n');
            for (Song s : g.songs()) {
                b.append("S\t").append(esc(s.key)).append('\t').append(esc(s.title)).append('\t')
                        .append(esc(s.artist)).append('\n');
            }
        }
        return b.toString();
    }

    public static List<Group> decode(String raw) {
        List<Group> out = new ArrayList<>();
        if (raw == null || raw.isEmpty()) return out;
        Group cur = null;
        for (String line : raw.split("\n")) {
            try {
                String[] f = line.split("\t", -1);
                if (f.length == 2 && f[0].equals("G")) {
                    String name = PlaylistModel.cleanName(unesc(f[1]));
                    cur = name.isEmpty() ? null : new Group(name);
                    if (cur != null) out.add(cur);
                } else if (f.length == 4 && f[0].equals("S") && cur != null && !f[1].isEmpty()) {
                    cur.songs.add(new Song(unesc(f[1]), unesc(f[2]), unesc(f[3])));
                }
            } catch (RuntimeException e) {
                // A damaged line is skipped; the rest of the groups still load.
            }
        }
        return out;
    }

    static String esc(String s) {
        StringBuilder b = new StringBuilder();
        for (char ch : s.toCharArray()) {
            switch (ch) {
                case '\\': b.append("\\\\"); break;
                case '\t': b.append("\\t"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                default: b.append(ch);
            }
        }
        return b.toString();
    }

    static String unesc(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '\\' && i + 1 < s.length()) {
                char n = s.charAt(++i);
                switch (n) {
                    case 't': b.append('\t'); break;
                    case 'n': b.append('\n'); break;
                    case 'r': b.append('\r'); break;
                    case '\\': b.append('\\'); break;
                    default: b.append('\\').append(n);
                }
            } else {
                b.append(ch);
            }
        }
        return b.toString();
    }
}
