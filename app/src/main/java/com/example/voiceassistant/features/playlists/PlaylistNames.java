package com.example.voiceassistant.features.playlists;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pure name matching for play groups: spacing, case, a plural s and small slips count as the same name
 * ("work out" finds "Workout", "my car songs" finds "Car"). Two close names never get a guess: a tie returns null.
 */
public final class PlaylistNames {
    private static final String AMBIGUOUS = "\u0000ambiguous";

    private PlaylistNames() {
    }

    /** Letters, digits and Tamil vowel signs, lower case; everything else dropped. "Work out" becomes "workout". */
    public static String compact(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder();
        for (char ch : s.toLowerCase(Locale.ROOT).toCharArray()) {
            if (keep(ch)) b.append(ch);
        }
        return b.toString();
    }

    private static boolean keep(char ch) {
        if (Character.isLetterOrDigit(ch)) return true;
        int type = Character.getType(ch);
        return type == Character.NON_SPACING_MARK || type == Character.COMBINING_SPACING_MARK
                || type == Character.ENCLOSING_MARK;
    }

    /** The comparison key: compact, with one trailing plural s dropped ("Workouts" and "Workout" share it). */
    public static String key(String s) {
        String k = compact(s);
        return k.length() > 3 && k.endsWith("s") ? k.substring(0, k.length() - 1) : k;
    }

    /** Whether two names are the same group name (case, spacing and plural ignored). */
    public static boolean same(String a, String b) {
        String ka = key(a);
        return !ka.isEmpty() && ka.equals(key(b));
    }

    /** Lower-case words of a phrase; apostrophes vanish ("what's" is "whats") and punctuation splits. */
    static List<String> words(String s) {
        List<String> out = new ArrayList<>();
        if (s == null) return out;
        for (String w : s.toLowerCase(Locale.ROOT).replace("'", "").split("[^\\p{L}\\p{N}\\p{M}]+")) {
            if (!w.isEmpty()) out.add(w);
        }
        return out;
    }

    /** The phrase with single spaces between its words, case kept (for captured names). */
    public static String spaced(String s) {
        if (s == null) return "";
        List<String> out = new ArrayList<>();
        for (String w : s.replace("'", "").split("[^\\p{L}\\p{N}\\p{M}]+")) {
            if (!w.isEmpty()) out.add(w);
        }
        return String.join(" ", out);
    }

    /**
     * The spoken name as candidates: the whole phrase first, then the phrase with the owner's filler taken off:
     * leading "the", "my", "group", "playlist"; trailing "group", "playlist"; and "songs" or "tracks" only after "my".
     * Articles such as "a" are never taken off, so "play a happy song" does not turn into the group "Happy".
     */
    static List<String> candidates(String spoken) {
        List<String> words = words(spoken);
        List<String> out = new ArrayList<>();
        if (words.isEmpty()) return out;
        out.add(String.join(" ", words));
        int from = 0;
        int to = words.size();
        boolean my = false;
        while (from < to && isLeadingFiller(words.get(from))) {
            if (words.get(from).equals("my")) my = true;
            from++;
        }
        while (to > from && (words.get(to - 1).equals("group") || words.get(to - 1).equals("playlist")
                || (my && (words.get(to - 1).equals("songs") || words.get(to - 1).equals("song")
                || words.get(to - 1).equals("tracks"))))) {
            to--;
        }
        if (from < to) {
            String stripped = String.join(" ", words.subList(from, to));
            if (!stripped.equals(out.get(0))) out.add(stripped);
        }
        return out;
    }

    private static boolean isLeadingFiller(String w) {
        return w.equals("the") || w.equals("my") || w.equals("group") || w.equals("playlist");
    }

    /**
     * The stored group name the spoken one means, or null when none fits or two fit equally well.
     * {@code names} are the stored group names.
     */
    public static String find(String spoken, List<String> names) {
        if (names == null || names.isEmpty()) return null;
        for (String cand : candidates(spoken)) {
            String hit = match(cand, names);
            if (AMBIGUOUS.equals(hit)) return null;
            if (hit != null) return hit;
        }
        return null;
    }

    private static String match(String cand, List<String> names) {
        String ck = key(cand);
        if (ck.isEmpty()) return null;
        int limit = ck.length() >= 8 ? 2 : ck.length() >= 5 ? 1 : 0;
        int bestD = Integer.MAX_VALUE;
        String best = null;
        int ties = 0;
        for (String n : names) {
            String nk = key(n);
            if (nk.isEmpty()) continue;
            int d;
            if (nk.equals(ck)) {
                d = 0;
            } else if (Math.abs(nk.length() - ck.length()) > limit) {
                continue;
            } else {
                d = distance(ck, nk);
                if (d > limit) continue;
            }
            if (d < bestD) {
                bestD = d;
                best = n;
                ties = 1;
            } else if (d == bestD && !same(n, best)) {
                ties++;
            }
        }
        if (best == null) return null;
        return ties > 1 ? AMBIGUOUS : best;
    }

    /** Edit distance between two short keys (insert, delete, replace each cost 1). */
    static int distance(String a, String b) {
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
        return prev[b.length()];
    }

    /** A spoken name for display: all lower-case speech becomes "Jarvis Test"; a name typed with capitals is kept. */
    public static String display(String name) {
        if (name == null) return "";
        String n = name.trim().replaceAll("\\s+", " ");
        if (!n.equals(n.toLowerCase(Locale.ROOT))) return n;
        StringBuilder sb = new StringBuilder();
        for (String w : n.split(" ")) {
            if (w.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(w.substring(0, 1).toUpperCase(Locale.ROOT)).append(w.substring(1));
        }
        return sb.toString();
    }
}
