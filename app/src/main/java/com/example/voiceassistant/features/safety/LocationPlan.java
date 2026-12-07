package com.example.voiceassistant.features.safety;

import java.util.ArrayList;
import java.util.List;

/**
 * Which location an SOS (or a find-my-phone reply) sends, and when a later fix is worth one
 * "Updated location" text. Pure Java so the fallback chain is unit-tested:
 * fresh fix -> Android's last-known fix -> Jarvis's own {@link LocationCache}.
 */
public final class LocationPlan {
    /** Where the chosen fix came from. */
    public enum Source { FRESH, LAST_KNOWN, SAVED, NONE }

    /** A fix sent with this accuracy (metres) or better, and fresh, needs no follow-up. */
    static final float GOOD_ACCURACY_M = 100f;
    /** A follow-up this accurate is sent at once; a coarser one waits briefly for a better one. */
    static final float PRECISE_M = 50f;

    private LocationPlan() {}

    public static final class Choice {
        public final LocationFix fix;
        public final Source source;

        Choice(LocationFix fix, Source source) {
            this.fix = fix;
            this.source = source;
        }

        /** True when the fix is older than {@link LocationFix#FRESH_MS} at {@code now} (or missing). */
        public boolean stale(long now) {
            return fix == null || isStale(fix, now);
        }
    }

    static boolean isStale(LocationFix f, long now) {
        return now - f.timeMs > LocationFix.FRESH_MS;
    }

    /**
     * Picks the location to send. A fresh reading (from a provider that just answered) wins, the
     * most accurate one first; otherwise the newest of Android's last-known readings and the one
     * Jarvis saved earlier; otherwise nothing.
     */
    public static Choice choose(List<LocationFix> fresh, List<LocationFix> lastKnown, LocationFix saved, long now) {
        List<LocationFix> all = new ArrayList<>();
        if (fresh != null) all.addAll(fresh);
        if (lastKnown != null) all.addAll(lastKnown);
        LocationFix best = LocationFix.best(all, now);
        if (best != null && !isStale(best, now)) {
            boolean fromFresh = fresh != null && fresh.contains(best);
            return new Choice(best, fromFresh ? Source.FRESH : Source.LAST_KNOWN);
        }
        // Nothing current: the newest reading anywhere tells the contacts most about where the owner is.
        if (saved != null && (best == null || saved.timeMs > best.timeMs)) {
            return new Choice(saved, Source.SAVED);
        }
        if (best == null) return new Choice(null, Source.NONE);
        boolean fromFresh = fresh != null && fresh.contains(best);
        return new Choice(best, fromFresh ? Source.FRESH : Source.LAST_KNOWN);
    }

    /** After the first SOS text: keep listening for a better fix when this one was missing, old or coarse. */
    public static boolean needsFollowUp(LocationFix sent, long now) {
        return sent == null || isStale(sent, now) || sent.accuracyM <= 0 || sent.accuracyM > GOOD_ACCURACY_M;
    }

    /**
     * Whether {@code candidate} (a reading that just arrived) tells the contacts something the
     * first text did not: a current place instead of none or an old one, a much sharper fix, or a
     * clearly different place.
     */
    public static boolean worthUpdate(LocationFix sent, LocationFix candidate, long now) {
        if (candidate == null || isStale(candidate, now)) return false;
        if (sent == null || isStale(sent, now)) return true;
        float sa = sent.accuracyM > 0 ? sent.accuracyM : Float.MAX_VALUE;
        float ca = candidate.accuracyM > 0 ? candidate.accuracyM : Float.MAX_VALUE;
        if (ca <= GOOD_ACCURACY_M && ca * 2 <= sa) return true;
        double moved = distanceM(sent, candidate);
        return ca < Float.MAX_VALUE && moved > Math.max(200, Math.max(ca, sa == Float.MAX_VALUE ? 0 : sa));
    }

    /** How long to hold a worthy follow-up hoping for a sharper fix (GPS often follows network). */
    static long holdMs(LocationFix candidate) {
        return candidate.accuracyM > 0 && candidate.accuracyM <= PRECISE_M ? 0 : 30_000;
    }

    /** Great-circle distance in metres. */
    static double distanceM(LocationFix a, LocationFix b) {
        double r = 6_371_000;
        double p1 = Math.toRadians(a.lat), p2 = Math.toRadians(b.lat);
        double dp = p2 - p1, dl = Math.toRadians(b.lon - a.lon);
        double h = Math.sin(dp / 2) * Math.sin(dp / 2) + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 2 * r * Math.asin(Math.min(1, Math.sqrt(h)));
    }

    /** A sane reading worth keeping (broken providers sometimes report 0,0 or NaN). */
    public static boolean plausible(LocationFix f) {
        return f != null && !Double.isNaN(f.lat) && !Double.isNaN(f.lon)
                && Math.abs(f.lat) <= 90 && Math.abs(f.lon) <= 180
                && !(f.lat == 0 && f.lon == 0) && f.timeMs > 0;
    }
}
