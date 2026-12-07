package com.example.voiceassistant.features.datareview;

import android.content.Context;

import com.example.voiceassistant.utils.Redactor;
import com.example.voiceassistant.utils.Secrets;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Batch 12 (decision 16.1-16.2): what Jarvis did not understand. Every sentence that fell through to the web search (or to
 * "I didn't get that") is kept here with its three nearest intents, so the user can hear "what did you not understand this
 * week" and say "teach this". Kept on the phone only (backup-excluded), scrubbed (emails, long numbers), never a sentence the
 * secret detector flags, at most {@link #MAX} lines and {@link #KEEP_DAYS} days.
 */
public final class MissLog {
    private MissLog() {}

    public static final int MAX = 60;
    public static final int KEEP_DAYS = 14;
    static final PrivateLines LINES = new PrivateLines("misses", MAX);

    /** One miss: when, the scrubbed words, the nearest intents ("call {name}=0.61"). */
    public static final class Miss {
        public final long at;
        public final String text;
        public final List<String> nearest;

        Miss(long at, String text, List<String> nearest) {
            this.at = at;
            this.text = text;
            this.nearest = nearest;
        }

        String line() {
            return at + "\t" + PrivateLines.clean(text) + "\t" + PrivateLines.clean(String.join(";", nearest));
        }

        static Miss parse(String line) {
            String[] f = line.split("\t", -1);
            if (f.length < 3 || f[1].isEmpty()) return null;
            try {
                List<String> near = f[2].isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(f[2].split(";")));
                return new Miss(Long.parseLong(f[0]), f[1], near);
            } catch (NumberFormatException e) {
                return null;
            }
        }
    }

    /** What may be kept of a sentence: null for a secret or a private value, else the scrubbed words. Pure. */
    public static String keepable(String sentence) {
        if (sentence == null) return null;
        String s = sentence.trim();
        if (s.isEmpty() || Secrets.isSecret(s) || Secrets.containsPrivate(s)) return null;
        String scrubbed = Redactor.scrub(s);
        return scrubbed == null || scrubbed.equals(Secrets.HIDDEN) ? null : PrivateLines.clean(scrubbed);
    }

    /**
     * Logs a sentence that fell to the web search; {@code nearest} as from UnderstandData.nearest(sentence, 3). Returns false
     * when it was not kept (a secret, empty). Never throws.
     */
    public static boolean record(Context c, String sentence, List<String> nearest, long now) {
        try {
            String keep = keepable(sentence);
            if (keep == null) return false;
            List<Miss> all = list(c, now);
            // the same words twice in a row are one miss
            if (!all.isEmpty() && all.get(all.size() - 1).text.equals(keep) && now - all.get(all.size() - 1).at < 10 * 60_000L) return true;
            List<String> near = new ArrayList<>();
            if (nearest != null) for (String n : nearest) if (near.size() < 3 && n != null && keepable(n) != null) near.add(n);
            LINES.add(c, new Miss(now, keep, near).line());
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** The misses still kept (older than {@link #KEEP_DAYS} days are dropped), oldest first. */
    public static List<Miss> list(Context c, long now) {
        List<Miss> out = new ArrayList<>();
        long cut = now - KEEP_DAYS * 86_400_000L;
        boolean dropped = false;
        for (String line : LINES.all(c)) {
            Miss m = Miss.parse(line);
            if (m == null || m.at < cut) {
                dropped = true;
                continue;
            }
            out.add(m);
        }
        if (dropped) save(c, out);
        return out;
    }

    /** Misses since {@code from}. */
    public static List<Miss> since(Context c, long from, long now) {
        List<Miss> out = new ArrayList<>();
        for (Miss m : list(c, now)) if (m.at >= from) out.add(m);
        return out;
    }

    /** The last miss if it was at most {@code withinMs} ago, else null ("teach this" / "add this to the test list"). */
    public static Miss last(Context c, long now, long withinMs) {
        List<Miss> all = list(c, now);
        if (all.isEmpty()) return null;
        Miss m = all.get(all.size() - 1);
        return now - m.at <= withinMs ? m : null;
    }

    /** Drops the misses with these times ({@link Miss#at} is the key); returns how many went. */
    public static int remove(Context c, java.util.Collection<Long> ats, long now) {
        List<Miss> all = list(c, now);
        List<Miss> kept = new ArrayList<>();
        for (Miss m : all) if (!ats.contains(m.at)) kept.add(m);
        int n = all.size() - kept.size();
        if (n > 0) save(c, kept);
        return n;
    }

    public static int wipe(Context c) {
        return LINES.wipe(c);
    }

    private static void save(Context c, List<Miss> misses) {
        List<String> lines = new ArrayList<>();
        for (Miss m : misses) lines.add(m.line());
        LINES.save(c, lines);
    }
}
