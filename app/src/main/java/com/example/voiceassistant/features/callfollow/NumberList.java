package com.example.voiceassistant.features.callfollow;

import java.util.LinkedHashMap;
import java.util.Map;

/** A small list of numbers with an optional "until" time, as one string: "9876543210=1700000000000;...". Pure. */
final class NumberList {
    private NumberList() {}

    static final int MAX = 300;
    /** No expiry. */
    static final long FOREVER = Long.MAX_VALUE;

    static Map<String, Long> decode(String s) {
        Map<String, Long> m = new LinkedHashMap<>();
        if (s == null) return m;
        for (String part : s.split(";")) {
            int eq = part.indexOf('=');
            if (eq <= 0) continue;
            try {
                m.put(part.substring(0, eq), Long.parseLong(part.substring(eq + 1)));
            } catch (NumberFormatException ignored) {
                // a damaged entry is dropped
            }
        }
        return m;
    }

    static String encode(Map<String, Long> m) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Long> e : m.entrySet()) {
            if (sb.length() > 0) sb.append(';');
            sb.append(e.getKey()).append('=').append(e.getValue());
        }
        return sb.toString();
    }

    /** Adds or renews {@code key} until {@code until}, drops what is over and keeps the newest {@link #MAX}. */
    static Map<String, Long> put(Map<String, Long> m, String key, long until, long now) {
        Map<String, Long> out = new LinkedHashMap<>();
        for (Map.Entry<String, Long> e : m.entrySet()) {
            if (!e.getKey().equals(key) && e.getValue() > now) out.put(e.getKey(), e.getValue());
        }
        out.put(key, until);
        while (out.size() > MAX) out.remove(out.keySet().iterator().next());
        return out;
    }

    static boolean active(Map<String, Long> m, String key, long now) {
        Long until = m.get(key);
        return until != null && until > now;
    }
}
