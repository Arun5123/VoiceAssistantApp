package com.example.voiceassistant.features.health;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Foreground time per app from UsageEvents, the way Digital Wellbeing counts it: an app is on
 * screen from ACTIVITY_RESUMED until it is paused, another app resumes or the screen goes off.
 */
final class ScreenTimeMath {
    private ScreenTimeMath() {}

    // Same values as android.app.usage.UsageEvents.Event.
    static final int ACTIVITY_RESUMED = 1;
    static final int ACTIVITY_PAUSED = 2;
    static final int ACTIVITY_STOPPED = 23;
    static final int SCREEN_INTERACTIVE = 15;
    static final int SCREEN_NON_INTERACTIVE = 16;
    static final int KEYGUARD_SHOWN = 17;
    static final int DEVICE_SHUTDOWN = 26;

    static final class Event {
        final String pkg;
        final String cls;
        final int type;
        final long time;

        Event(String pkg, String cls, int type, long time) {
            this.pkg = pkg;
            this.cls = cls == null ? "" : cls;
            this.type = type;
            this.time = time;
        }
    }

    /**
     * Milliseconds in the foreground per package between {@code start} and {@code end}. An app still
     * open at {@code end} counts up to {@code end} only if {@code openAtEnd} (the window is "now").
     * Activities are tracked one by one because switching screens inside an app interleaves
     * RESUMED/PAUSED/STOPPED events of the same package.
     */
    static Map<String, Long> foreground(List<Event> events, long start, long end, boolean openAtEnd) {
        Map<String, Long> out = new HashMap<>();
        for (Session s : sessions(events, start, end, openAtEnd)) add(out, s.pkg, s.to - s.from);
        return out;
    }

    /** One stretch of an app on screen. */
    static final class Session {
        final String pkg;
        final long from;
        final long to;

        Session(String pkg, long from, long to) {
            this.pkg = pkg;
            this.from = from;
            this.to = to;
        }
    }

    /** The stretches behind {@link #foreground}, in the order they ended. */
    static List<Session> sessions(List<Event> events, long start, long end, boolean openAtEnd) {
        List<Session> out = new ArrayList<>();
        Map<String, Set<String>> open = new HashMap<>();
        Map<String, Long> since = new HashMap<>();
        for (Event e : events) {
            if (e.time < start || e.time > end) continue;
            switch (e.type) {
                case ACTIVITY_RESUMED: {
                    // One app on screen at a time: another app resuming ends the previous one.
                    for (String other : new ArrayList<>(open.keySet())) {
                        if (!other.equals(e.pkg)) close(out, open, since, other, e.time);
                    }
                    Set<String> set = open.computeIfAbsent(e.pkg, k -> new HashSet<>());
                    if (set.isEmpty()) since.put(e.pkg, e.time);
                    set.add(e.cls);
                    break;
                }
                case ACTIVITY_PAUSED:
                case ACTIVITY_STOPPED: {
                    Set<String> set = open.get(e.pkg);
                    if (set != null && set.remove(e.cls) && set.isEmpty()) close(out, open, since, e.pkg, e.time);
                    break;
                }
                case SCREEN_NON_INTERACTIVE:
                case KEYGUARD_SHOWN:
                case DEVICE_SHUTDOWN:
                    for (String pkg : new ArrayList<>(open.keySet())) close(out, open, since, pkg, e.time);
                    break;
                default:
                    break;
            }
        }
        if (openAtEnd) {
            for (String pkg : new ArrayList<>(open.keySet())) close(out, open, since, pkg, end);
        }
        return out;
    }

    private static void close(List<Session> out, Map<String, Set<String>> open, Map<String, Long> since,
                              String pkg, long at) {
        open.remove(pkg);
        Long from = since.remove(pkg);
        if (from != null && at > from) out.add(new Session(pkg, from, at));
    }

    private static void add(Map<String, Long> out, String pkg, long ms) {
        if (ms <= 0) return;
        out.merge(pkg, ms, Long::sum);
    }

    static long total(Map<String, Long> usage) {
        long sum = 0;
        for (long v : usage.values()) sum += v;
        return sum;
    }

    /** Packages sorted by time, longest first. */
    static List<Map.Entry<String, Long>> ranked(Map<String, Long> usage) {
        List<Map.Entry<String, Long>> list = new ArrayList<>(usage.entrySet());
        list.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
        return list;
    }

    /** "2 hours 5 minutes" / "2 மணி 5 நிமிடம்"; under a minute is "less than a minute". */
    static String duration(long ms, boolean tamil) {
        long minutes = Math.round(ms / 60000.0);
        long h = minutes / 60;
        long m = minutes % 60;
        if (tamil) {
            if (minutes < 1) return "ஒரு நிமிடத்துக்கும் குறைவு";
            if (h == 0) return m + " நிமிடம்";
            return h + " மணி" + (m > 0 ? " " + m + " நிமிடம்" : " நேரம்");
        }
        if (minutes < 1) return "less than a minute";
        String hs = h == 1 ? "1 hour" : h + " hours";
        String ms2 = m == 1 ? "1 minute" : m + " minutes";
        if (h == 0) return ms2;
        return m == 0 ? hs : hs + " " + ms2;
    }

    /**
     * Best app for a spoken name among {package -> label}; null when nothing is close. Exact label,
     * then label starting with / containing the name, then a fuzzy match.
     */
    static String bestMatch(String spoken, Map<String, String> labels) {
        if (spoken == null || labels.isEmpty()) return null;
        String want = squash(spoken);
        if (want.isEmpty()) return null;
        String best = null;
        int bestScore = 0;
        for (Map.Entry<String, String> e : labels.entrySet()) {
            String label = squash(e.getValue());
            if (label.isEmpty()) continue;
            int score;
            if (label.equals(want)) score = 100;
            else if (label.startsWith(want) || want.startsWith(label) && label.length() >= 4) score = 80;
            else if (label.contains(want) && want.length() >= 4) score = 60;
            else {
                double sim = similarity(label, want);
                score = sim >= 0.75 ? (int) (sim * 50) : 0;
            }
            // Prefer the shorter label on ties ("YouTube" over "YouTube Music").
            if (score > bestScore || (score == bestScore && score > 0 && best != null
                    && label.length() < squash(labels.get(best)).length())) {
                bestScore = score;
                best = e.getKey();
            }
        }
        return bestScore > 0 ? best : null;
    }

    /** Lower-case letters and digits only, so "Insta gram" matches "Instagram". */
    static String squash(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
    }

    /** 1 - normalised Levenshtein distance. */
    static double similarity(String a, String b) {
        int[] prev = new int[b.length() + 1];
        int[] cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] t = prev;
            prev = cur;
            cur = t;
        }
        int max = Math.max(a.length(), b.length());
        return max == 0 ? 1 : 1.0 - (double) prev[b.length()] / max;
    }
}
