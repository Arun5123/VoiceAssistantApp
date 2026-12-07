package com.example.voiceassistant.features.world;

import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The on-device analysis: normalise, group the same story from different publishers, importance, place and sentiment.
 * No network, no model. Pure Java.
 */
public final class WorldAnalyzer {
    private WorldAnalyzer() {}

    static final long HOUR = 3_600_000L;
    /** Stories this young are grouped again on every refresh; older ones keep the group they have. */
    static final long CLUSTER_WINDOW_MS = 72 * HOUR;
    /** A story is "breaking" while it is at most this old. */
    public static final long BREAKING_AGE_MS = 2 * HOUR;
    public static final int BREAKING_SCORE = 50;

    private static final Set<String> STOP = new HashSet<>(Arrays.asList(
            "the", "an", "of", "to", "in", "on", "for", "and", "with", "at", "by", "from", "as", "is", "are", "was", "were", "after",
            "over", "says", "say", "said", "new", "how", "why", "what", "will", "has", "have", "its", "his", "her", "their", "this",
            "that", "amid", "into", "than", "but", "not", "news", "live", "updates", "update", "today", "latest", "you", "your",
            "who", "when", "all", "may", "can", "could", "would", "set", "out", "up", "get", "gets"));

    private static final Map<String, Integer> KEYWORDS = new LinkedHashMap<>();

    static {
        String[] hard = {"breaking", "earthquake", "tsunami", "cyclone", "explosion", "blast", "assassination", "hijack"};
        for (String k : hard) KEYWORDS.put(k, 25);
        String[] big = {"killed", "attack", "attacked", "war", "ceasefire", "election", "elections", "landslide", "flood", "floods",
                "crash", "crashes", "resigns", "resignation", "evacuated", "evacuation", "invasion", "airstrike", "missile", "shooting",
                "outbreak", "collapse", "collapses", "rbi", "repo", "budget", "verdict"};
        for (String k : big) KEYWORDS.put(k, 14);
        String[] mid = {"dead", "dies", "death", "deaths", "fire", "arrested", "arrest", "protest", "protests", "sensex", "nifty",
                "supreme", "president", "minister", "alert", "warning", "storm", "rain", "heatwave", "results", "sanctions", "talks"};
        for (String k : mid) KEYWORDS.put(k, 8);
    }

    private static final Set<String> NEG = new HashSet<>(Arrays.asList(
            "killed", "dead", "dies", "death", "deaths", "attack", "attacked", "war", "crash", "crashes", "collapse", "collapses",
            "flood", "floods", "quake", "earthquake", "blast", "fire", "crisis", "falls", "fall", "slump", "plunge", "plunges",
            "protest", "protests", "violence", "arrested", "arrest", "scam", "fraud", "cyclone", "storm", "strike", "injured",
            "missing", "ban", "warns", "warning", "threat", "loss", "losses", "tension", "tensions", "shooting", "missile", "outbreak"));
    private static final Set<String> POS = new HashSet<>(Arrays.asList(
            "win", "wins", "won", "victory", "record", "rises", "rise", "surge", "surges", "gains", "gain", "rally", "boost",
            "success", "launches", "launch", "approves", "approved", "deal", "peace", "ceasefire", "relief", "recovery", "growth",
            "award", "rescued", "celebrates", "wins", "triumph", "breakthrough", "welcomes", "cut", "cuts"));

    // ------------------------------------------------------------------ text

    /** Lower case letters and digits only, single spaces. */
    public static String normalise(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        boolean space = true;
        for (char ch : s.toLowerCase(Locale.ROOT).toCharArray()) {
            if (Character.isLetterOrDigit(ch)) {
                sb.append(ch);
                space = false;
            } else if (!space) {
                sb.append(' ');
                space = true;
            }
        }
        return sb.toString().trim();
    }

    /** A short stable id for a headline. */
    public static String idOf(String title) {
        String n = normalise(title);
        return Long.toHexString(n.hashCode() & 0xffffffffL) + Integer.toHexString(n.length());
    }

    static Set<String> tokens(String title) {
        Set<String> out = new LinkedHashSet<>();
        for (String w : normalise(title).split(" ")) {
            if (w.length() > 2 && !STOP.contains(w)) out.add(w);
        }
        return out;
    }

