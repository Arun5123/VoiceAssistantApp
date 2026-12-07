package com.example.voiceassistant.features.phonehealth;

import java.util.Locale;

/** Byte counts and durations worded for speech ("1.4 GB", "350 MB", "2 hours 10 minutes"). */
final class Sizes {
    private Sizes() {}

    static final long MB = 1024L * 1024L;
    static final long GB = 1024L * MB;

    static String bytes(long b) {
        if (b >= 10 * GB) return Math.round(b / (double) GB) + " GB";
        if (b >= GB) return trim(String.format(Locale.US, "%.1f", b / (double) GB)) + " GB";
        if (b >= MB) return Math.max(1, Math.round(b / (double) MB)) + " MB";
        if (b > 0) return Math.max(1, Math.round(b / 1024.0)) + " KB";
        return "0 MB";
    }

    private static String trim(String s) {
        return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
    }

    static String duration(long ms, boolean ta) {
        long min = Math.round(ms / 60000.0);
        long h = min / 60, m = min % 60;
        if (ta) {
            if (h == 0) return m + " நிமிடம்";
            return h + " மணி" + (m > 0 ? " " + m + " நிமிடம்" : "");
        }
        if (h == 0) return m + (m == 1 ? " minute" : " minutes");
        return h + (h == 1 ? " hour" : " hours") + (m > 0 ? " " + m + (m == 1 ? " minute" : " minutes") : "");
    }

    /** "A, B and C" / "A, B மற்றும் C". */
    static String join(java.util.List<String> parts, boolean ta) {
        if (parts.isEmpty()) return "";
        if (parts.size() == 1) return parts.get(0);
        return String.join(", ", parts.subList(0, parts.size() - 1)) + (ta ? " மற்றும் " : " and ") + parts.get(parts.size() - 1);
    }
}
