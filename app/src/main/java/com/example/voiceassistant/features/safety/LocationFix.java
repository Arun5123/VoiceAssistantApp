package com.example.voiceassistant.features.safety;

import java.util.List;
import java.util.Locale;

/** A location reading, decoupled from android.location.Location so the choice logic is testable. */
public final class LocationFix {
    /** Readings older than this are only used when nothing newer exists. */
    static final long FRESH_MS = 2 * 60 * 1000L;

    public final double lat;
    public final double lon;
    /** Metres, or <= 0 when unknown. */
    public final float accuracyM;
    /** Wall-clock time of the reading (ms). */
    public final long timeMs;

    public LocationFix(double lat, double lon, float accuracyM, long timeMs) {
        this.lat = lat;
        this.lon = lon;
        this.accuracyM = accuracyM;
        this.timeMs = timeMs;
    }

    public String mapsLink() {
        return String.format(Locale.ROOT, "https://maps.google.com/?q=%.6f,%.6f", lat, lon);
    }

    /**
     * Picks the reading to send: among fresh readings the most accurate, otherwise the newest.
     * Returns null for an empty list.
     */
    public static LocationFix best(List<LocationFix> fixes, long now) {
        LocationFix bestFresh = null;
        LocationFix newest = null;
        for (LocationFix f : fixes) {
            if (f == null) continue;
            if (newest == null || f.timeMs > newest.timeMs) newest = f;
            if (now - f.timeMs <= FRESH_MS) {
                if (bestFresh == null || accuracy(f) < accuracy(bestFresh)) bestFresh = f;
            }
        }
        return bestFresh != null ? bestFresh : newest;
    }

    private static float accuracy(LocationFix f) {
        return f.accuracyM > 0 ? f.accuracyM : Float.MAX_VALUE;
    }
}