    /** True when two headlines tell the same story. */
    public static boolean sameStory(Set<String> a, Set<String> b) {
        if (a.isEmpty() || b.isEmpty()) return false;
        int shared = 0;
        for (String w : a) if (b.contains(w)) shared++;
        if (shared < 2) return false;
        int union = a.size() + b.size() - shared;
        double jaccard = shared / (double) union;
        double overlap = shared / (double) Math.min(a.size(), b.size());
        return jaccard >= 0.5 || (shared >= 3 && overlap >= 0.6);
    }

    // ------------------------------------------------------------------ scores

    /** Keyword weight of a headline, at most 45. */
    public static int keywordScore(String title) {
        int sum = 0;
        for (String w : normalise(title).split(" ")) {
            Integer v = KEYWORDS.get(w);
            if (v != null) sum += v;
        }
        return Math.min(45, sum);
    }

    /** -1, 0 or 1. */
    public static int sentiment(String title) {
        int score = 0;
        for (String w : normalise(title).split(" ")) {
            if (NEG.contains(w)) score--;
            if (POS.contains(w)) score++;
        }
        return Integer.signum(score);
    }

    /** 0 to 100: publishers carrying it, strong words, how fresh it is. */
    public static int importance(String title, int sources, long ageMs) {
        int s = 10 + Math.min(36, Math.max(0, sources - 1) * 12) + keywordScore(title);
        if (ageMs < HOUR) s += 15;
        else if (ageMs < 3 * HOUR) s += 8;
        else if (ageMs < 12 * HOUR) s += 0;
        else if (ageMs < 24 * HOUR) s -= 8;
        else s -= 20;
        return Math.max(0, Math.min(100, s));
    }

    /** Breaking: scored high, at most two hours old, and several publishers or a strong word. */
    public static boolean isBreaking(WorldItem it, long now) {
        long age = now - it.when();
        if (age > BREAKING_AGE_MS || age < -HOUR) return false;
        return it.importance >= BREAKING_SCORE && (it.sources >= 2 || keywordScore(it.title) >= 14);
    }

    // ------------------------------------------------------------------ whole list

    /**
     * Groups the same story (recent items only), then sets place, sentiment, publisher count and importance on every item.
     * Changes the items in place.
     */
    public static void rescore(List<WorldItem> items, long now) {
        int n = items.size();
        int[] parent = new int[n];
        Set<String>[] tok = newSets(n);
        for (int i = 0; i < n; i++) {
            parent[i] = i;
            tok[i] = tokens(items.get(i).title);
        }
        for (int i = 0; i < n; i++) {
            WorldItem a = items.get(i);
            if (now - a.when() > CLUSTER_WINDOW_MS) continue;
            for (int j = i + 1; j < n; j++) {
                WorldItem b = items.get(j);
                if (now - b.when() > CLUSTER_WINDOW_MS) continue;
                if (sameStory(tok[i], tok[j])) union(parent, i, j);
            }
        }
        // the group is named after its earliest member
        Map<Integer, Integer> earliest = new LinkedHashMap<>();
        Map<Integer, Set<String>> publishers = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) {
            int r = find(parent, i);
            Integer e = earliest.get(r);
            if (e == null || items.get(i).when() < items.get(e).when()) earliest.put(r, i);
            Set<String> p = publishers.get(r);
            if (p == null) {
                p = new HashSet<>();
                publishers.put(r, p);
            }
            p.add(items.get(i).source.isEmpty() ? items.get(i).id : normalise(items.get(i).source));
        }
        for (int i = 0; i < n; i++) {
            WorldItem it = items.get(i);
            int r = find(parent, i);
            if (now - it.when() <= CLUSTER_WINDOW_MS) {
                it.clusterId = items.get(earliest.get(r)).id;
                it.sources = Math.max(1, publishers.get(r).size());
            }
            it.place = WorldPlaces.of(it.title, it.feed);
            it.sentiment = sentiment(it.title);
            it.importance = importance(it.title, it.sources, now - it.when());
        }
    }

    @SuppressWarnings("unchecked")
    private static Set<String>[] newSets(int n) {
        return (Set<String>[]) new Set[n];
    }

    private static int find(int[] p, int x) {
        while (p[x] != x) {
            p[x] = p[p[x]];
            x = p[x];
        }
        return x;
    }

    private static void union(int[] p, int a, int b) {
        int ra = find(p, a);
        int rb = find(p, b);
        if (ra != rb) p[rb] = ra;
    }
}
