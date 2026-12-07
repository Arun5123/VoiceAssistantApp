package com.example.voiceassistant.features.groupmsg;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Finds the chat group the user means from what was spoken ("family", "office") among the groups
 * Jarvis has seen in notifications, using the user's saved names first ("family group means
 * Kutty Family"). Pure logic, unit-tested.
 */
final class GroupMatcher {
    private GroupMatcher() {}

    /** A chat group as the app titles it. */
    static final class Group {
        final String title;
        /** Package of the app it lives in; "" when unknown (a saved name never seen in a notification). */
        final String app;
        final long lastSeen;

        Group(String title, String app, long lastSeen) {
            this.title = title == null ? "" : title.trim();
            this.app = app == null ? "" : app;
            this.lastSeen = lastSeen;
        }

        @Override
        public String toString() {
            return title + " (" + app + ")";
        }
    }

    /** The outcome: one group, several to choose from, or none. */
    static final class Result {
        final Group best;
        final List<Group> choices;
        final boolean viaAlias;

        Result(Group best, List<Group> choices, boolean viaAlias) {
            this.best = best;
            this.choices = choices == null ? Collections.emptyList() : choices;
            this.viaAlias = viaAlias;
        }

        boolean found() {
            return best != null;
        }

        boolean ambiguous() {
            return best == null && choices.size() > 1;
        }
    }

    /**
     * @param spoken  the group as spoken ("family", "kutty family")
     * @param app     package the user named, or "" for any app
     * @param aliases saved short names -> real titles (keys normalised by {@link #norm})
     * @param known   groups seen in notifications, any order
     */
    static Result match(String spoken, String app, Map<String, String> aliases, List<Group> known) {
        String want = norm(spoken);
        if (want.isEmpty()) return new Result(null, null, false);
        List<Group> pool = new ArrayList<>();
        for (Group g : known) {
            if (g.title.isEmpty()) continue;
            if (!app.isEmpty() && !g.app.isEmpty() && !app.equals(g.app)) continue;
            pool.add(g);
        }
        // 1. The user's own name for it.
        String aliased = aliases == null ? null : aliases.get(want);
        if (aliased != null) {
            Group seen = newest(pool, norm(aliased));
            return new Result(seen != null ? seen : new Group(aliased, app, 0), null, true);
        }
        // 2. The exact title.
        Group exact = newest(pool, want);
        if (exact != null) return new Result(exact, null, false);
        // 3. Close titles, best score first; a clear winner or a short list to ask about.
        Map<String, Group> byTitle = new LinkedHashMap<>();
        Map<String, Double> scores = new LinkedHashMap<>();
        for (Group g : pool) {
            double s = score(want, norm(g.title));
            if (s <= 0) continue;
            String key = norm(g.title) + "|" + g.app;
            Group prev = byTitle.get(key);
            if (prev == null || g.lastSeen > prev.lastSeen) byTitle.put(key, g);
            scores.merge(key, s, Math::max);
        }
        if (scores.isEmpty()) return new Result(null, null, false);
        List<String> keys = new ArrayList<>(scores.keySet());
        keys.sort((a, b) -> {
            int c = Double.compare(scores.get(b), scores.get(a));
            return c != 0 ? c : Long.compare(byTitle.get(b).lastSeen, byTitle.get(a).lastSeen);
        });
        double top = scores.get(keys.get(0));
        List<Group> tied = new ArrayList<>();
        for (String k : keys) {
            if (top - scores.get(k) < 0.5 && tied.size() < 3) tied.add(byTitle.get(k));
        }
        if (tied.size() == 1) return new Result(tied.get(0), null, false);
        // The same title in two apps: ask which app only when the user didn't say.
        return new Result(null, tied, false);
    }

    /**
     * How well the spoken words fit a title, 0 for not at all. Every spoken word found in the
     * title (or as the start of a title word, "fam" -> "family") scores high; a near spelling of
     * the whole title ("kuty family") scores too.
     */
    static double score(String want, String title) {
        if (want.isEmpty() || title.isEmpty()) return 0;
        if (want.equals(title)) return 3;
        String[] ws = want.split(" ");
        String[] ts = title.split(" ");
        int found = 0;
        for (String w : ws) {
            if (isFiller(w)) {
                found++;
                continue;
            }
            for (String t : ts) {
                if (t.equals(w) || (w.length() >= 3 && t.startsWith(w)) || (t.length() >= 4 && w.length() >= 4 && similarity(t, w) >= 0.8)) {
                    found++;
                    break;
                }
            }
        }
        double words = 0;
        if (found == ws.length && !allFiller(ws)) {
            // Fewer extra title words: a closer fit ("family" fits "Family" better than "Family Friends 2019").
            words = 2 + (double) ws.length / Math.max(ws.length, ts.length);
        }
        double whole = similarity(want, title);
        double spelled = whole >= 0.8 ? 1.5 + whole : 0;
        return Math.max(words, spelled);
    }

    private static boolean isFiller(String w) {
        return w.equals("and") || w.equals("the") || w.equals("of") || w.equals("my");
    }

    private static boolean allFiller(String[] ws) {
        for (String w : ws) if (!isFiller(w)) return false;
        return true;
    }

    private static Group newest(List<Group> pool, String normTitle) {
        Group best = null;
        for (Group g : pool) {
            if (norm(g.title).equals(normTitle) && (best == null || g.lastSeen > best.lastSeen)) best = g;
        }
        return best;
    }

    /**
     * Lower case, accents and emoji dropped, "&" read as "and", spaces collapsed, a trailing
     * "group" removed: "Kutty Family ❤️" -> "kutty family", "Office Group" -> "office".
     */
    static String norm(String s) {
        if (s == null) return "";
        String t = Normalizer.normalize(s.replaceAll("[\\uFE00-\\uFE0F\\u200D]", ""), Normalizer.Form.NFD).replaceAll("(?<=[A-Za-z])\\p{M}+", "");
        t = t.toLowerCase(Locale.ROOT).replace("&", " and ");
        t = t.replaceAll("[^\\p{L}\\p{M}\\p{N} ]+", " ").replaceAll("\\s+", " ").trim();
        t = t.replaceAll("^(?:the|my|our) ", "");
        t = t.replaceAll(" (?:group|grp)$", "");
        return t.trim();
    }

    /** The group named by a chat notification title: "Family: Ravi" -> "Family", "Ravi @ Family" -> "Family"; null otherwise. */
    static String groupFromTitle(String title) {
        if (title == null) return null;
        String t = title.replaceAll("\\s*\\(\\d+ (?:new )?messages?\\)\\s*", " ").trim();
        int at = t.indexOf(" @ ");
        if (at > 0) return t.substring(at + 3).trim();
        int colon = t.indexOf(": ");
        if (colon > 0) return t.substring(0, colon).trim();
        return null;
    }

    /** Levenshtein similarity in 0..1. */
    static double similarity(String a, String b) {
        int n = a.length(), m = b.length();
        if (n == 0 && m == 0) return 1;
        int[] prev = new int[m + 1], cur = new int[m + 1];
        for (int j = 0; j <= m; j++) prev[j] = j;
        for (int i = 1; i <= n; i++) {
            cur[0] = i;
            for (int j = 1; j <= m; j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] tmp = prev;
            prev = cur;
            cur = tmp;
        }
        return 1.0 - (double) prev[m] / Math.max(n, m);
    }
}
