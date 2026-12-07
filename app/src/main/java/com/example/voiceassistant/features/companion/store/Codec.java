package com.example.voiceassistant.features.companion.store;

import java.util.ArrayList;
import java.util.List;

/**
 * One record per line: nine tab-separated fields with \\, \t, \n and \r escaped. Plain text on purpose (org.json is only a stub in
 * JVM tests); the whole file is encrypted before it touches the disk.
 */
public final class Codec {
    private Codec() {}

    private static final String VERSION = "1";

    public static String encode(MsgRecord r) {
        return VERSION + "\t" + esc(r.id) + "\t" + r.source.name() + "\t" + esc(r.account) + "\t" + esc(r.sender) + "\t" + esc(r.thread)
                + "\t" + esc(r.text) + "\t" + r.timeMillis + "\t" + esc(r.notifKey) + "\t" + r.labels;
    }

    /** The record, or null for a malformed line. */
    public static MsgRecord decode(String line) {
        if (line == null) return null;
        String[] f = line.split("\t", -1);
        if (f.length != 10 || !VERSION.equals(f[0])) return null;
        try {
            return new MsgRecord(unesc(f[1]), Source.parse(f[2]), unesc(f[3]), unesc(f[4]), unesc(f[5]), unesc(f[6]),
                    Long.parseLong(f[7]), unesc(f[8]), Integer.parseInt(f[9]));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static String encodeAll(List<MsgRecord> all) {
        StringBuilder sb = new StringBuilder();
        for (MsgRecord r : all) sb.append(encode(r)).append('\n');
        return sb.toString();
    }

    public static List<MsgRecord> decodeAll(String text) {
        List<MsgRecord> out = new ArrayList<>();
        if (text == null || text.isEmpty()) return out;
        for (String line : text.split("\n")) {
            MsgRecord r = decode(line);
            if (r != null) out.add(r);
        }
        return out;
    }

    static String esc(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            switch (ch) {
                case '\\': sb.append("\\\\"); break;
                case '\t': sb.append("\\t"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                default: sb.append(ch);
            }
        }
        return sb.toString();
    }

    static String unesc(String s) {
        if (s.indexOf('\\') < 0) return s;
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '\\' && i + 1 < s.length()) {
                char n = s.charAt(++i);
                sb.append(n == 't' ? '\t' : n == 'n' ? '\n' : n == 'r' ? '\r' : n);
            } else {
                sb.append(ch);
            }
        }
        return sb.toString();
    }
}
