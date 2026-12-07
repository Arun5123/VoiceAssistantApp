package com.example.voiceassistant.features.devkit;

import java.util.ArrayList;
import java.util.List;

/**
 * Just enough JSON reading for a few known fields (the unit-test classpath has no org.json). It finds
 * {@code "key":"value"} pairs anywhere in the text, honours escapes, and never throws.
 */
public final class MiniJson {
    private MiniJson() {}

    /** The first string value of {@code key} at or after {@code from}, or null. Escapes are decoded. */
    public static String string(String json, String key, int from) {
        if (json == null) return null;
        String needle = "\"" + key + "\"";
        int i = from;
        while ((i = json.indexOf(needle, i)) >= 0) {
            int j = i + needle.length();
            while (j < json.length() && Character.isWhitespace(json.charAt(j))) j++;
            if (j < json.length() && json.charAt(j) == ':') {
                j++;
                while (j < json.length() && Character.isWhitespace(json.charAt(j))) j++;
                if (j < json.length() && json.charAt(j) == '"') return readString(json, j + 1);
            }
            i = i + needle.length();
        }
        return null;
    }

    public static String string(String json, String key) {
        return string(json, key, 0);
    }

    /** Number or boolean or bare literal after the key, as text; null when absent or a string/object. */
    public static String literal(String json, String key) {
        if (json == null) return null;
        String needle = "\"" + key + "\"";
        int i = json.indexOf(needle);
        while (i >= 0) {
            int j = i + needle.length();
            while (j < json.length() && Character.isWhitespace(json.charAt(j))) j++;
            if (j < json.length() && json.charAt(j) == ':') {
                j++;
                while (j < json.length() && Character.isWhitespace(json.charAt(j))) j++;
                int k = j;
                while (k < json.length() && ",}] \n\r\t".indexOf(json.charAt(k)) < 0) k++;
                String v = json.substring(j, k);
                return v.startsWith("\"") || v.startsWith("{") || v.startsWith("[") ? null : v;
            }
            i = json.indexOf(needle, i + needle.length());
        }
        return null;
    }

    /** Every string value of {@code key}, in order. */
    public static List<String> strings(String json, String key) {
        List<String> out = new ArrayList<>();
        int from = 0;
        while (json != null) {
            String needle = "\"" + key + "\"";
            int i = json.indexOf(needle, from);
            if (i < 0) break;
            String v = string(json, key, i);
            if (v == null) break;
            out.add(v);
            from = i + needle.length();
        }
        return out;
    }

    private static String readString(String s, int start) {
        StringBuilder sb = new StringBuilder();
        for (int i = start; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '"') return sb.toString();
            if (ch != '\\') {
                sb.append(ch);
                continue;
            }
            if (++i >= s.length()) break;
            char n = s.charAt(i);
            switch (n) {
                case 'n': sb.append('\n'); break;
                case 'r': sb.append('\r'); break;
                case 't': sb.append('\t'); break;
                case 'b': sb.append('\b'); break;
                case 'f': sb.append('\f'); break;
                case 'u':
                    if (i + 4 < s.length()) {
                        try {
                            sb.append((char) Integer.parseInt(s.substring(i + 1, i + 5), 16));
                        } catch (NumberFormatException e) {
                            sb.append('?');
                        }
                        i += 4;
                    }
                    break;
                default: sb.append(n);
            }
        }
        return sb.toString();
    }

    /** The flat objects of a top-level array, as raw text ("{...}" without nested braces). */
    public static List<String> objects(String json) {
        List<String> out = new ArrayList<>();
        if (json == null) return out;
        int depth = 0;
        int start = -1;
        boolean inString = false;
        for (int i = 0; i < json.length(); i++) {
            char ch = json.charAt(i);
            if (inString) {
                if (ch == '\\') i++;
                else if (ch == '"') inString = false;
                continue;
            }
            if (ch == '"') inString = true;
            else if (ch == '{') {
                if (depth++ == 0) start = i;
            } else if (ch == '}' && depth > 0 && --depth == 0 && start >= 0) {
                out.add(json.substring(start, i + 1));
            }
        }
        return out;
    }
}
